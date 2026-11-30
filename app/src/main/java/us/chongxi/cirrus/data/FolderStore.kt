package us.chongxi.cirrus.data

import org.json.JSONArray
import org.json.JSONObject
import us.chongxi.cirrus.api.DriveFolder
import us.chongxi.cirrus.api.DriveItem
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64

internal data class FolderSnapshot(val folder: DriveFolder, val fetchedAt: Long)

internal class FolderStore(root: File) {
    private val directory = File(root, "folders").apply { mkdirs() }
    private val lock = Any()
    private var writes = 0

    fun read(id: String): FolderSnapshot? = synchronized(lock) {
        val file = fileFor(id)
        if (!file.isFile) return null
        runCatching {
            val json = JSONObject(file.readText())
            val items = json.getJSONArray("items")
            FolderSnapshot(
                DriveFolder(
                    id = json.getString("id"),
                    items = (0 until items.length()).map { readItem(items.getJSONObject(it)) },
                    complete = json.optBoolean("complete", true),
                    documentId = json.optString("documentId").takeIf(String::isNotBlank),
                    zone = json.optString("zone").ifBlank { "com.apple.CloudDocs" },
                    expectedCount = json.optLongOrNull("expectedCount"),
                ),
                json.optLong("fetchedAt"),
            )
        }.getOrNull()
    }

    fun write(snapshot: FolderSnapshot): Unit = synchronized(lock) {
        val target = fileFor(snapshot.folder.id)
        val json = JSONObject().apply {
            put("id", snapshot.folder.id)
            put("zone", snapshot.folder.zone)
            put("complete", snapshot.folder.complete)
            put("fetchedAt", snapshot.fetchedAt)
            snapshot.folder.documentId?.let { put("documentId", it) }
            snapshot.folder.expectedCount?.let { put("expectedCount", it) }
            put("items", JSONArray().apply { snapshot.folder.items.forEach { put(writeItem(it)) } })
        }
        val temp = File(directory, "${target.name}.tmp")
        try {
            temp.writeText(json.toString())
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: IOException) {
            // Keep the previous snapshot if the cache cannot be updated.
        } finally {
            temp.delete()
        }
        if (++writes % 24 == 0) prune()
    }

    fun remove(id: String): Unit = synchronized(lock) { fileFor(id).delete() }

    fun clear(): Unit = synchronized(lock) {
        directory.listFiles()?.forEach { it.delete() }
    }

    fun age(id: String): Long? = read(id)?.let { System.currentTimeMillis() - it.fetchedAt }

    private fun fileFor(id: String): File =
        File(directory, Base64.getUrlEncoder().withoutPadding().encodeToString(id.toByteArray(Charsets.UTF_8)) + ".json")

    private fun prune() {
        val files = directory.listFiles { file -> file.isFile && file.name.endsWith(".json") } ?: return
        var total = files.sumOf { it.length() }
        var count = files.size
        files.sortedBy { it.lastModified() }.forEach { file ->
            if (count <= MAX_FILES && total <= MAX_BYTES) return@forEach
            total -= file.length()
            count--
            file.delete()
        }
    }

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

    private companion object {
        const val MAX_FILES = 300
        const val MAX_BYTES = 12L * 1024 * 1024
    }
}

internal fun JSONObject.optLongOrNull(key: String): Long? =
    if (!has(key) || isNull(key)) null else runCatching { getLong(key) }.getOrNull()
