package us.chongxi.cirrus.ui

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import us.chongxi.cirrus.BuildConfig
import us.chongxi.cirrus.CirrusContainer
import us.chongxi.cirrus.R
import us.chongxi.cirrus.api.ArchiveService
import us.chongxi.cirrus.api.AccountProfile
import us.chongxi.cirrus.api.ApiFailure
import us.chongxi.cirrus.api.AppleApiException
import us.chongxi.cirrus.api.AppleDnsException
import us.chongxi.cirrus.api.AuthChallenge
import us.chongxi.cirrus.api.DriveFolder
import us.chongxi.cirrus.api.DriveItem
import us.chongxi.cirrus.api.DriveListKind
import us.chongxi.cirrus.api.DriveNotice
import us.chongxi.cirrus.api.FamilyInfo
import us.chongxi.cirrus.api.ICloudClient
import us.chongxi.cirrus.api.IcloudPlanInfo
import us.chongxi.cirrus.api.PhotoAlbum
import us.chongxi.cirrus.api.PhotoCursor
import us.chongxi.cirrus.api.StorageUsage
import us.chongxi.cirrus.api.TrustedPhone
import us.chongxi.cirrus.api.sanitizedUploadName
import us.chongxi.cirrus.auth.VaultException
import us.chongxi.cirrus.data.FolderSnapshot
import us.chongxi.cirrus.transfer.FailureKind
import us.chongxi.cirrus.transfer.TransferEvent
import us.chongxi.cirrus.transfer.TransferJob
import us.chongxi.cirrus.transfer.TransferKind
import us.chongxi.cirrus.transfer.TransferStatus
import us.chongxi.cirrus.update.UpdateChecker
import us.chongxi.cirrus.update.UpdateInfo
import java.io.File

internal enum class Screen { LOGIN, VERIFY, FILES }

internal data class DriveSearchResult(val item: DriveItem, val parent: List<FolderLocation>)

internal data class DriveSearchProgress(
    val matches: List<DriveSearchResult> = emptyList(),
    val scannedFolders: Int = 0,
    val incomplete: Boolean = false,
    val finished: Boolean = false,
)

internal data class FolderLocation(val id: String, val name: String, val shareId: String? = null)

internal data class MoveDestination(
    val path: List<FolderLocation>,
    val folders: List<DriveItem>,
    val loading: Boolean = false,
    val error: String? = null,
)

internal data class PendingUpload(
    val folderId: String,
    val folderName: String,
    val sources: List<Uri>,
    val names: List<String>,
    val totals: List<Long?>,
    val persisted: List<Boolean>,
    val conflicts: Map<Int, DriveItem?>,
    val reservedNames: Set<String>,
)

internal enum class UploadConflictChoice { KEEP_BOTH, SKIP, REPLACE }

internal data class PendingFolderUpload(val tree: Uri, val name: String)

/** Files another app sent here, waiting for the user to confirm the upload. */
internal data class SharedUpload(val uris: List<Uri>, val folderName: String)

internal data class PreviewFile(val path: String, val mime: String, val name: String)

/** One image in the viewer's gallery; `path` is set once the file is cached locally. */
internal data class PreviewImage(
    val item: DriveItem,
    val path: String? = null,
    val loading: Boolean = false,
)

/** The read-only Drive lists the web client exposes outside a folder. */
internal enum class LibraryKind(val titleRes: Int) {
    TRASH(R.string.library_trash_title),
    RECENT(R.string.library_recent_title),
    FAVORITES(R.string.library_favorites_title),
    SHARED_BY_ME(R.string.library_shared_by_me),
    SHARED_WITH_ME(R.string.library_shared_with_me);

    val isShared: Boolean get() = this == SHARED_BY_ME || this == SHARED_WITH_ME
}

internal data class LibraryState(
    val kind: LibraryKind,
    val items: List<DriveItem> = emptyList(),
    val loading: Boolean = false,
    val moreLoading: Boolean = false,
    val nextPage: String? = null,
    val error: String? = null,
)

internal data class CirrusState(
    val screen: Screen = Screen.LOGIN,
    val restoring: Boolean = true,
    val busy: Boolean = false,
    val refreshing: Boolean = false,
    val status: String = "",
    val error: String? = null,
    val canRetry: Boolean = false,
    val sessionExpired: Boolean = false,
    val challenge: AuthChallenge? = null,
    val smsSent: Boolean = false,
    val devicePromptSent: Boolean = false,
    val requestingDeviceCode: Boolean = false,
    val codeVerified: Boolean = false,
    val path: List<FolderLocation> = emptyList(),
    val items: List<DriveItem> = emptyList(),
    val complete: Boolean = true,
    val expectedCount: Long? = null,
    val transfers: List<TransferJob> = emptyList(),
    val transferActive: Int = 0,
    val notice: String? = null,
    val moveDestination: MoveDestination? = null,
    val preview: PreviewFile? = null,
    val previewImages: List<PreviewImage> = emptyList(),
    val previewStart: Int = 0,
    val pendingPreview: TransferJob? = null,
    val profile: AccountProfile? = null,
    val avatar: ByteArray? = null,
    val family: FamilyInfo? = null,
    val familyLoading: Boolean = false,
    val icloudPlan: IcloudPlanInfo? = null,
    val planLoading: Boolean = false,
    val storage: StorageUsage? = null,
    val storageLoading: Boolean = false,
    val storageAt: Long = 0L,
    val cacheBytes: Long = 0L,
    val cacheBusy: Boolean = false,
    val pendingUpload: PendingUpload? = null,
    val pendingFolderUpload: PendingFolderUpload? = null,
    val sharedUpload: SharedUpload? = null,
    val cacheAt: Long? = null,
    val cacheStale: Boolean = false,
    val library: LibraryState? = null,
    val update: UpdateInfo? = null,
)

