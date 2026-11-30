package us.chongxi.cirrus.transfer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONException
import us.chongxi.cirrus.api.ApiFailure
import us.chongxi.cirrus.api.AppleApiException
import us.chongxi.cirrus.api.AppleDnsException
import us.chongxi.cirrus.api.DriveFolder
import us.chongxi.cirrus.api.DriveItem
import us.chongxi.cirrus.api.ICloudClient
import us.chongxi.cirrus.api.sanitizedUploadName
import us.chongxi.cirrus.data.FolderSnapshot
import us.chongxi.cirrus.data.FolderStore
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.Locale
import javax.net.ssl.SSLException

internal class TransferManager(
    private val context: Context,
    private val client: ICloudClient,
    private val folders: FolderStore,
    private val ensureSession: suspend () -> Boolean,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = TransferStore(File(context.filesDir, "transfers.json"))
    private val uploadSlots = Semaphore(2)
    private val downloadSlots = Semaphore(3)
    private val planSlot = Semaphore(1)
    private val lock = Any()
    private val storeLock = Any()
    private val jobs = mutableListOf<TransferJob>()
    private val running = HashMap<Long, Job>()
    private val speedSamples = HashMap<Long, Pair<Long, Long>>()
    private val safIndex = HashMap<String, MutableMap<String, Uri>>()
    private var nextId = 1L
    private var nextBatch = 1L
    private var lastPersist = 0L
    private val stagingTtlMs = 7L * 24 * 60 * 60 * 1000
    private val stagingCapBytes = 512L * 1024 * 1024

    private val _state = MutableStateFlow(TransferSnapshot())
    val state: StateFlow<TransferSnapshot> = _state.asStateFlow()
    private val _events = MutableSharedFlow<TransferEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<TransferEvent> = _events.asSharedFlow()

    init {
        val payload = store.load()
        nextId = maxOf(payload.nextId, (payload.jobs.maxOfOrNull { it.id } ?: 0L) + 1)
        nextBatch = (payload.jobs.maxOfOrNull { it.batch } ?: 0L) + 1
        jobs += payload.jobs.filterNot { it.ephemeral }.map {
            if (it.status == TransferStatus.RUNNING) it.copy(status = TransferStatus.QUEUED) else it
        }
        val referenced = jobs.mapNotNull { it.staged }.toSet()
        File(context.filesDir, "staging").listFiles()?.forEach { file -> if (file.path !in referenced) file.delete() }
        File(context.cacheDir, "downloads").listFiles()?.forEach { it.delete() }
        pruneStaging()
        publish()
    }

    /**
     * A plaintext staged upload copy is only kept for a retry. Drop old or oversized copies so a
     * failed transfer cannot pin user content on disk forever; retrying re-copies from the source.
     */
    fun pruneStaging() {
        var changed = false
        synchronized(lock) {
            val referenced = jobs.mapNotNull { it.staged }.toSet()
            File(context.filesDir, "staging").listFiles()?.forEach { file ->
                if (file.path !in referenced) file.delete()
            }
            val now = System.currentTimeMillis()
            jobs.indices.forEach { index ->
                val job = jobs[index]
                val path = job.staged ?: return@forEach
                val file = File(path)
                if (!file.isFile || now - file.lastModified() > stagingTtlMs) {
                    file.delete()
                    jobs[index] = job.copy(staged = null)
                    changed = true
                }
            }
            val staged = jobs.filter { it.staged != null }.sortedBy { File(it.staged!!).lastModified() }
            var total = staged.sumOf { File(it.staged!!).length() }
            staged.forEach { job ->
                if (total <= stagingCapBytes) return@forEach
                val file = File(job.staged!!)
                total -= file.length()
                file.delete()
                val index = jobs.indexOfFirst { it.id == job.id }
                if (index >= 0) jobs[index] = jobs[index].copy(staged = null)
                changed = true
            }
        }
        if (changed) persist(true)
    }

    /** Release persisted SAF grants that no queued or finished job needs any more. */
    fun releaseUnusedGrants() {
        val referenced = synchronized(lock) {
            jobs.flatMap { job -> listOfNotNull(job.source, job.destination, job.tree, job.parent) }.toSet()
        }
        context.contentResolver.persistedUriPermissions.forEach { permission ->
            if (permission.uri.toString() !in referenced) releaseGrant(permission.uri, permission.isWritePermission)
        }
    }

    /** Used on sign-out: the session and every task dependent on it are gone. */
    fun releaseAllGrants() {
        context.contentResolver.persistedUriPermissions.forEach { permission ->
            releaseGrant(permission.uri, permission.isWritePermission)
        }
    }

    private fun releaseGrant(uri: Uri, write: Boolean) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                uri,
                if (write) Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                else Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    fun newBatch(): Long = synchronized(lock) { nextBatch++ }

    fun resume(startService: Boolean = true) {
        synchronized(lock) {
            jobs.filter { it.status == TransferStatus.QUEUED }.forEach { launchLocked(it) }
            refreshLocked()
        }
        if (startService) syncService()
    }

    fun enqueueUpload(
        batch: Long,
        folderId: String,
        folderName: String,
        source: Uri,
        name: String,
        replace: DriveItem?,
        total: Long?,
        sourcePersisted: Boolean,
    ) {
        val job = newJob(
            batch = batch,
            kind = TransferKind.UPLOAD,
            name = name,
            folderId = folderId,
            folderName = folderName,
            source = source.toString(),
            cloudName = name,
            replace = replace,
            total = total,
            sourcePersisted = sourcePersisted,
        )
        addAll(listOf(job))
    }

    fun enqueueDownload(
        batch: Long,
        folderId: String,
        folderName: String,
        item: DriveItem,
        destination: Uri?,
        tree: Uri? = null,
        parent: Uri? = null,
    ) {
        val job = newJob(
            batch = batch,
            kind = TransferKind.DOWNLOAD,
            name = item.name,
            folderId = folderId,
            folderName = folderName,
            destination = destination?.toString(),
            tree = tree?.toString(),
            parent = parent?.toString(),
            item = item,
            total = item.size,
        )
        addAll(listOf(job))
    }

    fun enqueuePreview(item: DriveItem, mime: String): TransferJob {
        val superseded = synchronized(lock) {
            jobs.filter { it.kind == TransferKind.PREVIEW && it.active && it.item?.documentId != item.documentId }
                .map { it.id }
        }
        superseded.forEach(::cancel)
        val existing = synchronized(lock) {
            jobs.firstOrNull { it.kind == TransferKind.PREVIEW && it.item?.documentId == item.documentId && it.active }
        }
        if (existing != null) return existing

        val path = previewFile(item)
        val job = newJob(
            batch = 0,
            kind = TransferKind.PREVIEW,
            name = item.name,
            folderId = "",
            folderName = "",
            destination = path.path,
            item = item,
            previewMime = mime,
            total = item.size,
            ephemeral = true,
        )
        val size = item.size
        if (size != null && path.isFile && path.length() == size) {
            path.setLastModified(System.currentTimeMillis())
            prunePreviews(path)
            return job.copy(status = TransferStatus.DONE, done = size, finishedAt = System.currentTimeMillis())
        }
        addAll(listOf(job))
        return job
    }

    fun enqueueFolderUpload(
        batch: Long,
        folderId: String,
        folderName: String,
        tree: Uri,
        name: String,
        replaceExisting: Boolean,
    ) {
        addAll(
            listOf(
                newJob(
                    batch = batch,
                    kind = TransferKind.FOLDER_UPLOAD,
                    name = name,
                    folderId = folderId,
                    folderName = folderName,
                    source = tree.toString(),
                    sourcePersisted = true,
                    replaceExisting = replaceExisting,
                ),
            ),
        )
    }

    fun enqueueFolderDownload(batch: Long, folderId: String, folderName: String, folder: DriveItem, tree: Uri) {
        addAll(
            listOf(
                newJob(
                    batch = batch,
                    kind = TransferKind.FOLDER_DOWNLOAD,
                    name = folder.name,
                    folderId = folder.id,
                    folderName = folderName,
                    tree = tree.toString(),
                    item = folder,
                ),
            ),
        )
    }

    fun retry(id: Long) = retryFailed { it.id == id }

    fun retryBatch(batch: Long) = retryFailed { it.batch == batch }

    private fun retryFailed(matches: (TransferJob) -> Boolean) {
        synchronized(lock) {
            val indexes = jobs.indices.filter { jobs[it].status == TransferStatus.FAILED && matches(jobs[it]) }
            if (indexes.isEmpty()) return
            indexes.forEach { index ->
                val updated = jobs[index].copy(
                    status = TransferStatus.QUEUED,
                    failure = null,
                    done = 0L,
                    finishedAt = null,
                )
                jobs[index] = updated
                launchLocked(updated)
            }
            refreshLocked()
        }
        persist(true)
        syncService()
    }

    fun cancel(id: Long) {
        val staged = mutableListOf<String>()
        synchronized(lock) {
            val targets = jobs.filter { it.id == id || it.rootId == id }
            targets.forEach { job ->
                running.remove(job.id)?.cancel()
                speedSamples.remove(job.id)
                job.staged?.let(staged::add)
            }
            jobs.removeAll { it.id == id || it.rootId == id }
            refreshLocked()
        }
        staged.filter(String::isNotBlank).forEach { File(it).delete() }
        persist(true)
        syncService()
        releaseUnusedGrants()
    }

    fun cancelAll() {
        val staged = mutableListOf<String>()
        synchronized(lock) {
            running.values.forEach { it.cancel() }
            running.clear()
            speedSamples.clear()
            jobs.filter { it.active }.forEach { staged += it.staged.orEmpty() }
            jobs.removeAll { it.active }
            refreshLocked()
        }
        staged.filter(String::isNotBlank).forEach { File(it).delete() }
        persist(true)
        syncService()
        releaseUnusedGrants()
    }

    fun clearFinished() {
        val staged = mutableListOf<String>()
        synchronized(lock) {
            jobs.filter { it.status == TransferStatus.DONE || it.status == TransferStatus.FAILED }
                .forEach { job -> job.staged?.let(staged::add) }
            jobs.removeAll { it.status == TransferStatus.DONE || it.status == TransferStatus.FAILED }
            refreshLocked()
        }
        staged.filter(String::isNotBlank).forEach { File(it).delete() }
        persist(true)
        syncService()
        releaseUnusedGrants()
    }

    fun forget(id: Long) {
        synchronized(lock) {
            jobs.removeAll { it.id == id && !it.active }
            refreshLocked()
        }
        persist(true)
        releaseUnusedGrants()
    }

    private fun newJob(
        batch: Long,
        kind: TransferKind,
        name: String,
        folderId: String,
        folderName: String,
        source: String? = null,
        destination: String? = null,
        tree: String? = null,
        parent: String? = null,
        rootId: Long? = null,
        relative: String? = null,
        cloudName: String? = null,
        item: DriveItem? = null,
        replace: DriveItem? = null,
        previewMime: String? = null,
        total: Long? = null,
        ephemeral: Boolean = false,
        sourcePersisted: Boolean = false,
        replaceExisting: Boolean = false,
    ): TransferJob {
        val id = synchronized(lock) { nextId++ }
        return TransferJob(
            id = id,
            batch = batch,
            kind = kind,
            name = name,
            folderId = folderId,
            folderName = folderName,
            source = source,
            destination = destination,
            tree = tree,
            parent = parent,
            rootId = rootId,
            relative = relative,
            cloudName = cloudName,
            item = item,
            replace = replace,
            previewMime = previewMime,
            total = total,
            createdAt = System.currentTimeMillis(),
            ephemeral = ephemeral,
            sourcePersisted = sourcePersisted,
            replaceExisting = replaceExisting,
        )
    }

    private fun addAll(newJobs: List<TransferJob>) {
        if (newJobs.isEmpty()) return
        val removedStaged = mutableListOf<String>()
        synchronized(lock) {
            newJobs.forEach { job ->
                if (jobs.any { it.id == job.id }) return@forEach
                if (job.rootId != null && jobs.none { it.id == job.rootId }) return@forEach
                val stale = jobs.filter {
                    it.status == TransferStatus.FAILED && sameTarget(it, job) &&
                        jobs.none { child -> child.rootId == it.id && child.active }
                }
                stale.forEach { old -> old.staged?.let(removedStaged::add) }
                jobs.removeAll(stale)
                jobs += job
                launchLocked(job)
            }
            refreshLocked()
        }
        removedStaged.filter(String::isNotBlank).forEach { File(it).delete() }
        persist(true)
        syncService()
    }

    private fun sameTarget(existing: TransferJob, job: TransferJob): Boolean {
        if (existing.kind != job.kind) return false
        return when (job.kind) {
            TransferKind.UPLOAD -> existing.folderId == job.folderId && existing.cloudName == job.cloudName
            TransferKind.DOWNLOAD -> when {
                job.parent != null -> existing.parent == job.parent && existing.name == job.name
                job.destination != null -> existing.destination == job.destination
                else -> existing.folderId == job.folderId && existing.name == job.name
            }
            TransferKind.FOLDER_UPLOAD, TransferKind.FOLDER_DOWNLOAD ->
                existing.folderId == job.folderId && existing.name == job.name
            else -> false
        }
    }

    private fun launchLocked(job: TransferJob) {
        if (running[job.id] != null) return
        val gate = when (job.kind) {
            TransferKind.UPLOAD -> uploadSlots
            TransferKind.DOWNLOAD, TransferKind.PREVIEW -> downloadSlots
            TransferKind.FOLDER_UPLOAD, TransferKind.FOLDER_DOWNLOAD -> planSlot
        }
        val handle = scope.launch {
            gate.withPermit {
                val started = updateJob(job.id) { it.copy(status = TransferStatus.RUNNING, failure = null) } ?: return@withPermit
                persist(true)
                syncService()
                try {
                    if (!ensureSession()) throw SessionMissing()
                    execute(started)
                    complete(started.id)
                } catch (c: CancellationException) {
                    throw c
                } catch (t: Throwable) {
                    fail(started.id, t)
                }
            }
        }
        running[job.id] = handle
        handle.invokeOnCompletion {
            synchronized(lock) { if (running[job.id] === handle) running.remove(job.id) }
        }
    }

    private suspend fun execute(job: TransferJob) {
        when (job.kind) {
            TransferKind.UPLOAD -> runUpload(job)
            TransferKind.DOWNLOAD -> runDownload(job)
            TransferKind.PREVIEW -> runPreview(job)
            TransferKind.FOLDER_UPLOAD -> runFolderUpload(job)
            TransferKind.FOLDER_DOWNLOAD -> runFolderDownload(job)
        }
    }

    private suspend fun runUpload(job: TransferJob) {
        val file = preparedFile(job)
        val uri = job.source?.let(Uri::parse)
        if (file == null && uri == null) throw TransferFault(FailureKind.PERMISSION)
        val replace = job.replace
        if (replace == null) {
            uploadSource(job, file, uri, job.cloudName ?: job.name)
        } else {
            val temp = temporaryName(job)
            val listing = runCatching { client.listFolder(job.folderId) }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            if (listing != null) {
                folders.write(FolderSnapshot(listing, System.currentTimeMillis()))
                val oldPresent = listing.items.any { it.id == replace.id }
                val alreadyRenamed = listing.items.firstOrNull {
                    it.name == job.name && !it.folder && it.documentId != replace.documentId &&
                        (job.total == null || it.size == job.total)
                }
                if (!oldPresent && alreadyRenamed != null) {
                    job.staged?.let { File(it).delete() }
                    return
                }
            }
            val existingTemp = listing?.items?.firstOrNull {
                it.name == temp && !it.folder && (job.total == null || it.size == null || it.size == job.total)
            }
            val documentId = existingTemp?.documentId ?: uploadSource(job, file, uri, temp)
            val currentOld = listing?.items?.firstOrNull { it.id == replace.id }
            val oldVisible = listing == null || currentOld != null
            if (oldVisible) {
                val trashed = try {
                    client.trash(listOf(currentOld ?: replace))
                } catch (c: CancellationException) {
                    throw c
                } catch (_: Throwable) {
                    throw ReplaceFailure(ReplaceStage.TRASH, temp)
                }
                if (trashed < 1) throw ReplaceFailure(ReplaceStage.TRASH, temp)
            }
            val item = awaitItem(job.folderId, documentId, temp) ?: throw ReplaceFailure(ReplaceStage.RENAME, temp)
            val renamed = try {
                client.rename(item, job.name)
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
                throw ReplaceFailure(ReplaceStage.RENAME, temp)
            }
            if (renamed < 1) throw ReplaceFailure(ReplaceStage.RENAME, temp)
        }
        job.staged?.let { File(it).delete() }
    }

    private suspend fun uploadSource(job: TransferJob, file: File?, uri: Uri?, name: String): String =
        if (file != null) client.upload(job.folderId, file, name, progress(job.id))
        else client.upload(job.folderId, uri ?: throw TransferFault(FailureKind.PERMISSION), name, progress(job.id))

    private suspend fun runDownload(job: TransferJob) {
        val item = job.item ?: throw TransferFault(FailureKind.DATA)
        val target = resolveDestination(job, item) ?: throw TransferFault(FailureKind.PERMISSION)
        val created = target.second
        if (created != null) {
            try {
                client.download(item, target.first, progress(job.id))
            } catch (c: CancellationException) {
                cleanupDestination(job, item, created)
                throw c
            } catch (t: Throwable) {
                cleanupDestination(job, item, created)
                throw t
            }
            return
        }
        // Existing documents (tree downloads and single-file targets) are written to a cache
        // temp first, so a network failure never leaves a truncated destination behind.
        val directory = File(context.cacheDir, "downloads").apply { mkdirs() }
        val temp = File(directory, "${job.id}-${stagedName(item.name)}.part")
        val coroutine = currentCoroutineContext()
        try {
            client.download(item, temp) { done, total -> report(job.id, done, total) }
            coroutine.ensureActive()
            try {
                val stream = context.contentResolver.openOutputStream(target.first, "w")
                    ?: throw TransferFault(FailureKind.PERMISSION)
                stream.use { output ->
                    temp.inputStream().use { input -> copyStream(input, output, item.size) { _, _ -> } }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                throw PartialDestinationFailure(t)
            }
            val total = item.size ?: temp.length()
            report(job.id, total, total)
        } catch (c: CancellationException) {
            cleanupDestination(job, item, null)
            throw c
        } catch (t: Throwable) {
            cleanupDestination(job, item, null)
            throw t
        } finally {
            temp.delete()
        }
    }

    private fun cleanupDestination(job: TransferJob, item: DriveItem, created: Uri?) {
        created?.let { runCatching { DocumentsContract.deleteDocument(context.contentResolver, it) } }
        if (job.parent != null && job.destination != null) {
            updateJob(job.id) { it.copy(destination = null) }
        }
        val parent = parentOf(job) ?: return
        synchronized(safIndex) { safIndex[parent.toString()]?.remove(item.name) }
    }

    private fun parentOf(job: TransferJob): Uri? {
        job.parent?.let { return Uri.parse(it) }
        val tree = job.tree?.let(Uri::parse) ?: return null
        return SafTree(context, tree).root
    }

    private fun resolveDestination(job: TransferJob, item: DriveItem): Pair<Uri, Uri?>? {
        job.destination?.let { return Uri.parse(it) to null }
        val tree = job.tree?.let(Uri::parse) ?: return null
        val saf = SafTree(context, tree)
        val parent = job.parent?.let(Uri::parse) ?: saf.root
        indexedChild(saf, parent, item.name)?.let { return it to null }
        val created = saf.createFile(parent, item.name, mimeOf(item))
        synchronized(safIndex) {
            safIndex.getOrPut(parent.toString()) { HashMap() }[item.name] = created
        }
        return created to created
    }

    private fun indexedChild(saf: SafTree, parent: Uri, name: String): Uri? {
        synchronized(safIndex) {
            safIndex[parent.toString()]?.get(name)?.let { return it }
        }
        val children = saf.children(parent)
        val map = HashMap<String, Uri>()
        children.filter { !it.directory }.forEach { map[it.name] = it.uri }
        synchronized(safIndex) {
            safIndex.getOrPut(parent.toString()) { HashMap() }.putAll(map)
            return safIndex[parent.toString()]?.get(name)
        }
    }

    private suspend fun runPreview(job: TransferJob) {
        val item = job.item ?: throw TransferFault(FailureKind.DATA)
        val file = File(job.destination ?: throw TransferFault(FailureKind.DATA))
        if (job.total != null && file.isFile && file.length() == job.total) {
            file.setLastModified(System.currentTimeMillis())
            prunePreviews(file)
            return
        }
        file.parentFile?.mkdirs()
        client.download(item, file, progress(job.id))
        prunePreviews(file)
    }

    private suspend fun runFolderDownload(job: TransferJob) {
        val folder = job.item ?: throw TransferFault(FailureKind.DATA)
        val tree = job.tree?.let(Uri::parse) ?: throw TransferFault(FailureKind.PERMISSION)
        val saf = SafTree(context, tree)
        val root = saf.root
        val existing = saf.children(root).firstOrNull { it.name == folder.name }
        val target = when {
            existing == null -> saf.createDirectory(root, folder.name)
            existing.directory -> existing.uri
            else -> throw TransferFault(FailureKind.NAME_CONFLICT)
        }
        val issues = mutableSetOf<FailureKind>()
        planDownload(saf, target, folder, tree.toString(), job.batch, job.folderName, "${folder.name}/", job.id, issues, 0)
        if (issues.isNotEmpty()) throw TransferFault(issues.first())
    }

    private suspend fun planDownload(
        saf: SafTree,
        parent: Uri,
        folder: DriveItem,
        tree: String,
        batch: Long,
        folderName: String,
        prefix: String,
        rootId: Long,
        issues: MutableSet<FailureKind>,
        depth: Int,
    ) {
        currentCoroutineContext().ensureActive()
        if (depth > 24) {
            issues += FailureKind.TOO_DEEP
            return
        }
        val listing = client.listFolder(folder.id, folder.shareId)
        folders.write(FolderSnapshot(listing, System.currentTimeMillis()))
        if (!listing.complete) issues += FailureKind.INCOMPLETE_LIST
        val existing = saf.children(parent).associateBy { it.name }.toMutableMap()
        val children = mutableListOf<TransferJob>()
        for (item in listing.items) {
            currentCoroutineContext().ensureActive()
            if (item.folder) {
                val match = existing[item.name]
                if (match != null && !match.directory) {
                    issues += FailureKind.NAME_CONFLICT
                    continue
                }
                val directory = match?.uri
                    ?: saf.createDirectory(parent, item.name).also { existing[item.name] = SafChild(it, item.name, true, null) }
                planDownload(saf, directory, item, tree, batch, folderName, "$prefix${item.name}/", rootId, issues, depth + 1)
            } else {
                val current = existing[item.name]
                if (current?.directory == true) {
                    issues += FailureKind.NAME_CONFLICT
                    continue
                }
                if (current != null && item.size != null && current.size == item.size) continue
                if (hasActiveDownload(parent, item.name)) continue
                children += newJob(
                    batch = batch,
                    kind = TransferKind.DOWNLOAD,
                    name = item.name,
                    folderId = folder.id,
                    folderName = folderName,
                    destination = current?.uri?.toString(),
                    tree = tree,
                    parent = parent.toString(),
                    rootId = rootId,
                    relative = "$prefix${item.name}",
                    item = item,
                    total = item.size,
                )
            }
        }
        addAll(children)
    }

    private suspend fun runFolderUpload(job: TransferJob) {
        val tree = job.source?.let(Uri::parse) ?: throw TransferFault(FailureKind.PERMISSION)
        val saf = SafTree(context, tree)
        val issues = mutableSetOf<FailureKind>()
        val listing = client.listFolder(job.folderId)
        folders.write(FolderSnapshot(listing, System.currentTimeMillis()))
        if (!listing.complete) issues += FailureKind.INCOMPLETE_LIST
        val rootId = ensureCloudFolder(job.folderId, job.name, listing)
        planUpload(saf, saf.root, rootId, "${job.name}/", job.batch, job.folderName, job.replaceExisting, job.id, issues, 0)
        folders.remove(job.folderId)
        folders.remove(rootId)
        if (issues.isNotEmpty()) throw TransferFault(issues.first())
    }

    private suspend fun ensureCloudFolder(parentId: String, name: String, listing: DriveFolder): String {
        val match = listing.items.firstOrNull { it.name == name }
        if (match?.folder == true) return match.id
        if (match != null) throw TransferFault(FailureKind.NAME_CONFLICT)
        client.createFolder(parentId, name)
        val refreshed = client.listFolder(parentId)
        folders.write(FolderSnapshot(refreshed, System.currentTimeMillis()))
        return refreshed.items.firstOrNull { it.folder && it.name == name }?.id ?: throw TransferFault(FailureKind.DATA)
    }

    private suspend fun planUpload(
        saf: SafTree,
        directory: Uri,
        cloudFolderId: String,
        prefix: String,
        batch: Long,
        folderName: String,
        replaceExisting: Boolean,
        rootId: Long,
        issues: MutableSet<FailureKind>,
        depth: Int,
    ) {
        currentCoroutineContext().ensureActive()
        if (depth > 24) {
            issues += FailureKind.TOO_DEEP
            return
        }
        val children = saf.children(directory)
        if (children.isEmpty()) return
        var listing = client.listFolder(cloudFolderId)
        folders.write(FolderSnapshot(listing, System.currentTimeMillis()))
        if (!listing.complete) issues += FailureKind.INCOMPLETE_LIST
        val cloud = listing.items.associateBy { it.name }.toMutableMap()
        val uploads = mutableListOf<TransferJob>()
        for (child in children) {
            currentCoroutineContext().ensureActive()
            if (child.directory) {
                val match = cloud[child.name]
                if (match != null && !match.folder) {
                    issues += FailureKind.NAME_CONFLICT
                    continue
                }
                val folderId = match?.id ?: run {
                    client.createFolder(cloudFolderId, child.name)
                    listing = client.listFolder(cloudFolderId)
                    folders.write(FolderSnapshot(listing, System.currentTimeMillis()))
                    if (!listing.complete) issues += FailureKind.INCOMPLETE_LIST
                    val created = listing.items.firstOrNull { it.folder && it.name == child.name }
                        ?: throw TransferFault(FailureKind.DATA)
                    cloud[child.name] = created
                    created.id
                }
                planUpload(saf, child.uri, folderId, "$prefix${child.name}/", batch, folderName, replaceExisting, rootId, issues, depth + 1)
            } else {
                val clash = cloud[child.name]
                if (clash != null && clash.folder) {
                    issues += FailureKind.NAME_CONFLICT
                    continue
                }
                if (clash != null && child.size != null && clash.size == child.size) continue
                if (hasActiveUpload(cloudFolderId, child.name)) continue
                uploads += newJob(
                    batch = batch,
                    kind = TransferKind.UPLOAD,
                    name = child.name,
                    folderId = cloudFolderId,
                    folderName = folderName,
                    source = child.uri.toString(),
                    tree = saf.tree.toString(),
                    rootId = rootId,
                    relative = "$prefix${child.name}",
                    cloudName = child.name,
                    replace = if (replaceExisting) clash else null,
                    total = child.size,
                    sourcePersisted = true,
                )
            }
        }
        addAll(uploads)
    }

    private suspend fun awaitItem(folderId: String, documentId: String, name: String): DriveItem? {
        repeat(7) { attempt ->
            if (attempt > 0) delay(400L * attempt)
            val listing = runCatching { client.listFolder(folderId) }.onFailure { if (it is CancellationException) throw it }.getOrNull() ?: return@repeat
            folders.write(FolderSnapshot(listing, System.currentTimeMillis()))
            listing.items.firstOrNull { it.documentId == documentId || it.name == name }?.let { return it }
        }
        return null
    }

    private suspend fun preparedFile(job: TransferJob): File? {
        job.staged?.let { path -> File(path).takeIf { it.isFile }?.let { return it } }
        if (job.sourcePersisted) return null
        val uri = job.source?.let(Uri::parse) ?: throw TransferFault(FailureKind.PERMISSION)
        val directory = File(context.filesDir, "staging").apply { mkdirs() }
        val target = File(directory, "${job.id}-${stagedName(job.name)}")
        val part = File(directory, "${target.name}.part")
        val coroutine = currentCoroutineContext()
        val input = context.contentResolver.openInputStream(uri) ?: throw TransferFault(FailureKind.PERMISSION)
        try {
            input.use { source ->
                part.outputStream().use { output ->
                    copyStream(source, output, job.total) { done, _ -> report(job.id, done, job.total ?: 0L) }
                }
            }
        } catch (c: CancellationException) {
            part.delete()
            throw c
        } catch (t: Throwable) {
            part.delete()
            throw t
        }
        if (!part.renameTo(target)) {
            part.delete()
            throw IOException("Could not stage the upload")
        }
        coroutine.ensureActive()
        val updated = updateJob(job.id) { it.copy(staged = target.path) }
        if (updated == null) {
            target.delete()
            throw CancellationException("Transfer was cancelled")
        }
        persist(true)
        return target
    }

    private suspend fun copyStream(input: InputStream, output: OutputStream, total: Long?, progress: (Long, Long) -> Unit) {
        val buffer = ByteArray(64 * 1024)
        var done = 0L
        var last = 0L
        val coroutine = currentCoroutineContext()
        while (true) {
            coroutine.ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            output.write(buffer, 0, count)
            done += count
            val now = System.currentTimeMillis()
            if (now - last > 200) {
                progress(done, total ?: 0L)
                last = now
            }
        }
        progress(done, total ?: 0L)
    }

    private fun progress(id: Long): (Long, Long) -> Unit = { done, total -> report(id, done, total) }

    private fun report(id: Long, done: Long, total: Long) {
        synchronized(lock) {
            val index = jobs.indexOfFirst { it.id == id }
            if (index < 0) return
            val job = jobs[index]
            val now = System.currentTimeMillis()
            val previous = speedSamples[id]
            var speed = job.bytesPerSecond
            if (previous == null) {
                speedSamples[id] = now to done
            } else if (now - previous.first >= 500L) {
                val instant = ((done - previous.second).coerceAtLeast(0L) * 1000L) / (now - previous.first)
                speed = if (speed > 0L) (speed * 3 + instant) / 4 else instant
                speedSamples[id] = now to done
            }
            val measuredTotal = total.takeIf { it > 0L } ?: job.total
            val eta = if (speed > 0L && measuredTotal != null && measuredTotal > done) {
                (measuredTotal - done) * 1000L / speed
            } else null
            jobs[index] = job.copy(
                done = done.coerceAtLeast(0L),
                total = measuredTotal,
                bytesPerSecond = speed.coerceAtLeast(0L),
                etaMillis = eta,
            )
            refreshLocked()
        }
        persist(false)
    }

    private fun updateJob(id: Long, change: (TransferJob) -> TransferJob): TransferJob? {
        synchronized(lock) {
            val index = jobs.indexOfFirst { it.id == id }
            if (index < 0) return null
            val updated = change(jobs[index])
            jobs[index] = updated
            refreshLocked()
            return updated
        }
    }

    private fun complete(id: Long) {
        var finished: TransferJob? = null
        synchronized(lock) {
            val index = jobs.indexOfFirst { it.id == id }
            if (index < 0) return
            val current = jobs[index]
            if (current.status != TransferStatus.RUNNING) return
            val completed = current.copy(
                status = TransferStatus.DONE,
                done = current.total ?: current.done,
                bytesPerSecond = 0L,
                etaMillis = null,
                failure = null,
                finishedAt = System.currentTimeMillis(),
            )
            finished = completed
            jobs[index] = completed
            speedSamples.remove(id)
            trimLocked()
            refreshLocked()
        }
        val job = finished ?: return
        if (job.kind == TransferKind.UPLOAD || job.kind == TransferKind.FOLDER_UPLOAD) {
            folders.remove(job.folderId)
            _events.tryEmit(TransferEvent.FolderChanged(job.folderId))
        }
        persist(true)
        syncService()
        _events.tryEmit(TransferEvent.Completed(job))
    }

    private fun fail(id: Long, throwable: Throwable) {
        if (synchronized(lock) { jobs.none { it.id == id && it.active } }) return
        val failure = failureOf(throwable)
        synchronized(lock) { speedSamples.remove(id) }
        val job = updateJob(id) {
            it.copy(status = TransferStatus.FAILED, failure = failure, bytesPerSecond = 0L, etaMillis = null, finishedAt = System.currentTimeMillis())
        } ?: return
        persist(true)
        syncService()
        _events.tryEmit(TransferEvent.Failed(job))
    }

    private fun failureOf(throwable: Throwable): TransferFailure = when (throwable) {
        is SessionMissing -> TransferFailure(FailureKind.SESSION)
        is ReplaceFailure -> TransferFailure(
            if (throwable.stage == ReplaceStage.TRASH) FailureKind.REPLACE_TRASH else FailureKind.REPLACE_RENAME,
            detail = throwable.tempName,
        )
        is TransferFault -> TransferFailure(throwable.kind, detail = throwable.detail)
        is PartialDestinationFailure -> TransferFailure(FailureKind.PARTIAL_DESTINATION)
        is AppleApiException -> {
            val kind = when {
                throwable.status == 401 || throwable.status == 421 -> FailureKind.SESSION
                throwable.status == 403 -> FailureKind.PERMISSION
                else -> FailureKind.APPLE
            }
            TransferFailure(kind, throwable.status)
        }
        is AppleDnsException -> TransferFailure(FailureKind.DNS, detail = throwable.host)
        is UnknownHostException -> TransferFailure(FailureKind.DNS)
        is SocketTimeoutException -> TransferFailure(FailureKind.TIMEOUT)
        is SSLException -> TransferFailure(FailureKind.TLS)
        is ConnectException -> TransferFailure(FailureKind.NETWORK)
        is SecurityException -> TransferFailure(FailureKind.PERMISSION)
        is JSONException -> TransferFailure(FailureKind.DATA)
        is IOException -> {
            val message = throwable.message.orEmpty()
            val storage = message.contains("ENOSPC", true) || message.contains("No space", true)
            TransferFailure(if (storage) FailureKind.STORAGE else FailureKind.IO)
        }
        is IllegalArgumentException, is IllegalStateException -> TransferFailure(FailureKind.INVALID)
        else -> TransferFailure(FailureKind.UNKNOWN)
    }

    private fun refreshLocked() {
        val sorted = jobs.sortedByDescending { it.createdAt }
        val active = jobs.filter { it.active && it.kind != TransferKind.PREVIEW }
        val measured = active.filter { (it.total ?: 0L) > 0L }
        val knownTotal = measured.sumOf { it.total ?: 0L }
        val knownDone = measured.sumOf { it.done.coerceIn(0L, it.total ?: 0L) }
        _state.value = TransferSnapshot(
            jobs = sorted,
            active = active.size,
            uploading = active.count { it.kind == TransferKind.UPLOAD || it.kind == TransferKind.FOLDER_UPLOAD },
            downloading = active.count {
                it.kind == TransferKind.DOWNLOAD || it.kind == TransferKind.PREVIEW || it.kind == TransferKind.FOLDER_DOWNLOAD
            },
            knownDone = knownDone,
            knownTotal = knownTotal,
            unknownTotal = measured.size < active.size,
        )
    }

    private fun publish() {
        synchronized(lock) { refreshLocked() }
    }

    private fun trimLocked() {
        val kept = recentBatchIds(jobs, completedLimit = 20)
        val newestPreview = jobs.lastOrNull { it.ephemeral && it.status == TransferStatus.DONE }
        jobs.removeAll { it.batch !in kept || (it.ephemeral && it.status == TransferStatus.DONE && it != newestPreview) }
    }

    private fun recentBatchIds(entries: List<TransferJob>, completedLimit: Int): Set<Long> {
        val batches = entries.groupBy { it.batch }
        val (pending, completed) = batches.entries.partition { (_, batch) ->
            batch.any { it.status != TransferStatus.DONE }
        }
        val recent = completed.sortedByDescending { (_, batch) -> batch.maxOf { it.finishedAt ?: 0L } }
            .take(completedLimit)
        return (pending + recent).mapTo(mutableSetOf()) { it.key }
    }

    private fun persist(force: Boolean) {
        synchronized(storeLock) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (!force && now - lastPersist < 1_000L) return
            val payload = synchronized(lock) {
                val durableJobs = jobs.filterNot { it.ephemeral }
                val kept = recentBatchIds(durableJobs, completedLimit = 10)
                TransferStore.Payload(nextId, durableJobs.filter { it.batch in kept }.sortedBy { it.id })
            }
            try {
                store.save(payload)
                lastPersist = now
            } catch (_: IOException) {
                Log.w("CirrusTransfer", "Could not save the transfer queue")
            }
        }
    }

    private fun syncService() {
        if (_state.value.active == 0) return
        val started = runCatching {
            ContextCompat.startForegroundService(context, Intent(context, TransferService::class.java))
        }.isSuccess
        if (!started) failActive(FailureKind.SERVICE)
    }

    /** Stops every active job when the foreground service cannot run or hits its time limit. */
    internal fun failActive(kind: FailureKind) {
        val failed = mutableListOf<TransferJob>()
        synchronized(lock) {
            running.values.forEach { it.cancel() }
            running.clear()
            val now = System.currentTimeMillis()
            jobs.replaceAll { job ->
                if (!job.active) {
                    job
                } else {
                    job.copy(
                        status = TransferStatus.FAILED,
                        failure = TransferFailure(kind),
                        bytesPerSecond = 0L,
                        etaMillis = null,
                        finishedAt = now,
                    ).also { failed += it }
                }
            }
            speedSamples.clear()
            refreshLocked()
        }
        persist(true)
        failed.forEach { _events.tryEmit(TransferEvent.Failed(it)) }
    }

    private fun hasActiveDownload(parent: Uri, name: String): Boolean = synchronized(lock) {
        jobs.any { it.active && it.kind == TransferKind.DOWNLOAD && it.parent == parent.toString() && it.name == name }
    }

    private fun hasActiveUpload(folderId: String, name: String): Boolean = synchronized(lock) {
        jobs.any { it.active && it.kind == TransferKind.UPLOAD && it.folderId == folderId && it.cloudName == name }
    }

    private fun temporaryName(job: TransferJob): String {
        val suffix = " (cirrus ${job.id})"
        val name = job.name
        val dot = name.lastIndexOf('.')
        return if (dot > 0) {
            name.substring(0, dot).take((200 - suffix.length).coerceAtLeast(1)) + suffix + name.substring(dot)
        } else {
            name.take((200 - suffix.length).coerceAtLeast(1)) + suffix
        }
    }

    private fun stagedName(name: String): String {
        val safe = sanitizedUploadName(name).replace(Regex("[^A-Za-z0-9._ -]"), "_")
        return safe.take(120).ifBlank { "upload" }
    }

    private fun mimeOf(item: DriveItem): String {
        val extension = item.extension ?: item.name.substringAfterLast('.', "")
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.lowercase(Locale.ROOT))
            ?: "application/octet-stream"
    }

    private fun previewFile(item: DriveItem): File {
        val directory = File(context.cacheDir, "preview").apply { mkdirs() }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${item.documentId}|${item.etag}|${item.size}|${item.name}".toByteArray(Charsets.UTF_8))
        val hash = buildString { digest.forEach { byte -> append(byte.toInt().and(0xff).toString(16).padStart(2, '0')) } }
        val extension = (item.extension ?: item.name.substringAfterLast('.', ""))
            .takeIf { it.length in 1..10 && it.all(Char::isLetterOrDigit) } ?: "bin"
        val readable = sanitizedUploadName(item.name, "file")
            .take(50)
            .ifBlank { "file.$extension" }
        return File(directory, "${hash.take(16)}-$readable")
    }

    private fun prunePreviews(current: File) {
        val files = current.parentFile?.listFiles()?.filter { it.isFile && it != current } ?: return
        var total = files.sumOf { it.length() }
        var count = files.size
        files.sortedBy { it.lastModified() }.forEach { file ->
            if (count <= 120 && total <= 400L * 1024 * 1024) return@forEach
            total -= file.length()
            count--
            file.delete()
        }
    }

    private class SessionMissing : Exception()

    private class TransferFault(val kind: FailureKind, val detail: String? = null) : Exception()

    private class PartialDestinationFailure(cause: Throwable) : Exception(cause)

    private enum class ReplaceStage { TRASH, RENAME }

    private class ReplaceFailure(val stage: ReplaceStage, val tempName: String) : Exception()
}
