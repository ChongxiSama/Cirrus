package us.chongxi.cirrus.transfer

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import us.chongxi.cirrus.api.DriveItem
import java.io.File
import java.nio.file.Files

class TransferStoreTest {
    private lateinit var root: File
    private lateinit var file: File

    @Before
    fun setUp() {
        root = Files.createTempDirectory("cirrus-transfer-store").toFile()
        file = File(root, "transfers.json")
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun roundTripsAQueuedUpload() {
        val target = DriveItem("FOLDER::z::old", "report.pdf", false, 100L, "doc-old", "z", "etag-old", 5L, "pdf")
        val job = TransferJob(
            id = 7,
            batch = 3,
            kind = TransferKind.UPLOAD,
            name = "report.pdf",
            folderId = "FOLDER::z::root",
            folderName = "iCloud Drive / Docs",
            source = "content://media/1",
            cloudName = "report.pdf",
            replace = target,
            total = 100L,
            done = 40L,
            createdAt = 1_000L,
            sourcePersisted = true,
            replaceExisting = true,
        )
        TransferStore(file).save(TransferStore.Payload(9L, listOf(job)))
        val loaded = TransferStore(file).load()
        assertEquals(9L, loaded.nextId)
        assertEquals(1, loaded.jobs.size)
        val read = loaded.jobs.first()
        assertEquals(job.id, read.id)
        assertEquals(job.batch, read.batch)
        assertEquals(TransferKind.UPLOAD, read.kind)
        assertEquals(job.replace, read.replace)
        assertEquals(100L, read.total ?: -1L)
        assertEquals(40L, read.done)
        assertTrue(read.sourcePersisted)
        assertTrue(read.replaceExisting)
    }

    @Test
    fun runningJobsComeBackQueued() {
        val job = baseJob().copy(status = TransferStatus.RUNNING)
        TransferStore(file).save(TransferStore.Payload(2L, listOf(job)))
        val read = TransferStore(file).load().jobs.first()
        assertEquals(TransferStatus.QUEUED, read.status)
    }

    @Test
    fun roundTripsAFailure() {
        val job = baseJob().copy(
            status = TransferStatus.FAILED,
            failure = TransferFailure(FailureKind.REPLACE_TRASH, 0, "report (cirrus 4).pdf"),
            finishedAt = 50L,
        )
        TransferStore(file).save(TransferStore.Payload(5L, listOf(job)))
        val read = TransferStore(file).load().jobs.first()
        assertEquals(TransferStatus.FAILED, read.status)
        assertEquals(FailureKind.REPLACE_TRASH, read.failure?.kind)
        assertEquals("report (cirrus 4).pdf", read.failure?.detail)
        assertEquals(50L, read.finishedAt ?: -1L)
    }

    @Test
    fun roundTripsAFolderDownload() {
        val folder = DriveItem("FOLDER::z::media", "Media", true, null, "doc-media", "z", null, 1L, null)
        val job = TransferJob(
            id = 2,
            batch = 1,
            kind = TransferKind.FOLDER_DOWNLOAD,
            name = "Media",
            folderId = folder.id,
            folderName = "iCloud Drive",
            tree = "content://tree/root",
            parent = "content://tree/document/root",
            rootId = 2L,
            item = folder,
            createdAt = 10L,
        )
        TransferStore(file).save(TransferStore.Payload(3L, listOf(job)))
        val read = TransferStore(file).load().jobs.first()
        assertEquals(TransferKind.FOLDER_DOWNLOAD, read.kind)
        assertEquals(folder, read.item)
        assertEquals("content://tree/root", read.tree)
        assertEquals("content://tree/document/root", read.parent)
        assertEquals(2L, read.rootId ?: -1L)
    }

    @Test
    fun missingAndBrokenFilesLoadEmpty() {
        assertTrue(TransferStore(file).load().jobs.isEmpty())
        file.writeText("not json")
        assertTrue(TransferStore(file).load().jobs.isEmpty())
    }

    private fun baseJob() = TransferJob(
        id = 4,
        batch = 1,
        kind = TransferKind.UPLOAD,
        name = "report.pdf",
        folderId = "FOLDER::z::root",
        folderName = "iCloud Drive",
        source = "file:///tmp/report.pdf",
        cloudName = "report.pdf",
        total = 10L,
        createdAt = 10L,
        sourcePersisted = true,
    )
}