internal class CirrusViewModel(private val container: CirrusContainer, context: Context) : ViewModel() {
    private val strings = context.applicationContext
    private val client = container.client
    private val folders = container.folders
    private val transfers = container.transfers
    private val updateChecker = UpdateChecker()
    private val rootPath = listOf(FolderLocation(ICloudClient.ROOT, strings.getString(R.string.icloud_drive_root)))
    private val mutable = MutableStateFlow(CirrusState(path = rootPath))
    private val clientMutex = Mutex()
    private val folderLoads = FolderLoads(viewModelScope) { location, onPartial ->
        fetchFolder(location.id, location.shareId, onPartial)
    }
    private var backgroundRefresh: Job? = null
    private var refreshDebounce: Job? = null
    private var pendingRetry: (() -> Unit)? = null
    private val pendingShare = mutableListOf<Uri>()
    private val announcedBatches = mutableSetOf<Long>()
    private var moveToken = 0
    private var openToken = 0
    private var storageLoading = false
    private var storageFetchedAt = 0L
    private var avatarLoading = false
    private var avatarFetchedAt = 0L
    private var familyLoading = false
    private var familyFetchedAt = 0L
    private var planLoading = false
    private var planFetchedAt = 0L
    val state = mutable.asStateFlow()
    var downloadSelection: DriveItem? = null

    private fun text(id: Int, vararg args: Any): String = strings.getString(id, *args)

    private fun blockSharedWrite(items: List<DriveItem> = emptyList()): Boolean {
        val shared = mutable.value.path.lastOrNull()?.shareId != null || items.any { it.shareId != null }
        if (!shared) return false
        mutable.update { it.copy(notice = text(R.string.shared_read_only)) }
        return true
    }

    private fun plural(id: Int, count: Int, vararg args: Any): String =
        strings.resources.getQuantityString(id, count, *args)

    init {
        viewModelScope.launch {
            transfers.state.collect { snapshot ->
                mutable.update {
                    it.copy(
                        transfers = snapshot.jobs,
                        transferActive = snapshot.jobs.count { job -> job.active && job.kind != TransferKind.PREVIEW },
                    )
                }
            }
        }
        viewModelScope.launch {
            transfers.events.collect { event -> onTransferEvent(event) }
        }
        viewModelScope.launch {
            val update = updateChecker.check(BuildConfig.VERSION_NAME) ?: return@launch
            mutable.update { it.copy(update = update) }
        }
        restoreSession()
    }

    private fun restoreSession(): Unit = action(text(R.string.status_restore), retry = { restoreSession() }) {
        if (container.restoreSession()) {
            val path = mutable.value.path
            val cached = withContext(Dispatchers.IO) { folders.read(path.last().id) }
            mutable.update { it.copy(screen = Screen.FILES) }
            if (cached != null) {
                showFolder(path, cached.folder, cached.fetchedAt, stale = false)
            }
            if (!container.offlineRestore) transfers.resume()
            refreshFolder()
        }
    }

    suspend fun photoAlbums() = clientMutex.withLock { client.photos.albums() }
    suspend fun photoPage(favorites: Boolean, album: PhotoAlbum?, cursor: PhotoCursor?) =
        clientMutex.withLock { client.photos.page(favorites, album, cursor) }
    suspend fun photoThumbnail(url: String) = client.photoThumbnail(url)

    suspend fun accountDevices() = clientMutex.withLock { client.accountDevices() }
    suspend fun accountArchives(kind: ArchiveService) = clientMutex.withLock { client.accountArchives(kind) }
    suspend fun restoreAccountArchive(kind: ArchiveService, id: String) = clientMutex.withLock {
        client.restoreAccountArchive(kind, id)
    }

    fun messageFor(e: Exception): String = when (e) {
        is AppleApiException -> e.failure?.let { failureText(it, e.args) } ?: e.message ?: text(R.string.error_generic)
        is AppleDnsException -> text(R.string.error_dns_detail, e.host, e.network)
        is VaultException -> text(R.string.error_keystore)
        is java.net.SocketTimeoutException -> text(R.string.error_timeout)
        is java.net.UnknownHostException -> text(R.string.error_dns)
        is java.net.ConnectException -> text(R.string.error_connect)
        is javax.net.ssl.SSLException -> text(R.string.error_tls)
        is java.io.IOException -> text(R.string.error_io)
        is JSONException -> text(R.string.error_json)
        is java.security.GeneralSecurityException -> text(R.string.error_keystore)
        is IllegalArgumentException, is IllegalStateException -> e.message ?: text(R.string.error_generic)
        else -> text(R.string.error_generic)
    }

    private fun failureText(failure: ApiFailure, args: List<Any>): String {
        val values = args.toTypedArray()
        return when (failure) {
            ApiFailure.SESSION -> text(R.string.error_session_expired)
            ApiFailure.ACCESS -> text(R.string.error_access)
            ApiFailure.MFA -> text(R.string.error_mfa)
            ApiFailure.SETUP -> text(R.string.error_setup)
            ApiFailure.RATE_LIMIT -> text(R.string.error_rate_limited)
            ApiFailure.SERVER -> text(R.string.error_server, *values)
            ApiFailure.HTTP -> text(R.string.error_http, *values)
            ApiFailure.REDIRECT -> text(R.string.error_redirect)
            ApiFailure.BAD_CREDENTIALS -> text(R.string.error_credentials)
            ApiFailure.CODE_FORMAT -> text(R.string.error_code_format)
            ApiFailure.CODE_INVALID -> text(R.string.error_code_invalid)
            ApiFailure.DEVICE_SETUP -> text(R.string.error_device_setup)
            ApiFailure.DEVICE_UNAVAILABLE -> text(R.string.error_device_unavailable)
            ApiFailure.DEVICE_TIMEOUT -> text(R.string.error_device_timeout)
            ApiFailure.DEVICE_CLOSED -> text(R.string.error_device_closed)
            ApiFailure.FOLDER_DATA -> text(R.string.error_folder_data)
            ApiFailure.FOLDER_STATUS -> text(R.string.error_folder_status, *values)
            ApiFailure.DRIVE_ACCESS -> text(R.string.error_drive_access)
            ApiFailure.DRIVE_TIMEOUT -> text(R.string.error_drive_timeout)
            ApiFailure.ITEM_EDIT -> text(R.string.error_refresh_needed)
            ApiFailure.RESULT -> text(R.string.error_no_result)
            ApiFailure.UPLOAD_SESSION -> text(R.string.error_upload_session)
            ApiFailure.EMPTY_FILE -> text(R.string.error_empty_file)
            ApiFailure.RESPONSE_TOO_LARGE -> text(R.string.error_too_large)
            ApiFailure.NO_ADDRESS -> text(R.string.error_no_address)
            ApiFailure.INVALID_NAME -> text(R.string.error_invalid_name)
            ApiFailure.SAME_DESTINATION -> text(R.string.error_same_destination)
            ApiFailure.INCOMPLETE -> {
                val count = (values.firstOrNull() as? Int) ?: 0
                plural(R.plurals.plural_incomplete, count, count)
            }
            ApiFailure.REPLACE_PARTIAL -> {
                val count = (values.firstOrNull() as? Int) ?: 0
                plural(R.plurals.plural_replace_partial, count, count)
            }
            ApiFailure.DATA -> text(R.string.error_json)
            ApiFailure.KEYSTORE -> text(R.string.error_keystore)
            ApiFailure.SRP -> text(R.string.error_srp)
        }
    }

