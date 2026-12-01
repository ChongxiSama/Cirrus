package us.chongxi.cirrus.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import us.chongxi.cirrus.api.DriveFolder

class FolderLoadsTest {
    private val location = FolderLocation("a", "Folder A")
    private val partial = DriveFolder("a", emptyList(), false, null, "zone")

    @Test fun reentrySharesBothStagesWhileAnotherFolderCanFinish() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val requests = mutableListOf<String>()
        val loads = FolderLoads(this) { folder, publish ->
            requests += folder.id
            if (folder.id == "a") {
                publish(partial)
                release.await()
            }
            partial.copy(id = folder.id, complete = true)
        }
        val a = loads.start(location)
        assertEquals(partial, a.first.await())
        assertFalse(a.final.isCompleted)
        val b = loads.start(FolderLocation("b", "Folder B"))
        assertEquals("b", b.first.await().id)
        assertSame(a, loads.start(location.copy(name = "Renamed")))
        release.complete(Unit)
        assertTrue(a.final.await().complete)
        assertNull(loads.pending(location))
        assertEquals(listOf("a", "b"), requests)
    }

    @Test fun distinctSharesDoNotReuseResultsAndInvalidationDrainsBoth() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val loads = FolderLoads(this) { _, publish ->
            publish(partial)
            release.await()
            partial
        }
        val a = loads.start(location)
        val b = loads.start(location.copy(shareId = "shared"))
        a.first.await()
        b.first.await()
        assertNotSame(a, b)
        loads.cancel(location.id).joinAll()
        assertTrue(a.final.isCancelled && b.final.isCancelled)
        assertNull(loads.pending(location))
    }
}
