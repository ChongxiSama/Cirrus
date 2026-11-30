package us.chongxi.cirrus.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Recently Deleted reads like a folder at TRASH_ROOT, but builds differ on the wrapper key. */
class TrashParserTest {
    @Test fun readsTheFolderShapeUsedByTheReferenceNavigator() {
        val folder = DriveParser.trash("""[{
            "drivewsid":"TRASH_ROOT","status":"OK",
            "items":[
              {"drivewsid":"FILE::com.apple.CloudDocs::old","docwsid":"doc-old","name":"old","extension":"txt","type":"FILE","size":12,"etag":"etag-old","dateModified":"2026-11-01T00:00:00Z"},
              {"drivewsid":"FOLDER::com.apple.CloudDocs::gone","docwsid":"doc-gone","name":"gone","type":"FOLDER","etag":"etag-gone","dateModified":"2026-11-02T00:00:00Z"}
            ]}]""")
        assertEquals(ICloudClient.TRASH_ROOT, folder.id)
        assertTrue(folder.complete)
        assertEquals(listOf("gone", "old.txt"), folder.items.map { it.name })
        assertTrue(folder.items.first().folder)
        assertEquals("etag-gone", folder.items.first().etag)
        assertEquals("etag-old", folder.items.last().etag)
        assertFalse(folder.items.last().folder)
    }

    @Test fun readsTheChangedItemsShape() {
        val folder = DriveParser.trash("""{"items":[
            {"drivewsid":"FILE::com.apple.CloudDocs::a","docwsid":"doc-a","name":"a","extension":"pdf","type":"FILE","etag":"e1"}
        ]}""")
        assertEquals(listOf("a.pdf"), folder.items.map { it.name })
        assertEquals("e1", folder.items.single().etag)
    }

    @Test fun readsTheUnifiedDriveItemShape() {
        val folder = DriveParser.trash("""{"drive_item":[
            {"drivewsid":"FILE::com.apple.CloudDocs::b","docwsid":"doc-b","name":"b","type":"FILE","etag":"e2","dateChanged":1730000000000}
        ]}""")
        assertEquals("b", folder.items.single().name)
        assertEquals(1730000000000L, folder.items.single().modifiedAt)
    }

    @Test fun keepsTheMostRecentlyDeletedFirst() {
        val folder = DriveParser.trash("""[{"drivewsid":"TRASH_ROOT","status":"OK","items":[
            {"drivewsid":"FILE::com.apple.CloudDocs::a","name":"a","type":"FILE","etag":"a","dateModified":"2026-11-01T00:00:00Z"},
            {"drivewsid":"FILE::com.apple.CloudDocs::b","name":"b","type":"FILE","etag":"b","dateModified":"2026-11-20T00:00:00Z"}
        ]}]""")
        assertEquals(listOf("b", "a"), folder.items.map { it.name })
    }

    @Test fun anEmptyTrashHasNoItemsKey() {
        val folder = DriveParser.trash("""[{"drivewsid":"TRASH_ROOT","status":"OK"}]""")
        assertEquals(ICloudClient.TRASH_ROOT, folder.id)
        assertTrue(folder.items.isEmpty())
    }

    @Test fun reportsAnUnreadableTrashStatus() {
        try {
            DriveParser.trash("""[{"drivewsid":"TRASH_ROOT","status":"ID_INVALID","items":[]}]""")
            fail("Expected an error")
        } catch (e: AppleApiException) {
            assertEquals(ApiFailure.FOLDER_STATUS, e.failure)
        }
    }

    @Test fun readsThePaginatedDocumentsShapeUsedByTheLists() {
        val page = DriveParser.documents("""{
            "continuationMarker":"next-token",
            "status":"CONSISTENT",
            "documents":[
              {"type":"FILE","name":"a","extension":"pdf","etag":"e1","docwsid":"doc-a","zone":"com.apple.CloudDocs","size":42,
               "dateModified":"2026-11-30T00:00:00Z"},
              {"type":"FOLDER","name":"shared","etag":"e2","docwsid":"doc-f","shareID":{"zoneID":{"zoneName":"com.apple.CloudDocs"}}},
              {"type":"FILE","name":"b","etag":"e3","docwsid":"doc-b"}
            ]}""")
        assertEquals("next-token", page.nextPage)
        assertEquals(listOf("a.pdf", "shared", "b"), page.items.map { it.name })
        assertTrue(page.items[1].folder)
        assertEquals("FILE::com.apple.CloudDocs::doc-b", page.items[2].id)
        assertEquals(42L, page.items.first().size)
        assertEquals("e1", page.items.first().etag)
    }

    @Test fun listErrorsAndMissingDocumentsReadAsEmpty() {
        val page = DriveParser.documents("""{"serverErrorCode":"THROTTLED"}""")
        assertTrue(page.items.isEmpty())
        assertEquals(null, page.nextPage)
    }

    @Test fun sharedFoldersAreNavigable() {
        val items = DriveParser.unifiedItems(
            """{"drive_item":[
                {"drivewsid":"FOLDER::com.apple.CloudDocs::shared","docwsid":"doc-s","name":"shared","type":"SHARED_FOLDER"},
                {"drivewsid":"FILE::com.apple.CloudDocs::inner","docwsid":"doc-i","name":"inner","type":"FILE_IN_SHARED_FOLDER"}
            ]}""",
            foldersEndpoint = false,
        )
        assertTrue(items.first { it.name == "shared" }.folder)
        assertFalse(items.first { it.name == "inner" }.folder)
    }

    @Test fun listKindsMatchTheWebPaths() {
        assertEquals("favorites", DriveListKind.FAVORITES.path)
        assertEquals("recentDocs", DriveListKind.RECENT.path)
    }
}
