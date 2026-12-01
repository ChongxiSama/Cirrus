package us.chongxi.cirrus.api

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

internal data class PhotoAlbum(val id: String, val name: String, val manual: Boolean)
internal data class PhotoItem(
    val id: String,
    val thumbnail: String?,
    val previewUrl: String? = null,
    val assetDate: Long? = null,
)
internal data class PhotoCursor(val offset: Int, val total: Int)
internal data class PhotoPage(val items: List<PhotoItem>, val next: PhotoCursor?)

internal class PhotosClient(private val query: suspend (JSONObject) -> JSONObject) {
    private fun request(type: String, filters: JSONArray = JSONArray()): JSONObject {
        val clause = JSONObject().put("recordType", type)
        if (filters.length() > 0) clause.put("filterBy", filters)
        return JSONObject().put("query", clause).put("zoneID", JSONObject()
            .put("zoneName", "PrimarySync").put("zoneType", "REGULAR_CUSTOM_ZONE"))
    }

    private fun filter(field: String, type: String, value: Any, comparator: String = "EQUALS") =
        JSONObject().put("fieldName", field).put("comparator", comparator)
            .put("fieldValue", JSONObject().put("type", type).put("value", value))

    private fun records(response: JSONObject): List<JSONObject> {
        val rows = response.getJSONArray("records")
        return List(rows.length()) { rows.getJSONObject(it) }.also { list ->
            if (list.any { it.has("serverErrorCode") }) throw AppleApiException(0, "照片记录读取失败", ApiFailure.DATA)
        }
    }

    suspend fun albums(): List<PhotoAlbum> {
        val body = request("CPLAlbumByPositionLive")
        val result = linkedMapOf<String, PhotoAlbum>()
        val markers = mutableSetOf<String>()
        do {
            val response = query(body)
            for (row in records(response)) {
                if (row.optString("recordType") != "CPLAlbum") continue
                val fields = row.getJSONObject("fields")
                if (fields.number("isDeleted") == 1 || fields.number("albumType") == 3) continue
                val id = row.getString("recordName")
                if (id == "----Root-Folder----") continue
                val encoded = fields.string("albumNameEnc")
                val name = runCatching { String(Base64.getDecoder().decode(encoded), Charsets.UTF_8) }.getOrNull()
                result[id] = PhotoAlbum(id, name.orEmpty(), fields.number("sortType") == 0)
            }
            val marker = response.optString("continuationMarker").takeIf(String::isNotEmpty) ?: break
            check(markers.add(marker)) { "Repeated album continuation marker" }
            body.put("continuationMarker", marker)
        } while (true)
        return result.values.toList()
    }

    suspend fun page(favorites: Boolean, album: PhotoAlbum?, cursor: PhotoCursor?): PhotoPage {
        val type = when {
            album != null -> if (album.manual) "CPLContainerRelationLiveByPosition" else "CPLContainerRelationLiveByAssetDate"
            favorites -> "CPLAssetAndMasterInSmartAlbumByAssetDate"
            else -> "CPLAssetAndMasterByAssetDateWithoutHiddenOrDeleted"
        }
        val total = cursor?.total ?: run {
            val index = when {
                album != null -> "CPLContainerRelationNotDeletedByAssetDate:" + album.id
                favorites -> "CPLAssetInSmartAlbumByAssetDate:Favorite"
                else -> "CPLAssetByAssetDateWithoutHiddenOrDeleted"
            }
            val counts = query(request("HyperionIndexCountLookup", JSONArray().put(
                filter("indexCountID", "STRING_LIST", JSONArray().put(index), "IN"))))
            records(counts).firstOrNull()?.getJSONObject("fields")?.getJSONObject("itemCount")?.getInt("value") ?: 0
        }
        val offset = cursor?.offset ?: 0
        if (offset >= total) return PhotoPage(emptyList(), null)
        val ascending = album?.manual == true
        val filters = JSONArray().put(filter("direction", "STRING", if (ascending) "ASCENDING" else "DESCENDING"))
            .put(filter("startRank", "INT64", offset))
        if (album != null) filters.put(filter("parentId", "STRING", album.id))
        if (favorites) filters.put(filter("smartAlbum", "STRING", "FAVORITE"))
        val limit = minOf(24, total - offset)
        val rows = records(query(request(type, filters).put("resultsLimit", limit * if (album == null) 2 else 3)))
        val masters = rows.filter { it.optString("recordType") == "CPLMaster" }.associateBy { it.getString("recordName") }
        val assets = rows.filter { it.optString("recordType") == "CPLAsset" }.associateBy { it.getString("recordName") }
        val relations = rows.filter { it.optString("recordType") == "CPLContainerRelation" }
        val ids = if (album != null && relations.isNotEmpty()) relations.map { it.getJSONObject("fields").string("itemId") }
            else assets.keys.toList()
        val items = ids.distinct().mapNotNull { id ->
            val fields = assets[id]?.getJSONObject("fields") ?: return@mapNotNull null
            val master = fields.optJSONObject("masterRef")?.optJSONObject("value")?.optString("recordName")
            val masterFields = masters[master]?.optJSONObject("fields")
            val thumb = sequenceOf("resJPEGThumbRes", "resJPEGMedRes").flatMap { key ->
                sequenceOf(fields, masterFields).mapNotNull { it?.optJSONObject(key)?.optJSONObject("value") }
            }.map { it.optString("downloadURL") }.firstOrNull(String::isNotBlank)
            val preview = sequenceOf("resJPEGMedRes", "resJPEGThumbRes").flatMap { key ->
                sequenceOf(fields, masterFields).mapNotNull { it?.optJSONObject(key)?.optJSONObject("value") }
            }.map { it.optString("downloadURL") }.firstOrNull(String::isNotBlank)
            fun cleanUrl(raw: String?) = raw?.replace("\${f}", "public.jpeg")?.replace("\${m}", "")
            val date = fields.optJSONObject("assetDate")?.optLong("value")
                ?: fields.optJSONObject("addedDate")?.optLong("value")
            PhotoItem(id, cleanUrl(thumb), cleanUrl(preview), date)
        }.let { list ->
            if (!ascending && list.any { it.assetDate != null }) {
                list.sortedByDescending { it.assetDate ?: Long.MIN_VALUE }
            } else {
                list
            }
        }
        val nextOffset = offset + ids.size
        return PhotoPage(items, if (ids.isNotEmpty() && nextOffset < total) PhotoCursor(nextOffset, total) else null)
    }

    private fun JSONObject.string(name: String) = optJSONObject(name)?.optString("value").orEmpty()
    private fun JSONObject.number(name: String) = optJSONObject(name)?.optInt("value")
}
