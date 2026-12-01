package us.chongxi.cirrus.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import us.chongxi.cirrus.api.DriveFolder

internal data class FolderLoad(val first: Deferred<DriveFolder>, val final: Deferred<DriveFolder>)

internal class FolderLoads(
    private val scope: CoroutineScope,
    private val fetch: suspend (FolderLocation, suspend (DriveFolder) -> Unit) -> DriveFolder,
) {
    private val loads = mutableMapOf<Pair<String, String?>, FolderLoad>()

    fun pending(location: FolderLocation) = loads[location.id to location.shareId]

    fun start(location: FolderLocation): FolderLoad {
        pending(location)?.let { return it }
        val key = location.id to location.shareId
        val first = CompletableDeferred<DriveFolder>()
        lateinit var load: FolderLoad
        val final = scope.async(start = CoroutineStart.LAZY) {
            try {
                fetch(location) { first.complete(it) }.also { first.complete(it) }
            } finally {
                loads.remove(key, load)
            }
        }
        final.invokeOnCompletion { error -> if (error != null) first.completeExceptionally(error) }
        load = FolderLoad(first, final)
        loads[key] = load
        final.start()
        return load
    }

    fun cancel(folderId: String? = null): List<Deferred<DriveFolder>> {
        val keys = loads.keys.filter { folderId == null || it.first == folderId }
        return keys.map { loads.remove(it)!!.final.also { job -> job.cancel() } }
    }
}