    private fun action(status: String, refreshing: Boolean = false, retry: (() -> Unit)? = null,
                       navigating: Boolean = false, block: suspend () -> Unit) {
        if (mutable.value.busy) {
            mutable.update { it.copy(notice = text(R.string.notice_busy)) }
            return
        }
        backgroundRefresh?.cancel()
        val reads = if (navigating) emptyList() else {
            ++openToken
            folderLoads.cancel()
        }
        pendingRetry = retry
        mutable.update {
            it.copy(busy = true, refreshing = refreshing, status = status, error = null, canRetry = false,
                notice = null, sessionExpired = false)
        }
        viewModelScope.launch {
            try {
                reads.joinAll()
                clientMutex.withLock { block() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutable.update {
                    it.copy(
                        error = messageFor(e),
                        canRetry = retry != null,
                        sessionExpired = e is AppleApiException && e.failure == ApiFailure.SESSION,
                    )
                }
            } finally {
                mutable.update {
                    it.copy(busy = false, refreshing = false, status = "", restoring = false,
                        devicePromptSent = client.devicePromptReady, requestingDeviceCode = false,
                        codeVerified = client.secondFactorAccepted, profile = client.accountProfile)
                }
                flushShared()
            }
        }
    }

    fun retryLast() {
        val retry = pendingRetry ?: return
        pendingRetry = null
        retry()
    }

    fun enqueueShared(uris: List<Uri>) {
        // Only content URIs carry a grant; a file:// path from another app is not a trusted share.
        val usable = uris.filter { it.scheme == ContentResolver.SCHEME_CONTENT }.distinct()
        if (usable.isEmpty()) return
        if (mutable.value.screen == Screen.FILES) {
            mutable.update { it.copy(sharedUpload = SharedUpload(usable, folderLabel())) }
        } else {
            pendingShare += usable
        }
    }

    private fun flushShared() {
        if (pendingShare.isEmpty() || mutable.value.screen != Screen.FILES) return
        val uris = pendingShare.toList().filter { it.scheme == ContentResolver.SCHEME_CONTENT }
        pendingShare.clear()
        if (uris.isNotEmpty()) mutable.update { it.copy(sharedUpload = SharedUpload(uris, folderLabel())) }
    }

    fun confirmSharedUpload() {
        val request = mutable.value.sharedUpload ?: return
        mutable.update { it.copy(sharedUpload = null) }
        enqueueUploads(request.uris)
    }

    fun cancelSharedUpload() {
        mutable.update { it.copy(sharedUpload = null) }
    }

    fun signIn(account: String, password: CharArray) {
        if (state.value.busy) { password.fill('\u0000'); return }
        action(text(R.string.status_sign_in)) {
            val challenge = try { client.signIn(account, password) } finally { password.fill('\u0000') }
            if (challenge != null) {
                mutable.update { it.copy(screen = Screen.VERIFY, challenge = challenge, smsSent = false, codeVerified = false) }
                if (challenge.hasTrustedDevices && !challenge.securityKeyRequired) {
                    mutable.update { it.copy(status = text(R.string.status_request_device), requestingDeviceCode = true) }
                    client.requestDeviceCode()
                }
            } else {
                container.sessionOpened()
                mutable.update { it.copy(screen = Screen.FILES) }
                transfers.resume()
                refreshFolder()
            }
        }
    }

    fun sendSms(phone: TrustedPhone) = action(text(R.string.status_send_sms)) {
        mutable.update { it.copy(smsSent = false, devicePromptSent = false) }
        client.sendSms(phone); mutable.update { it.copy(smsSent = true) }
    }

    fun requestDeviceCode() = action(text(R.string.status_request_device)) {
        mutable.update { it.copy(smsSent = false, devicePromptSent = false, requestingDeviceCode = true, codeVerified = false) }
        client.requestDeviceCode()
    }

    fun verify(code: String) = action(text(R.string.status_verify)) {
        client.verifyCode(code) { mutable.update { it.copy(codeVerified = true) } }
        container.sessionOpened()
        mutable.update { it.copy(screen = Screen.FILES, challenge = null) }
        transfers.resume()
        refreshFolder()
    }

    private suspend fun refreshFolder() {
        client.requestDriveAccess { notice ->
            mutable.update {
                it.copy(status = when (notice) {
                    DriveNotice.APPROVE_ON_DEVICE -> text(R.string.status_approve_access)
                    DriveNotice.WAITING_AUTHORIZATION -> text(R.string.status_waiting_access)
                })
            }
        }
        val path = mutable.value.path
        try {
            if (mutable.value.cacheAt == null) {
                showFirstResult(path, folderLoads.start(path.last()))
            } else {
                showFolder(path, fetchFolder(path.last().id), System.currentTimeMillis(), stale = false)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (mutable.value.cacheAt != null || mutable.value.items.isNotEmpty()) {
                mutable.update { it.copy(cacheStale = true) }
            }
            throw e
        }
    }

    fun refresh(): Unit = action(text(R.string.status_read_folder), refreshing = true, retry = { refresh() }) { refreshFolder() }

    fun open(item: DriveItem) {
        openPath(mutable.value.path + FolderLocation(item.id, item.name, item.shareId))
    }

    fun back() {
        if (mutable.value.path.size > 1) openPath(mutable.value.path.dropLast(1))
    }

    fun goToAncestor(index: Int) {
        val path = mutable.value.path
        if (index in 0 until path.lastIndex) openPath(path.take(index + 1))
    }

    fun searchDrive(query: String) = flow {
        val term = query.trim()
        if (term.isEmpty()) return@flow
        val paths = ArrayDeque(listOf(rootPath))
        val visited = mutableSetOf<Pair<String, String?>>()
        val matches = mutableListOf<DriveSearchResult>()
        var scanned = 0
        var incomplete = false
        var online = true
        emit(DriveSearchProgress())
        while (paths.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val path = paths.removeFirst()
            val location = path.last()
            if (!visited.add(location.id to location.shareId)) continue

            val listing = if (online) {
                try {
                    client.listFolder(location.id, location.shareId).also {
                        folders.write(FolderSnapshot(it, System.currentTimeMillis()))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    incomplete = true
                    if (location.id == ICloudClient.ROOT || e !is AppleApiException ||
                        e.status in 500..599 || e.status in listOf(401, 421, 429)
                    ) {
                        online = false
                    }
                    null
                }
            } else {
                null
            }
            val folder = listing ?: folders.read(location.id)?.folder
            if (listing?.complete != true) incomplete = true
            scanned++
            val before = matches.size
            folder?.items.orEmpty().forEach { item ->
                if (item.name.contains(term, ignoreCase = true)) matches += DriveSearchResult(item, path)
                if (item.folder) paths.addLast(path + FolderLocation(item.id, item.name, item.shareId))
            }
            if (matches.size != before || scanned % 8 == 0) {
                emit(DriveSearchProgress(matches.toList(), scanned, incomplete))
            }
        }
        emit(DriveSearchProgress(matches.sortedBy { it.item.name.lowercase() }, scanned, incomplete, finished = true))
    }.flowOn(Dispatchers.IO)

    fun openDriveSearchResult(result: DriveSearchResult) {
        val item = result.item
        openPath(if (item.folder) result.parent + FolderLocation(item.id, item.name, item.shareId) else result.parent)
    }

    private fun openPath(path: List<FolderLocation>) {
        if (mutable.value.busy) {
            mutable.update { it.copy(notice = text(R.string.notice_busy)) }
            return
        }
        val id = path.last().id
        val token = ++openToken
        backgroundRefresh?.cancel()
        val existing = folderLoads.pending(path.last())
        viewModelScope.launch {
            val snapshot = withContext(Dispatchers.IO) { folders.read(id) }
            if (token != openToken || mutable.value.busy) return@launch
            if (snapshot == null) {
                action(text(R.string.status_read_folder), retry = { openPath(path) }, navigating = true) {
                    showFirstResult(path, existing ?: folderLoads.start(path.last()))
                }
                return@launch
            }
            mutable.update {
                it.copy(error = null, notice = null, sessionExpired = false, cacheAt = snapshot.fetchedAt, cacheStale = false)
            }
            showFolder(path, snapshot.folder, snapshot.fetchedAt, stale = false)
            val fresh = System.currentTimeMillis() - snapshot.fetchedAt < CACHE_FRESH_MS
            if (existing == null && fresh && snapshot.folder.complete) return@launch
            observeFinal(path, existing ?: folderLoads.start(path.last()))
        }
    }

    private suspend fun showFirstResult(path: List<FolderLocation>, load: FolderLoad) {
        val first = load.first.await()
        showFolder(path, first, System.currentTimeMillis(), stale = false)
        if (!first.complete) observeFinal(path, load)
    }

    private fun observeFinal(path: List<FolderLocation>, load: FolderLoad) {
        val token = openToken
        backgroundRefresh = viewModelScope.launch {
            try {
                val folder = load.final.await()
                if (token == openToken && mutable.value.path == path) {
                    showFolder(path, folder, System.currentTimeMillis(), stale = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (token == openToken && mutable.value.path == path) mutable.update { it.copy(cacheStale = true) }
            }
        }
    }

    private suspend fun fetchFolder(
        id: String,
        shareId: String? = mutable.value.path.lastOrNull { it.id == id }?.shareId,
        onPartial: suspend (DriveFolder) -> Unit = {},
    ): DriveFolder {
        val folder = client.listFolder(id, shareId, onPartial)
        withContext(Dispatchers.IO) { folders.write(FolderSnapshot(folder, System.currentTimeMillis())) }
        if (container.offlineRestore) {
            container.networkAvailable()
            transfers.resume()
        }
        return folder
    }

    private fun showFolder(path: List<FolderLocation>, folder: DriveFolder, fetchedAt: Long, stale: Boolean) {
        mutable.update {
            it.copy(path = path, items = folder.items, complete = folder.complete, expectedCount = folder.expectedCount,
                cacheAt = fetchedAt, cacheStale = stale)
        }
    }

    fun createFolder(name: String) {
        if (blockSharedWrite()) return
        changeFolder(
            text(R.string.status_create_folder), text(R.string.notice_folder_created), 1,
        ) { id -> client.createFolder(id, checkedName(name)) }
    }

    fun rename(item: DriveItem, name: String) {
        if (blockSharedWrite(listOf(item))) return
        changeFolder(
            text(R.string.status_rename), text(R.string.notice_renamed), 1,
        ) { client.rename(item, checkedName(name)) }
    }

    fun trash(items: List<DriveItem>) {
        if (blockSharedWrite(items)) return
        changeFolder(
            text(R.string.status_trash), text(R.string.notice_trashed), items.size,
        ) { client.trash(items) }
    }

    fun openLibrary(kind: LibraryKind) {
        mutable.update {
            it.copy(library = LibraryState(kind, loading = true), error = null, canRetry = false, notice = null)
        }
        loadLibrary(kind)
    }

    fun refreshLibrary() {
        mutable.value.library?.let { loadLibrary(it.kind) }
    }

    fun loadMoreLibrary() {
        val library = mutable.value.library ?: return
        if (library.kind == LibraryKind.TRASH || library.loading || library.moreLoading || library.nextPage == null) return
        loadLibrary(library.kind, append = true)
    }

    private var libraryRequestId = 0L

    fun closeLibrary() {
        libraryRequestId++
        mutable.update { it.copy(library = null) }
    }

    fun openLibraryItem(item: DriveItem) {
        if (mutable.value.busy) return
        when {
            item.folder -> {
                mutable.update { it.copy(library = null) }
                openPath(rootPath + FolderLocation(item.id, item.name, item.shareId))
            }
            item.previewMime() != null -> preview(item)
        }
    }

    fun restoreFromTrash(items: List<DriveItem>) {
        if (items.isEmpty()) return
        action(text(R.string.status_restore_item), retry = { restoreFromTrash(items) }) {
            val changed = client.restoreFromTrash(items)
            mutable.update { it.copy(notice = completedNotice(changed, items.size, R.string.notice_restored)) }
            reloadLibrary()
        }
    }

    fun deleteForever(items: List<DriveItem>) {
        if (items.isEmpty()) return
        action(text(R.string.status_delete_forever), retry = { deleteForever(items) }) {
            val changed = client.deleteForever(items)
            mutable.update { it.copy(notice = completedNotice(changed, items.size, R.string.notice_deleted_forever)) }
            reloadLibrary()
        }
    }

    fun emptyTrash(): Unit = action(text(R.string.status_empty_trash), retry = { emptyTrash() }) {
        val folder = client.trashFolder()
        if (folder.items.isNotEmpty()) {
            val changed = client.deleteForever(folder.items)
            mutable.update { it.copy(notice = completedNotice(changed, folder.items.size, R.string.notice_trash_emptied)) }
        }
        reloadLibrary()
    }

    private fun loadLibrary(kind: LibraryKind, append: Boolean = false) {
        viewModelScope.launch {
            val start = mutable.value.library ?: return@launch
            if (start.kind != kind) return@launch
            val page = if (append) start.nextPage else null
            if (append && page == null) return@launch
            val requestId = ++libraryRequestId
            mutable.update { it.copy(library = it.library?.copy(loading = !append, moreLoading = append, error = null)) }
            try {
                clientMutex.withLock {
                    val loaded = if (kind == LibraryKind.TRASH) {
                        LibraryState(kind, items = client.trashFolder().items)
                    } else {
                        val result = client.listDrive(kind.api, page)
                        val existing = if (append) start.items else emptyList()
                        LibraryState(
                            kind,
                            items = (existing + result.items).distinctBy { it.id },
                            nextPage = result.nextPage?.takeUnless { it == page },
                        )
                    }
                    mutable.update { if (libraryRequestId == requestId && it.library?.kind == kind) it.copy(library = loaded) else it }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutable.update {
                    if (libraryRequestId == requestId && it.library?.kind == kind) {
                        it.copy(library = it.library.copy(loading = false, moreLoading = false, error = messageFor(e)))
                    } else {
                        it
                    }
                }
            }
        }
    }

    /** Reloads the open list after a change, inside the action that already holds the client lock. */
    private suspend fun reloadLibrary() {
        val library = mutable.value.library ?: return
        if (library.kind == LibraryKind.TRASH) {
            val items = client.trashFolder().items
            mutable.update { it.copy(library = it.library?.copy(items = items, loading = false, moreLoading = false, error = null)) }
        } else {
            val page = client.listDrive(library.kind.api)
            mutable.update {
                it.copy(library = it.library?.copy(items = page.items, nextPage = page.nextPage, loading = false, moreLoading = false, error = null))
            }
        }
    }

    private val LibraryKind.api: DriveListKind
        get() = when (this) {
            LibraryKind.FAVORITES -> DriveListKind.FAVORITES
            LibraryKind.RECENT -> DriveListKind.RECENT
            LibraryKind.SHARED_BY_ME -> DriveListKind.SHARED_BY_ME
            LibraryKind.SHARED_WITH_ME -> DriveListKind.SHARED_WITH_ME
            LibraryKind.TRASH -> throw IllegalStateException("Recently Deleted has its own endpoint")
        }

    private fun completedNotice(changed: Int, total: Int, success: Int): String =
        if (changed >= total) text(success) else text(R.string.notice_partial, changed, total)

    fun browseMoveDestination(path: List<FolderLocation>) {
        val token = ++moveToken
        mutable.update {
            it.copy(moveDestination = MoveDestination(path, it.moveDestination?.folders.orEmpty(), loading = true, error = null))
        }
        viewModelScope.launch {
            try {
                clientMutex.withLock {
                    val folder = fetchFolder(path.last().id)
                    if (token == moveToken) {
                        mutable.update {
                            it.copy(moveDestination = MoveDestination(path, folder.items.filter { item -> item.folder }))
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (token == moveToken) {
                    mutable.update {
                        it.copy(
                            moveDestination = MoveDestination(
                                path = path,
                                folders = emptyList(),
                                loading = false,
                                error = messageFor(e),
                            ),
                        )
                    }
                }
            }
        }
    }

    fun retryMoveDestination() {
        mutable.value.moveDestination?.let { browseMoveDestination(it.path) }
    }

    fun closeMoveDestination() {
        moveToken++
        mutable.update { it.copy(moveDestination = null) }
    }

    fun move(items: List<DriveItem>, destination: String) {
        if (blockSharedWrite(items)) return
        if (mutable.value.moveDestination?.path?.lastOrNull()?.shareId != null) {
            mutable.update { it.copy(notice = text(R.string.shared_read_only)) }
            return
        }
        if (items.any { it.id == destination } || mutable.value.path.lastOrNull()?.id == destination) {
            mutable.update {
                it.copy(
                    moveDestination = it.moveDestination?.copy(
                        loading = false,
                        error = text(R.string.error_same_destination),
                    ),
                )
            }
            return
        }
        changeFolder(
            text(R.string.status_move), text(R.string.notice_moved), items.size,
        ) { source ->
            if (source == destination) {
                throw AppleApiException(0, text(R.string.error_same_destination), ApiFailure.SAME_DESTINATION)
            }
            mutable.update { it.copy(moveDestination = null) }
            withContext(Dispatchers.IO) { folders.remove(destination) }
            client.move(items, destination)
        }
    }

    private fun checkedName(input: String): String {
        val name = input.trim()
        if (name.isEmpty() || name in listOf(".", "..") || name.any { it == '/' || it == '\u0000' }) {
            throw AppleApiException(0, text(R.string.error_invalid_name), ApiFailure.INVALID_NAME)
        }
        return name
    }

    private fun changeFolder(status: String, success: String, count: Int, change: suspend (String) -> Int): Unit =
        action(status, retry = { changeFolder(status, success, count, change) }) {
            val path = mutable.value.path
            val id = path.last().id
            withContext(Dispatchers.IO) { folders.remove(id) }
            val changed = try {
                change(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                try {
                    showFolder(path, fetchFolder(id, path.last().shareId), System.currentTimeMillis(), stale = false)
                } catch (refreshError: CancellationException) {
                    throw refreshError
                } catch (_: Exception) {
                }
                throw e
            }
            val notice = if (changed == count) success else text(R.string.notice_partial, changed, count)
            mutable.update { it.copy(notice = notice) }
            showFolder(path, fetchFolder(id, path.last().shareId), System.currentTimeMillis(), stale = false)
            if (changed < count) throw AppleApiException(0, text(R.string.error_incomplete, count - changed), ApiFailure.INCOMPLETE, listOf(count - changed))
        }

    fun download(item: DriveItem, destination: Uri) {
        runCatching {
            strings.contentResolver.takePersistableUriPermission(
                destination,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        transfers.enqueueDownload(transfers.newBatch(), currentFolderId(), folderLabel(), item, destination)
    }

    fun downloadAll(items: List<DriveItem>, tree: Uri) {
        if (items.isEmpty()) return
        if (!persistTree(tree)) {
            mutable.update { it.copy(notice = text(R.string.transfer_failure_permission)) }
            return
        }
        viewModelScope.launch {
            val path = mutable.value.path
            val folderName = folderLabel(path)
            val batch = transfers.newBatch()
            items.filter { !it.folder }.forEach { item ->
                transfers.enqueueDownload(batch, path.last().id, folderName, item, destination = null, tree = tree)
            }
            items.filter { it.folder }.forEach { folder ->
                transfers.enqueueFolderDownload(batch, path.last().id, folderName, folder, tree)
            }
            mutable.update {
                it.copy(notice = plural(R.plurals.plural_downloads_queued, items.size, items.size))
            }
        }
    }

    fun uploadFolder(tree: Uri) {
        if (blockSharedWrite()) return
        persistTree(tree)
        viewModelScope.launch {
            val raw = withContext(Dispatchers.IO) { documentName(tree) }
            val name = sanitizedUploadName(raw, text(R.string.upload_folder_unnamed))
            mutable.update { it.copy(pendingFolderUpload = PendingFolderUpload(tree, name)) }
        }
    }

    fun resolveFolderUpload(replaceExisting: Boolean) {
        val pending = mutable.value.pendingFolderUpload ?: return
        if (blockSharedWrite()) {
            mutable.update { it.copy(pendingFolderUpload = null) }
            return
        }
        mutable.update { it.copy(pendingFolderUpload = null) }
        val path = mutable.value.path
        val batch = transfers.newBatch()
        transfers.enqueueFolderUpload(batch, path.last().id, folderLabel(path), pending.tree, pending.name, replaceExisting)
        mutable.update { it.copy(notice = text(R.string.notice_folder_upload_queued, pending.name)) }
    }

    fun cancelFolderUpload() {
        mutable.update { it.copy(pendingFolderUpload = null) }
    }

    fun enqueueUploads(sources: List<Uri>) {
        if (sources.isEmpty() || mutable.value.pendingUpload != null) return
        if (blockSharedWrite()) return
        val target = mutable.value
        viewModelScope.launch {
            val path = target.path
            val folderName = folderLabel(path)
            val names = withContext(Dispatchers.IO) { sources.map(::displayName) }
            val totals = withContext(Dispatchers.IO) { sources.map(::sizeOf) }
            val persisted = withContext(Dispatchers.IO) { sources.map { persistRead(it) } }
            val existing = target.items.associateBy { it.name.lowercase() }
            val seen = mutableSetOf<String>()
            val conflicts = buildMap {
                names.forEachIndexed { index, name ->
                    val key = name.lowercase()
                    val match = existing[key]
                    if (!seen.add(key)) put(index, null)
                    else if (match != null) put(index, match.takeUnless { it.folder })
                }
            }
            if (mutable.value.pendingUpload != null) return@launch
            val pending = PendingUpload(path.last().id, folderName, sources, names, totals, persisted, conflicts, existing.keys + names.map { it.lowercase() })
            if (conflicts.isEmpty()) startUploads(pending, emptyMap())
            else mutable.update { it.copy(pendingUpload = pending) }
        }
    }

    fun resolveUploadConflicts(choices: Map<Int, UploadConflictChoice>) {
        val pending = mutable.value.pendingUpload ?: return
        if (blockSharedWrite()) {
            mutable.update { it.copy(pendingUpload = null) }
            return
        }
        mutable.update { it.copy(pendingUpload = null) }
        startUploads(pending, choices)
    }

    fun cancelPendingUpload() {
        mutable.update { it.copy(pendingUpload = null) }
    }

    private fun startUploads(pending: PendingUpload, choices: Map<Int, UploadConflictChoice>) {
        val indexes = pending.sources.indices.filter { choices[it] != UploadConflictChoice.SKIP }
        if (indexes.isEmpty()) return
        val reservedNames = pending.reservedNames.toMutableSet()
        val batch = transfers.newBatch()
        indexes.forEach { index ->
            val source = pending.sources[index]
            val original = pending.names[index]
            val conflict = pending.conflicts[index].takeIf { choices[index] == UploadConflictChoice.REPLACE }
            val name = if (conflict != null || index !in pending.conflicts) original else {
                val dot = original.lastIndexOf('.').takeIf { it > 0 } ?: original.length
                val stem = original.substring(0, dot)
                val extension = original.substring(dot)
                generateSequence(1) { it + 1 }
                    .map { "$stem ($it)$extension" }
                    .first { reservedNames.add(it.lowercase()) }
            }
            transfers.enqueueUpload(
                batch = batch,
                folderId = pending.folderId,
                folderName = pending.folderName,
                source = source,
                name = name,
                replace = conflict,
                total = pending.totals.getOrNull(index),
                sourcePersisted = pending.persisted.getOrNull(index) == true,
            )
        }
        mutable.update { it.copy(notice = plural(R.plurals.plural_uploads_queued, indexes.size, indexes.size)) }
    }

    private fun displayName(uri: Uri): String {
        val raw = runCatching {
            strings.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()
        return sanitizedUploadName(raw, text(R.string.upload_unnamed))
    }

    private fun sizeOf(uri: Uri): Long? = runCatching {
        strings.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
        }
    }.getOrNull()

    private fun persistRead(uri: Uri): Boolean = runCatching {
        strings.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        true
    }.getOrDefault(false)

    private fun persistTree(tree: Uri): Boolean = runCatching {
        strings.contentResolver.takePersistableUriPermission(
            tree,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        true
    }.getOrDefault(false)

    private fun documentName(tree: Uri): String? = runCatching {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        strings.contentResolver.query(doc, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()

    private fun currentFolderId(): String = mutable.value.path.lastOrNull()?.id ?: ICloudClient.ROOT

    private fun folderLabel(path: List<FolderLocation> = mutable.value.path): String = path.joinToString(" / ") { it.name }

    fun cancelTransfer(id: Long) {
        mutable.update { if (it.pendingPreview?.id == id) it.copy(pendingPreview = null) else it }
        transfers.cancel(id)
    }

    fun retryTransfer(id: Long) {
        mutable.value.transfers.firstOrNull { it.id == id }?.let { announcedBatches.remove(it.batch) }
        transfers.retry(id)
    }

    fun retryTransferBatch(batch: Long) {
        announcedBatches.remove(batch)
        transfers.retryBatch(batch)
    }

    fun cancelAllTransfers() {
        mutable.update { it.copy(pendingPreview = null) }
        transfers.cancelAll()
    }

    fun clearTransferHistory() = transfers.clearFinished()

    fun preview(item: DriveItem) {
        val mime = item.previewMime() ?: return
        // Images open in a gallery over the rest of the folder; audio keeps the single-file flow.
        if (mime.startsWith("image/")) {
            val siblings = (mutable.value.library?.items ?: mutable.value.items)
                .filter { it.previewMime()?.startsWith("image/") == true }
            val images = (siblings.ifEmpty { listOf(item) } + item).distinctBy { it.id }
            val job = transfers.enqueuePreview(item, mime)
            val cached = if (job.status == TransferStatus.DONE) job.destination else null
            val slots = images.map {
                if (it.id == item.id) PreviewImage(it, cached, loading = cached == null) else PreviewImage(it)
            }
            mutable.update {
                it.copy(
                    preview = null,
                    pendingPreview = null,
                    previewImages = slots,
                    previewStart = slots.indexOfFirst { slot -> slot.item.id == item.id }.coerceAtLeast(0),
                )
            }
            return
        }
        val job = transfers.enqueuePreview(item, mime)
        if (job.status == TransferStatus.DONE) {
            val path = job.destination ?: return
            mutable.update { it.copy(pendingPreview = null, preview = PreviewFile(path, mime, item.name)) }
        } else {
            mutable.update { it.copy(pendingPreview = job, preview = null) }
        }
    }

    /** Starts caching the gallery image the pager just landed on. */
    fun ensurePreviewImage(id: String) {
        val slot = mutable.value.previewImages.firstOrNull { it.item.id == id } ?: return
        if (slot.path != null || slot.loading) return
        val mime = slot.item.previewMime() ?: return
        mutable.update {
            it.copy(previewImages = it.previewImages.map { image ->
                if (image.item.id == id) image.copy(loading = true) else image
            })
        }
        val job = transfers.enqueuePreview(slot.item, mime)
        val path = if (job.status == TransferStatus.DONE) job.destination else null
        if (path != null) {
            mutable.update {
                it.copy(previewImages = it.previewImages.map { image ->
                    if (image.item.id == id) image.copy(path = path, loading = false) else image
                })
            }
        }
    }

    fun consumePreview() {
        mutable.update { it.copy(preview = null, previewImages = emptyList(), previewStart = 0) }
    }

    fun consumeNotice() { mutable.update { it.copy(notice = null) } }

    fun dismissUpdate() { mutable.update { it.copy(update = null) } }

    fun dismissError() { mutable.update { it.copy(error = null, sessionExpired = false) } }

    fun dismissLibraryError() { mutable.update { it.copy(library = it.library?.copy(error = null)) } }

    fun signOut() = action(text(R.string.status_sign_out)) {
        transfers.cancelAll()
        transfers.clearFinished()
        transfers.releaseAllGrants()
        purgeTransientFiles(includeStaging = true)
        client.signOut()
        container.sessionClosed()
        storageFetchedAt = 0
        avatarFetchedAt = 0
        familyFetchedAt = 0
        planFetchedAt = 0
        pendingShare.clear()
        mutable.value = CirrusState(busy = true, restoring = false, path = rootPath)
    }

    fun refreshStorage(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (storageLoading || (!force && now - storageFetchedAt < 5 * 60_000L)) return
        storageLoading = true
        mutable.update { it.copy(storageLoading = true) }
        viewModelScope.launch {
            var succeeded = false
            try {
                client.storageUsage()?.let { usage ->
                    if (mutable.value.screen == Screen.FILES) {
                        succeeded = true
                        val at = System.currentTimeMillis()
                        storageFetchedAt = at
                        mutable.update { it.copy(storage = usage, storageAt = at) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            } finally {
                storageLoading = false
                mutable.update { it.copy(storageLoading = false) }
                if (!succeeded) storageFetchedAt = System.currentTimeMillis() - 4 * 60_000L
            }
        }
    }

    /** Best effort: the account photo only decorates the account card, so failures stay silent. */
    fun refreshAvatar(force: Boolean = false) {
        if (avatarLoading || (!force && System.currentTimeMillis() - avatarFetchedAt < 10 * 60_000L)) return
        avatarLoading = true
        viewModelScope.launch {
            try {
                val bytes = client.accountPhoto()
                if (bytes != null) {
                    avatarFetchedAt = System.currentTimeMillis()
                    mutable.update { it.copy(avatar = bytes) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            } finally {
                avatarLoading = false
            }
        }
    }

    fun refreshFamily(force: Boolean = false) {
        if (familyLoading || (!force && System.currentTimeMillis() - familyFetchedAt < 10 * 60_000L)) return
        familyLoading = true
        mutable.update { it.copy(familyLoading = true) }
        viewModelScope.launch {
            try {
                client.familyInfo()?.let { info ->
                    if (mutable.value.screen == Screen.FILES) {
                        familyFetchedAt = System.currentTimeMillis()
                        mutable.update { it.copy(family = info) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            } finally {
                familyLoading = false
                mutable.update { it.copy(familyLoading = false) }
            }
        }
    }

    fun refreshIcloudPlan(force: Boolean = false) {
        if (planLoading || (!force && System.currentTimeMillis() - planFetchedAt < 10 * 60_000L)) return
        planLoading = true
        mutable.update { it.copy(planLoading = true) }
        viewModelScope.launch {
            try {
                client.icloudPlan()?.let { plan ->
                    if (mutable.value.screen == Screen.FILES) {
                        planFetchedAt = System.currentTimeMillis()
                        mutable.update { it.copy(icloudPlan = plan) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            } finally {
                planLoading = false
                mutable.update { it.copy(planLoading = false) }
            }
        }
    }

    fun refreshCacheSize() {
        if (mutable.value.cacheBusy) return
        mutable.update { it.copy(cacheBusy = true) }
        viewModelScope.launch {
            var bytes = 0L
            try {
                bytes = withContext(Dispatchers.IO) { localCaches().sumOf { it.recursiveBytes() } }
            } finally {
                mutable.update { it.copy(cacheBusy = false, cacheBytes = bytes) }
            }
        }
    }

    fun clearCache() {
        if (mutable.value.cacheBusy || mutable.value.transfers.any { it.active }) return
        mutable.update { it.copy(cacheBusy = true) }
        viewModelScope.launch {
            try {
                purgeTransientFiles(includeStaging = false)
                transfers.pruneStaging()
                transfers.releaseUnusedGrants()
                mutable.update { it.copy(cacheBusy = false, cacheBytes = 0L) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutable.update { it.copy(cacheBusy = false) }
            }
        }
    }

    /** Folder snapshots, previews, download scratch files and upload temp copies. */
    private suspend fun purgeTransientFiles(includeStaging: Boolean) = withContext(Dispatchers.IO) {
        folders.clear()
        File(strings.cacheDir, "preview").listFiles()?.forEach { it.deleteRecursively() }
        File(strings.cacheDir, "downloads").listFiles()?.forEach { it.deleteRecursively() }
        strings.cacheDir.listFiles()
            ?.filter { it.name.startsWith("cirrus-upload-") && it.name.endsWith(".tmp") }
            ?.forEach { it.delete() }
        if (includeStaging) File(strings.filesDir, "staging").listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun localCaches(): List<File> = listOf(
        File(strings.filesDir, "cache"),
        File(strings.cacheDir, "preview"),
        File(strings.cacheDir, "downloads"),
    )

    private fun File.recursiveBytes(): Long =
        if (!exists()) 0L else if (isFile) length() else listFiles()?.sumOf { it.recursiveBytes() } ?: 0L

    private fun onTransferEvent(event: TransferEvent) {
        when (event) {
            is TransferEvent.Completed -> {
                val job = event.job
                if (job.kind == TransferKind.PREVIEW) {
                    val path = job.destination ?: return
                    val previewId = job.item?.id
                    mutable.update { current ->
                        val images = if (previewId == null) {
                            current.previewImages
                        } else {
                            current.previewImages.map { image ->
                                if (image.item.id == previewId) image.copy(path = path, loading = false) else image
                            }
                        }
                        when {
                            current.pendingPreview?.id == job.id -> current.copy(
                                pendingPreview = null,
                                preview = PreviewFile(path, job.previewMime.orEmpty(), job.name),
                                previewImages = images,
                            )
                            previewId != null && current.previewImages.any { it.item.id == previewId } ->
                                current.copy(previewImages = images)
                            else -> current
                        }
                    }
                    transfers.forget(job.id)
                    return
                }
                storageFetchedAt = 0L
                if (job.kind == TransferKind.UPLOAD || job.kind == TransferKind.FOLDER_UPLOAD) {
                    scheduleFolderRefresh(job.folderId)
                }
                announceBatch(job.batch)
            }
            is TransferEvent.Failed -> {
                val job = event.job
                if (job.kind == TransferKind.PREVIEW) {
                    val previewId = job.item?.id
                    mutable.update { current ->
                        val images = if (previewId == null) {
                            current.previewImages
                        } else {
                            current.previewImages.map { image ->
                                if (image.item.id == previewId) image.copy(loading = false) else image
                            }
                        }
                        if (current.pendingPreview?.id == job.id) {
                            current.copy(
                                pendingPreview = null,
                                notice = text(R.string.preview_failed, job.name, transferFailureText(job.failure, strings)),
                                previewImages = images,
                            )
                        } else {
                            current.copy(previewImages = images)
                        }
                    }
                    transfers.forget(job.id)
                    return
                }
                if (job.failure?.kind == FailureKind.SESSION) {
                    mutable.update {
                        it.copy(sessionExpired = true, error = text(R.string.error_session_expired), canRetry = false)
                    }
                }
                announceBatch(job.batch)
            }
            is TransferEvent.FolderChanged -> scheduleFolderRefresh(event.folderId)
        }
    }

    private fun scheduleFolderRefresh(folderId: String) {
        if (folderId.isBlank() || mutable.value.path.lastOrNull()?.id != folderId) return
        refreshDebounce?.cancel()
        refreshDebounce = viewModelScope.launch {
            delay(700L)
            if (mutable.value.busy) return@launch
            clientMutex.withLock {
                folderLoads.cancel(folderId).joinAll()
                val folder = runCatching { fetchFolder(folderId) }.onFailure { if (it is CancellationException) throw it }.getOrNull() ?: return@withLock
                if (mutable.value.path.lastOrNull()?.id == folderId) {
                    showFolder(mutable.value.path, folder, System.currentTimeMillis(), stale = false)
                }
            }
        }
    }

    private fun announceBatch(batch: Long) {
        if (batch <= 0L || !announcedBatches.add(batch)) return
        val snapshot = transfers.state.value
        val jobs = snapshot.jobs.filter { it.batch == batch && it.kind != TransferKind.PREVIEW }
        if (jobs.isEmpty() || jobs.any { it.active }) {
            announcedBatches.remove(batch)
            return
        }
        val done = jobs.count {
            it.status == TransferStatus.DONE && it.kind != TransferKind.FOLDER_UPLOAD && it.kind != TransferKind.FOLDER_DOWNLOAD
        }
        val failed = jobs.count { it.status == TransferStatus.FAILED }
        if (done == 0 && failed == 0) return
        val notice = if (failed > 0) text(R.string.notice_transfer_finished_partial, done, failed)
        else plural(R.plurals.plural_transfers_finished, done, done)
        mutable.update { it.copy(notice = notice) }
    }

    fun diagnostics() = client.diagnostics()

    private companion object {
        const val CACHE_FRESH_MS = 15_000L
    }
}
