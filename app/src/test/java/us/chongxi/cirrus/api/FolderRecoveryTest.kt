package us.chongxi.cirrus.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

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
}
