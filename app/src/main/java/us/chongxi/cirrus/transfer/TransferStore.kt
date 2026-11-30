package us.chongxi.cirrus.transfer

import org.json.JSONArray
import org.json.JSONObject
import us.chongxi.cirrus.api.DriveItem
import us.chongxi.cirrus.data.optLongOrNull
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal class TransferStore(private val file: File) {
    internal data class Payload(val nextId: Long, val jobs: List<TransferJob>)

    fun load(): Payload {
        if (!file.isFile) return Payload(1L, emptyList())
        return runCatching {
            val json = JSONObject(file.readText())
            val array = json.optJSONArray("jobs") ?: JSONArray()
            val jobs = (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let(::readJob)
            }
            Payload(json.optLong("nextId", 1L), jobs)
        }.getOrElse { Payload(1L, emptyList()) }
    }

    fun save(payload: Payload) {
        val json = JSONObject()
            .put("nextId", payload.nextId)
            .put("jobs", JSONArray().apply { payload.jobs.forEach { put(writeJob(it)) } })
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        try {
            temp.writeText(json.toString())
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }

    private fun writeJob(job: TransferJob) = JSONObject().apply {
        put("id", job.id)
        put("batch", job.batch)
        put("kind", job.kind.name)
        put("name", job.name)
        put("folderId", job.folderId)
        put("folderName", job.folderName)
        job.source?.let { put("source", it) }
        job.destination?.let { put("destination", it) }
        job.tree?.let { put("tree", it) }
        job.parent?.let { put("parent", it) }
        job.rootId?.let { put("rootId", it) }
        job.relative?.let { put("relative", it) }
        job.cloudName?.let { put("cloudName", it) }
        job.item?.let { put("item", writeItem(it)) }
        job.replace?.let { put("replace", writeItem(it)) }
        job.previewMime?.let { put("previewMime", it) }
        job.total?.let { put("total", it) }
        put("done", job.done)
        put("status", if (job.status == TransferStatus.RUNNING) TransferStatus.QUEUED.name else job.status.name)
        job.failure?.let { failure ->
            put("failure", JSONObject().put("kind", failure.kind.name).put("status", failure.status).put("detail", failure.detail ?: ""))
        }
        put("createdAt", job.createdAt)
        job.finishedAt?.let { put("finishedAt", it) }
        put("staged", job.staged ?: "")
        put("sourcePersisted", job.sourcePersisted)
        put("replaceExisting", job.replaceExisting)
    }

    private fun readJob(json: JSONObject): TransferJob? = runCatching {
        TransferJob(
            id = json.getLong("id"),
            batch = json.optLong("batch"),
            kind = TransferKind.valueOf(json.getString("kind")),
            name = json.optString("name"),
            folderId = json.optString("folderId"),
            folderName = json.optString("folderName"),
            source = json.optString("source").takeIf(String::isNotBlank),
            destination = json.optString("destination").takeIf(String::isNotBlank),
            tree = json.optString("tree").takeIf(String::isNotBlank),
            parent = json.optString("parent").takeIf(String::isNotBlank),
            rootId = json.optLongOrNull("rootId"),
            relative = json.optString("relative").takeIf(String::isNotBlank),
            cloudName = json.optString("cloudName").takeIf(String::isNotBlank),
            item = json.optJSONObject("item")?.let(::readItem),
            replace = json.optJSONObject("replace")?.let(::readItem),
            previewMime = json.optString("previewMime").takeIf(String::isNotBlank),
            total = json.optLongOrNull("total"),
            done = json.optLong("done"),
            status = json.optString("status").let { name ->
                runCatching { TransferStatus.valueOf(name) }.getOrDefault(TransferStatus.QUEUED)
            }.let { if (it == TransferStatus.RUNNING) TransferStatus.QUEUED else it },
            failure = json.optJSONObject("failure")?.let { failure ->
                TransferFailure(
                    kind = runCatching { FailureKind.valueOf(failure.optString("kind")) }.getOrDefault(FailureKind.UNKNOWN),
                    status = failure.optInt("status"),
                    detail = failure.optString("detail").takeIf(String::isNotBlank),
                )
            },
            createdAt = json.optLong("createdAt"),
            finishedAt = json.optLongOrNull("finishedAt"),
            staged = json.optString("staged").takeIf(String::isNotBlank),
            sourcePersisted = json.optBoolean("sourcePersisted"),
            replaceExisting = json.optBoolean("replaceExisting"),
        )
    }.getOrNull()

    private fun writeItem(item: DriveItem) = JSONObject().apply {
        put("id", item.id)
        put("name", item.name)
        put("folder", item.folder)
        put("documentId", item.documentId)
        put("zone", item.zone)
        item.size?.let { put("size", it) }
        item.etag?.let { put("etag", it) }
        item.modifiedAt?.let { put("modifiedAt", it) }
        item.extension?.let { put("extension", it) }
        item.shareId?.let { put("shareID", JSONObject(it)) }
    }

    private fun readItem(json: JSONObject) = DriveItem(
        id = json.getString("id"),
        name = json.optString("name"),
        folder = json.optBoolean("folder"),
        size = json.optLongOrNull("size"),
        documentId = json.optString("documentId"),
        zone = json.optString("zone").ifBlank { "com.apple.CloudDocs" },
        etag = json.optString("etag").takeIf(String::isNotBlank),
        modifiedAt = json.optLongOrNull("modifiedAt"),
        extension = json.optString("extension").takeIf(String::isNotBlank),
        shareId = json.optJSONObject("shareID")?.toString(),
    )
}
