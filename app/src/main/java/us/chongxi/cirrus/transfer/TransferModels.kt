package us.chongxi.cirrus.transfer

import us.chongxi.cirrus.api.DriveItem

internal enum class TransferKind { UPLOAD, DOWNLOAD, PREVIEW, FOLDER_UPLOAD, FOLDER_DOWNLOAD }

internal enum class TransferStatus { QUEUED, RUNNING, FAILED, DONE }

internal enum class FailureKind {
    SESSION, PERMISSION, DNS, NETWORK, TIMEOUT, TLS, IO, STORAGE, SERVICE,
    APPLE, DATA, INVALID, REPLACE_TRASH, REPLACE_RENAME, TOO_DEEP, NAME_CONFLICT, INCOMPLETE_LIST,
    PARTIAL_DESTINATION, UNKNOWN,
}

internal data class TransferFailure(
    val kind: FailureKind,
    val status: Int = 0,
    val detail: String? = null,
)

internal data class TransferJob(
    val id: Long,
    val batch: Long,
    val kind: TransferKind,
    val name: String,
    val folderId: String,
    val folderName: String,
    val source: String? = null,
    val destination: String? = null,
    val tree: String? = null,
    val parent: String? = null,
    val rootId: Long? = null,
    val relative: String? = null,
    val cloudName: String? = null,
    val item: DriveItem? = null,
    val replace: DriveItem? = null,
    val previewMime: String? = null,
    val total: Long? = null,
    val done: Long = 0L,
    val bytesPerSecond: Long = 0L,
    val etaMillis: Long? = null,
    val status: TransferStatus = TransferStatus.QUEUED,
    val failure: TransferFailure? = null,
    val createdAt: Long = 0L,
    val finishedAt: Long? = null,
    val ephemeral: Boolean = false,
    val staged: String? = null,
    val sourcePersisted: Boolean = false,
    val replaceExisting: Boolean = false,
) {
    val active: Boolean get() = status == TransferStatus.QUEUED || status == TransferStatus.RUNNING
}

internal data class TransferSnapshot(
    val jobs: List<TransferJob> = emptyList(),
    val active: Int = 0,
    val uploading: Int = 0,
    val downloading: Int = 0,
    val knownDone: Long = 0L,
    val knownTotal: Long = 0L,
    val unknownTotal: Boolean = false,
)

internal sealed interface TransferEvent {
    data class Completed(val job: TransferJob) : TransferEvent
    data class Failed(val job: TransferJob) : TransferEvent
    data class FolderChanged(val folderId: String) : TransferEvent
}
