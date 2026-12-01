package us.chongxi.cirrus.api

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.io.InputStream
import java.io.OutputStream
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import us.chongxi.cirrus.auth.SessionStore

/** Recovery for partial folder listings: Apple offers no cursor, only a bigger enumerate limit. */
class FolderRecoveryTest {
    private val primary = DriveParser.folder("""[{
        "drivewsid":"FOLDER::com.apple.CloudDocs::root",
        "status":"OK","partialData":true,"numberOfItems":4,
        "items":[
          {"drivewsid":"FILE::com.apple.CloudDocs::a","name":"a","extension":"txt","type":"FILE","size":10,"docwsid":"doc-a"},
          {"drivewsid":"FOLDER::com.apple.CloudDocs::sub","name":"sub","type":"FOLDER","docwsid":"doc-sub"}
        ]}]""")

    private val enumerated = """{"drive_item":[
        {"drivewsid":"FILE::com.apple.CloudDocs::a","docwsid":"doc-a","name":"a","extension":"txt","type":"FILE","size":10,"zone":"com.apple.CloudDocs"},
        {"drivewsid":"FILE::com.apple.CloudDocs::b","docwsid":"doc-b","name":"b","extension":"txt","type":"FILE","size":20,"zone":"com.apple.CloudDocs","dateModified":"2026-11-30T00:00:00Z"},
        {"drivewsid":"FOLDER::com.apple.CloudDocs::sub2","docwsid":"doc-sub2","name":"sub2","type":"FOLDER","zone":"com.apple.CloudDocs","dateChanged":1730000000000}
    ]}"""

    @Test fun partialListingReportsItsExpectedCount() {
        assertFalse(primary.complete)
        assertEquals(4L, primary.expectedCount)
        assertEquals(2, primary.items.size)
    }

    @Test fun unifiedItemsReadTheWebEnumerateShape() {
        val items = DriveParser.unifiedItems(enumerated, foldersEndpoint = false)
        assertEquals(3, items.size)
        assertEquals("a.txt", items.first { it.id.endsWith("::a") }.name)
        assertTrue(items.first { it.id.endsWith("::sub2") }.folder)
        assertEquals(Instant.parse("2026-11-30T00:00:00Z").toEpochMilli(), items.first { it.id.endsWith("::b") }.modifiedAt)
        assertEquals(1730000000000L, items.first { it.id.endsWith("::sub2") }.modifiedAt)
    }

    @Test fun mergeDeduplicatesAndCompletesAtTheExpectedCount() {
        val merged = DriveParser.merge(primary, DriveParser.unifiedItems(enumerated, foldersEndpoint = false))
        assertEquals(4, merged.items.size)
        assertEquals(listOf("sub", "sub2", "a.txt", "b.txt"), merged.items.map { it.name })
        assertTrue(merged.complete)
    }

    @Test fun mergeDropsTheSameDocumentUnderAnotherId() {
        val duplicate = DriveParser.unifiedItems(
            """{"drive_item":[{"drivewsid":"FILE::com.apple.CloudDocs::alias","docwsid":"doc-a","name":"a","type":"FILE"}]}""",
            foldersEndpoint = false,
        )
        val merged = DriveParser.merge(primary, duplicate)
        assertEquals(2, merged.items.size)
        assertFalse(merged.complete)
    }

    @Test fun foldersEndpointForcesFolderKind() {
        val items = DriveParser.unifiedItems(
            """{"drive_item":[{"drivewsid":"FOLDER::com.apple.CloudDocs::x","docwsid":"doc-x","name":"x"}]}""",
            foldersEndpoint = true,
        )
        assertTrue(items.single().folder)
    }

    @Test fun itemsWithoutDrivewsidAreSkipped() {
        val items = DriveParser.unifiedItems(
            """{"drive_item":[{"docwsid":"doc-orphan","name":"orphan"},{"drivewsid":"FILE::z","docwsid":"doc-z","name":"z"}]}""",
            foldersEndpoint = false,
        )
        assertEquals(1, items.size)
        assertEquals("z", items.single().name)
    }

    @Test fun firstBatchArrivesBeforeBothRecoveryRequestsRunInParallel() = runBlocking {
        val published = CountDownLatch(1)
        val bothStarted = CountDownLatch(2)
        val http = object : AppleHttp() {
            override fun request(url: String, method: String, body: String?, headers: Map<String, String>,
                content: Boolean, length: Long?, writeBody: ((OutputStream) -> Unit)?,
                readBody: ((InputStream, Long) -> Unit)?, followRedirects: Boolean, redirects: Int): AppleResponse {
                val path = URL(url).path
                val json = when {
                    path.endsWith("/validate") -> """{"dsInfo":{"dsid":"1"},"webservices":{
                        "drivews":{"url":"https://drivews.icloud.com"},"docws":{"url":"https://docws.icloud.com"}}}"""
                    path.endsWith("/retrieveItemDetailsInFolders") -> """[{"drivewsid":"root","status":"OK",
                        "numberOfItems":2,"items":[{"drivewsid":"a","type":"FILE","name":"a"}]}]"""
                    else -> {
                        assertTrue(path.startsWith("/v1/enumerate/"))
                        assertEquals(0L, published.count)
                        bothStarted.countDown()
                        assertTrue(bothStarted.await(5, TimeUnit.SECONDS))
                        if ("/files/" in path) """{"drive_item":[{"drivewsid":"b","type":"FILE","name":"b"}]}"""
                        else """{"drive_item":[]}"""
                    }
                }
                return AppleResponse(200, json, emptyMap())
            }
        }
        val store = object : SessionStore {
            override fun load(): String? = null
            override fun save(json: String) {}
            override fun clear() {}
        }
        val final = ICloudClient(null, http, store).listFolder("root") { first ->
            assertFalse(first.complete)
            assertEquals(listOf("a"), first.items.map { it.name })
            published.countDown()
        }
        assertTrue(final.complete)
        assertEquals(listOf("a", "b"), final.items.map { it.name })
    }
}
