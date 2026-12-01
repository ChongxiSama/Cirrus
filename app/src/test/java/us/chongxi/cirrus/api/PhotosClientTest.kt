package us.chongxi.cirrus.api

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PhotosClientTest {
    private fun row(type: String, id: String, vararg values: Pair<String, Any>): JSONObject {
        val fields = JSONObject()
        values.forEach { (key, value) -> fields.put(key, JSONObject().put("value", value)) }
        return JSONObject().put("recordType", type).put("recordName", id).put("fields", fields)
    }
    private fun response(vararg rows: JSONObject) = JSONObject().put("records", JSONArray(rows.toList()))
    private fun count(n: Int) = response(row("IndexCountResult", "index", "itemCount" to n))
    private fun JSONObject.filters(): Map<String, Any> {
        val filters = getJSONObject("query").getJSONArray("filterBy")
        return (0 until filters.length()).map { filters.getJSONObject(it) }
            .associate { it.getString("fieldName") to it.getJSONObject("fieldValue").get("value") }
    }

    @Test fun libraryAdvancesByAssetsNotMasterRecords() = runBlocking {
        val calls = mutableListOf<JSONObject>()
        val client = PhotosClient { query ->
            calls += query
            when (calls.size) {
                1 -> count(25)
                2 -> response(*(0 until 24).flatMap { i ->
                    listOf(row("CPLMaster", "m$i", "resJPEGThumbRes" to JSONObject().put("downloadURL", "https://x.icloud-content.com/$i")),
                        row("CPLAsset", "a$i", "masterRef" to JSONObject().put("recordName", "m$i")))
                }.toTypedArray())
                else -> response(row("CPLAsset", "last"))
            }
        }
        val first = client.page(false, null, null)
        assertEquals(24, first.items.size)
        assertEquals("https://x.icloud-content.com/0", first.items.first().thumbnail)
        assertEquals(0, calls[1].filters()["startRank"])
        assertEquals(48, calls[1].getInt("resultsLimit"))
        assertNull(client.page(false, null, first.next).next)
        assertEquals(24, calls[2].filters()["startRank"])
        assertEquals(2, calls[2].getInt("resultsLimit"))
    }

    @Test fun albumUsesMembershipOrderAndParentFilter() = runBlocking {
        val client = PhotosClient { query ->
            assertEquals("CPLContainerRelationLiveByPosition", query.getJSONObject("query").getString("recordType"))
            assertEquals("ASCENDING", query.filters()["direction"])
            assertEquals("parent", query.filters()["parentId"])
            assertEquals(6, query.getInt("resultsLimit"))
            response(row("CPLAsset", "a"), row("CPLAsset", "b"),
                row("CPLContainerRelation", "r1", "itemId" to "b"), row("CPLContainerRelation", "r2", "itemId" to "a"))
        }
        assertEquals(listOf("b","a"), client.page(false, PhotoAlbum("parent","Test",true), PhotoCursor(0,2)).items.map { it.id })
    }

    @Test fun favoritesUsesSmartAlbumAndStopsAtEnd() = runBlocking {
        val client = PhotosClient { query ->
            if (query.getJSONObject("query").getString("recordType") == "HyperionIndexCountLookup") {
                assertEquals("CPLAssetInSmartAlbumByAssetDate:Favorite", (query.filters()["indexCountID"] as JSONArray).getString(0))
                count(1)
            } else {
                assertEquals("FAVORITE", query.filters()["smartAlbum"])
                assertEquals("CPLAssetAndMasterInSmartAlbumByAssetDate", query.getJSONObject("query").getString("recordType"))
                response(row("CPLAsset","only"))
            }
        }
        assertNull(client.page(true,null,null).next)
    }

    @Test fun readsAlbumContinuationAndDecodesTitles() = runBlocking {
        var calls = 0
        val client = PhotosClient { request ->
            if (++calls == 1) response(row("CPLAlbum","a","albumNameEnc" to "VGVzdA=="),
                row("CPLAlbum","folder","albumType" to 3)).put("continuationMarker","more")
            else {
                assertEquals("more",request.getString("continuationMarker"))
                response(row("CPLAlbum","b","albumNameEnc" to "Qg=="))
            }
        }
        assertEquals(listOf("Test","B"), client.albums().map { it.name })
    }

    @Test(expected = AppleApiException::class) fun failedRecordsAreNotAnEmptyAlbum() = runBlocking {
        PhotosClient { response(JSONObject().put("serverErrorCode","ACCESS_DENIED")) }.albums()
        Unit
    }
}
