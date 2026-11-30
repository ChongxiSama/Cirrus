package us.chongxi.cirrus.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import us.chongxi.cirrus.api.DriveItem

class BrowserOrderTest {
    private val folder = item("Zeta", folder = true, size = null, date = null)
    private val alpha = item("alpha", size = 10L, date = 100L)
    private val beta = item("beta", size = null, date = null)

    @Test
    fun foldersStayFirstWithNameDescending() {
        val sorted = sortItems(listOf(beta, alpha, folder), "", SortField.NAME, descending = true, foldersFirst = true)
        assertEquals(listOf("Zeta", "beta", "alpha"), sorted.map { it.name })
    }

    @Test
    fun missingSizesSortLastInBothDirections() {
        val ascending = sortItems(listOf(beta, alpha), "", SortField.SIZE, descending = false, foldersFirst = false)
        assertEquals(listOf("alpha", "beta"), ascending.map { it.name })
        val descending = sortItems(listOf(beta, alpha), "", SortField.SIZE, descending = true, foldersFirst = false)
        assertEquals(listOf("alpha", "beta"), descending.map { it.name })
    }

    @Test
    fun missingDatesSortLastEvenWhenDescending() {
        val sorted = sortItems(listOf(beta, alpha), "", SortField.DATE, descending = true, foldersFirst = false)
        assertEquals(listOf("alpha", "beta"), sorted.map { it.name })
    }

    @Test
    fun searchIsCaseInsensitiveAndTrims() {
        val sorted = sortItems(listOf(alpha, beta, folder), "  B ", SortField.NAME, false, false)
        assertEquals(listOf("beta"), sorted.map { it.name })
    }

    @Test
    fun missingDatesOnFoldersDoNotBreakFolderOrder() {
        val datedFolder = item("Archive", folder = true, size = null, date = 500L)
        val sorted = sortItems(listOf(alpha, datedFolder, folder), "", SortField.DATE, true, true)
        assertEquals(listOf("Archive", "Zeta", "alpha"), sorted.map { it.name })
    }

    private fun item(name: String, folder: Boolean = false, size: Long?, date: Long?): DriveItem =
        DriveItem(
            id = "FOLDER::z::$name",
            name = name,
            folder = folder,
            size = size,
            documentId = "doc-$name",
            zone = "z",
            etag = null,
            modifiedAt = date,
            extension = null,
        )
}
