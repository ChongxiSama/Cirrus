package us.chongxi.cirrus.provider

import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import us.chongxi.cirrus.CirrusApplication
import us.chongxi.cirrus.CirrusContainer
import us.chongxi.cirrus.R
import us.chongxi.cirrus.api.DriveFolder
import us.chongxi.cirrus.api.DriveItem
import us.chongxi.cirrus.api.ICloudClient
import us.chongxi.cirrus.data.FolderSnapshot
import us.chongxi.cirrus.ui.previewMime
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

class CirrusDocumentsProvider : DocumentsProvider() {
    private val itemIndex = ConcurrentHashMap<String, DriveItem>()
    private val parentIndex = ConcurrentHashMap<String, String>()

    override fun onCreate(): Boolean = true

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_ROOT_PROJECTION)
        val ctx = context ?: return result
        val container = appContainer(ctx) ?: return result
        val signedIn = container.client.hasSession || File(ctx.noBackupFilesDir, "icloud-session.enc").exists()
        if (!signedIn) return result

        result.newRow().apply {
            add(Root.COLUMN_ROOT_ID, ROOT_ID)
            add(Root.COLUMN_DOCUMENT_ID, ROOT_DOC_ID)
            add(Root.COLUMN_TITLE, ctx.getString(R.string.app_name))
            add(Root.COLUMN_SUMMARY, ctx.getString(R.string.drive_home_title))
            add(Root.COLUMN_ICON, R.mipmap.ic_launcher)
            add(
                Root.COLUMN_FLAGS,
                Root.FLAG_SUPPORTS_CREATE or Root.FLAG_SUPPORTS_IS_CHILD,
            )
            add(Root.COLUMN_MIME_TYPES, "*/*")
        }
        return result
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        if (documentId == ROOT_DOC_ID) {
            val ctx = context ?: throw FileNotFoundException("Missing context")
            result.newRow().apply {
                add(Document.COLUMN_DOCUMENT_ID, ROOT_DOC_ID)
                add(Document.COLUMN_DISPLAY_NAME, ctx.getString(R.string.drive_home_title))
                add(Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
                add(Document.COLUMN_LAST_MODIFIED, 0L)
                add(Document.COLUMN_SIZE, 0L)
                add(Document.COLUMN_FLAGS, Document.FLAG_DIR_SUPPORTS_CREATE)
            }
            return result
        }
        val (_, driveId) = decodeDocId(documentId)
        val item = itemIndex[driveId] ?: resolveFromParentCache(driveId)
            ?: throw FileNotFoundException("Unknown document: $documentId")
        appendItemRow(result, item)
        return result
    }

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val ctx = context ?: throw FileNotFoundException("Missing context")
        val container = appContainer(ctx) ?: throw FileNotFoundException("App container unavailable")
        val folderId = decodeFolderId(parentDocumentId)
        val folder = runSaf {
            loadFolder(container, folderId)
        }
        val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        folder.items.forEach { appendItemRow(result, it) }
        return result
    }

    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?,
    ): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException("Only read mode is supported")
        val ctx = context ?: throw FileNotFoundException("Missing context")
        val container = appContainer(ctx) ?: throw FileNotFoundException("App container unavailable")
        val (isDir, driveId) = decodeDocId(documentId)
        if (isDir) throw FileNotFoundException("Cannot open directory as file")

        val item = itemIndex[driveId] ?: resolveFromParentCache(driveId)
            ?: throw FileNotFoundException("Document not found: $documentId")
        if ((item.size ?: 0L) > MAX_OPEN_BYTES) {
            throw FileNotFoundException("File exceeds 200 MB limit")
        }

        val cacheDir = File(ctx.cacheDir, "saf_preview").apply { mkdirs() }
        val target = cacheFileFor(cacheDir, item)
        if (!target.isFile || (item.size != null && target.length() != item.size)) {
            runSaf(signal = signal, timeoutMs = 120_000L) {
                if (!container.restoreSession()) throw FileNotFoundException("Session expired")
                val temp = File(cacheDir, "${target.name}.part")
                try {
                    container.client.download(item, temp) { _, _ -> }
                    if (!temp.renameTo(target)) {
                        temp.copyTo(target, overwrite = true)
                        temp.delete()
                    }
                    pruneCache(cacheDir)
                } catch (t: Throwable) {
                    temp.delete()
                    throw t
                }
            }
        }
        return ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        if (mimeType != Document.MIME_TYPE_DIR) {
            throw FileNotFoundException("Creating non-folder documents is not supported yet")
        }
        val ctx = context ?: throw FileNotFoundException("Missing context")
        val container = appContainer(ctx) ?: throw FileNotFoundException("App container unavailable")
        val parentId = decodeFolderId(parentDocumentId)
        val created = runSaf {
            if (!container.restoreSession()) throw FileNotFoundException("Session expired")
            container.client.createFolder(parentId, displayName)
            container.folders.remove(parentId)
            val refreshed = loadFolder(container, parentId, forceRefresh = true)
            refreshed.items.firstOrNull { it.folder && it.name == displayName }
                ?: throw FileNotFoundException("Created folder not found")
        }
        return encodeDocId(created)
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        val ctx = context ?: throw FileNotFoundException("Missing context")
        val container = appContainer(ctx) ?: throw FileNotFoundException("App container unavailable")
        val (_, driveId) = decodeDocId(documentId)
        val item = itemIndex[driveId] ?: resolveFromParentCache(driveId)
            ?: throw FileNotFoundException("Document not found: $documentId")
        runSaf {
            if (!container.restoreSession()) throw FileNotFoundException("Session expired")
            container.client.rename(item, displayName)
            parentIndex[item.id]?.let { container.folders.remove(it) }
            itemIndex[item.id] = item.copy(name = displayName)
        }
        return documentId
    }

    override fun deleteDocument(documentId: String) {
        val ctx = context ?: throw FileNotFoundException("Missing context")
        val container = appContainer(ctx) ?: throw FileNotFoundException("App container unavailable")
        val (_, driveId) = decodeDocId(documentId)
        val item = itemIndex[driveId] ?: resolveFromParentCache(driveId)
            ?: throw FileNotFoundException("Document not found: $documentId")
        runSaf {
            if (!container.restoreSession()) throw FileNotFoundException("Session expired")
            container.client.trash(listOf(item))
            parentIndex.remove(item.id)?.let { container.folders.remove(it) }
            itemIndex.remove(item.id)
        }
        revokeDocumentPermission(documentId)
    }

    override fun moveDocument(
        sourceDocumentId: String,
        sourceParentDocumentId: String,
        targetParentDocumentId: String,
    ): String {
        val ctx = context ?: throw FileNotFoundException("Missing context")
        val container = appContainer(ctx) ?: throw FileNotFoundException("App container unavailable")
        val (_, driveId) = decodeDocId(sourceDocumentId)
        val item = itemIndex[driveId] ?: resolveFromParentCache(driveId)
            ?: throw FileNotFoundException("Document not found: $sourceDocumentId")
        val sourceParentId = decodeFolderId(sourceParentDocumentId)
        val targetParentId = decodeFolderId(targetParentDocumentId)
        runSaf {
            if (!container.restoreSession()) throw FileNotFoundException("Session expired")
            container.client.move(listOf(item), targetParentId)
            container.folders.remove(sourceParentId)
            container.folders.remove(targetParentId)
            parentIndex[item.id] = targetParentId
        }
        return sourceDocumentId
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean {
        if (documentId == ROOT_DOC_ID) return false
        val parentFolderId = runCatching { decodeFolderId(parentDocumentId) }.getOrNull() ?: return false
        val (_, childId) = runCatching { decodeDocId(documentId) }.getOrNull() ?: return false
        var current: String? = childId
        val visited = HashSet<String>()
        while (current != null && visited.add(current)) {
            val p = parentIndex[current] ?: return false
            if (p == parentFolderId) return true
            current = p
        }
        return false
    }

    private suspend fun loadFolder(
        container: CirrusContainer,
        folderId: String,
        forceRefresh: Boolean = false,
    ): DriveFolder {
        if (!forceRefresh) {
            val cached = container.folders.read(folderId)
            if (cached != null && System.currentTimeMillis() - cached.fetchedAt < FOLDER_TTL_MS) {
                indexFolder(folderId, cached.folder)
                return cached.folder
            }
        }
        if (!container.restoreSession()) {
            val fallback = container.folders.read(folderId)
            if (fallback != null) {
                indexFolder(folderId, fallback.folder)
                return fallback.folder
            }
            throw FileNotFoundException("Session expired")
        }
        val fresh = container.client.listFolder(folderId)
        container.folders.write(FolderSnapshot(fresh, System.currentTimeMillis()))
        indexFolder(folderId, fresh)
        return fresh
    }

    private fun indexFolder(parentId: String, folder: DriveFolder) {
        folder.items.forEach { item ->
            itemIndex[item.id] = item
            parentIndex[item.id] = parentId
        }
    }

    private fun resolveFromParentCache(driveId: String): DriveItem? {
        val ctx = context ?: return null
        val container = appContainer(ctx) ?: return null
        val parentId = parentIndex[driveId] ?: return null
        val cached = container.folders.read(parentId) ?: return null
        indexFolder(parentId, cached.folder)
        return itemIndex[driveId]
    }

    private fun appendItemRow(cursor: MatrixCursor, item: DriveItem) {
        val mime = if (item.folder) Document.MIME_TYPE_DIR else (item.previewMime() ?: "application/octet-stream")
        val editable = item.shareId == null
        var flags = 0
        if (item.folder && editable) {
            flags = flags or Document.FLAG_DIR_SUPPORTS_CREATE
        }
        if (editable) {
            flags = flags or Document.FLAG_SUPPORTS_RENAME or Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_MOVE
        }
        cursor.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, encodeDocId(item))
            add(Document.COLUMN_DISPLAY_NAME, item.name)
            add(Document.COLUMN_MIME_TYPE, mime)
            add(Document.COLUMN_SIZE, item.size ?: 0L)
            add(Document.COLUMN_LAST_MODIFIED, item.modifiedAt ?: 0L)
            add(Document.COLUMN_FLAGS, flags)
        }
    }

    private fun encodeDocId(item: DriveItem): String {
        val prefix = if (item.folder) PREFIX_DIR else PREFIX_FILE
        val encoded = Base64.encodeToString(
            item.id.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        return prefix + encoded
    }

    private fun decodeFolderId(documentId: String): String {
        if (documentId == ROOT_DOC_ID) return ICloudClient.ROOT
        val (isDir, id) = decodeDocId(documentId)
        if (!isDir) throw FileNotFoundException("Not a directory: $documentId")
        return id
    }

    private fun decodeDocId(documentId: String): Pair<Boolean, String> {
        val isDir = when {
            documentId.startsWith(PREFIX_DIR) -> true
            documentId.startsWith(PREFIX_FILE) -> false
            else -> throw FileNotFoundException("Invalid document id: $documentId")
        }
        val payload = documentId.substring(2)
        if (payload.isEmpty()) throw FileNotFoundException("Empty document id")
        val decoded = runCatching {
            String(Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
        }.getOrNull()?.takeIf(String::isNotBlank)
            ?: throw FileNotFoundException("Malformed document id")
        return isDir to decoded
    }

    private fun <T> runSaf(
        signal: CancellationSignal? = null,
        timeoutMs: Long = 20_000L,
        block: suspend () -> T,
    ): T {
        return try {
            runBlocking(Dispatchers.IO) {
                val scopeJob = coroutineContext[Job]
                signal?.setOnCancelListener { scopeJob?.cancel() }
                withTimeout(timeoutMs) {
                    block()
                }
            }
        } catch (e: FileNotFoundException) {
            throw e
        } catch (t: Throwable) {
            throw FileNotFoundException(t.message ?: "Operation failed")
        }
    }

    private fun appContainer(ctx: Context): CirrusContainer? =
        runCatching { CirrusApplication.container(ctx) }.getOrNull()

    private fun cacheFileFor(dir: File, item: DriveItem): File {
        val key = "${item.id}_${item.size ?: -1}_${item.modifiedAt ?: -1}"
        val digest = MessageDigest.getInstance("SHA-1").digest(key.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return File(dir, hex)
    }

    private fun pruneCache(dir: File) {
        val files = dir.listFiles { f -> f.isFile && !f.name.endsWith(".part") } ?: return
        var total = files.sumOf { it.length() }
        if (total <= MAX_CACHE_BYTES) return
        files.sortedBy { it.lastModified() }.forEach { f ->
            if (total <= MAX_CACHE_BYTES) return
            total -= f.length()
            f.delete()
        }
    }

    private companion object {
        const val ROOT_ID = "icloud_drive"
        const val ROOT_DOC_ID = "root"
        const val PREFIX_DIR = "f:"
        const val PREFIX_FILE = "d:"
        const val FOLDER_TTL_MS = 60_000L
        const val MAX_OPEN_BYTES = 200L * 1024 * 1024
        const val MAX_CACHE_BYTES = 512L * 1024 * 1024

        val DEFAULT_ROOT_PROJECTION = arrayOf(
            Root.COLUMN_ROOT_ID,
            Root.COLUMN_MIME_TYPES,
            Root.COLUMN_FLAGS,
            Root.COLUMN_ICON,
            Root.COLUMN_TITLE,
            Root.COLUMN_SUMMARY,
            Root.COLUMN_DOCUMENT_ID,
        )

        val DEFAULT_DOCUMENT_PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_FLAGS,
            Document.COLUMN_SIZE,
        )
    }
}
