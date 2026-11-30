package us.chongxi.cirrus.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import us.chongxi.cirrus.api.DriveFolder
import us.chongxi.cirrus.api.DriveItem
import java.io.File
import java.nio.file.Files

class FolderStoreTest {
    private lateinit var root: File

    @Before
    fun setUp() {
        root = Files.createTempDirectory("cirrus-folder-store").toFile()
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun roundTripsAFolderSnapshot() {
        val store = FolderStore(root)
        val folder = DriveFolder(
            id = "FOLDER::com.apple.CloudDocs::ROOT",
            items = listOf(item("notes.txt"), item("Photos", folder = true)),
            complete = false,
            documentId = "doc-root",
            zone = "com.apple.CloudDocs",
            expectedCount = 12L,
        )
        store.write(FolderSnapshot(folder, 1234L))
        val read = store.read(folder.id)
        assertNotNull(read)
        val snapshot = requireNotNull(read)
        assertEquals(1234L, snapshot.fetchedAt)
        assertEquals(2, snapshot.folder.items.size)
        assertEquals("notes.txt", snapshot.folder.items[0].name)
        assertEquals("Photos", snapshot.folder.items[1].name)
        assertEquals(true, snapshot.folder.items[1].folder)
        assertEquals(12L, snapshot.folder.expectedCount ?: -1L)
        assertEquals(false, snapshot.folder.complete)
        assertEquals("doc-root", snapshot.folder.documentId)
    }

    @Test
    fun treatsACorruptFileAsMissing() {
        val store = FolderStore(root)
        val folder = DriveFolder("FOLDER::z::1", listOf(item("a.txt")), true, "doc", "z")
        store.write(FolderSnapshot(folder, 10L))
        File(root, "folders").listFiles()!!.filter { it.name.endsWith(".json") }.forEach { it.writeText("{ broken") }
        assertNull(store.read(folder.id))
    }

    @Test
    fun removesAndClearsSnapshots() {
        val store = FolderStore(root)
        store.write(FolderSnapshot(DriveFolder("A", listOf(item("a")), true, "doc-a", "z"), 1L))
        store.write(FolderSnapshot(DriveFolder("B", listOf(item("b")), true, "doc-b", "z"), 2L))
        store.remove("A")
        assertNull(store.read("A"))
        assertNotNull(store.read("B"))
        store.clear()
        assertNull(store.read("B"))
    }

    @Test
    fun reportsAgeOfASnapshot() {
        val store = FolderStore(root)
        val fetchedAt = System.currentTimeMillis() - 5_000L
        store.write(FolderSnapshot(DriveFolder("A", listOf(item("a")), true, "doc-a", "z"), fetchedAt))
        val age = store.age("A")
        assertNotNull(age)
        assertEquals(true, age!! >= 5_000L)
        assertNull(store.age("missing"))
    }

    private fun item(name: String, folder: Boolean = false) = DriveItem(
        id = "FOLDER::z::$name",
        name = name,
        folder = folder,
        size = if (folder) null else 42L,
        documentId = "doc-$name",
        zone = "z",
        etag = "etag-$name",
        modifiedAt = 99L,
        extension = if (folder) null else "txt",
    )
}
