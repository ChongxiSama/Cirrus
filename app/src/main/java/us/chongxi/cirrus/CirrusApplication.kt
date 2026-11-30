package us.chongxi.cirrus

import android.app.Application
import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import us.chongxi.cirrus.api.AppleDnsException
import us.chongxi.cirrus.api.ICloudClient
import us.chongxi.cirrus.data.FolderStore
import us.chongxi.cirrus.transfer.TransferManager
import us.chongxi.cirrus.ui.theme.AppSettings
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

internal class CirrusContainer(context: Context) {
    private val appContext = context.applicationContext
    val client = ICloudClient(appContext)
    val folders = FolderStore(File(appContext.filesDir, "cache"))
    val transfers = TransferManager(appContext, client, folders) { restoreSession() }

    private val restoreLock = Mutex()
    @Volatile private var restored = false
    @Volatile var offlineRestore = false
        private set

    suspend fun restoreSession(): Boolean {
        if (restored && client.hasSession) return true
        return restoreLock.withLock {
            if (restored && client.hasSession) return@withLock true
            val ok = try {
                client.restore()
            } catch (e: Exception) {
                // A decoded vault with its cookies loaded is enough to browse saved folders while
                // the network is unreachable; the next refresh validates the session again.
                if (client.hasSession && e.isTransientNetwork()) {
                    restored = true
                    offlineRestore = true
                    return@withLock true
                }
                throw e
            }
            restored = ok
            offlineRestore = false
            ok
        }
    }

    fun networkAvailable() { offlineRestore = false }

    private fun Exception.isTransientNetwork(): Boolean =
        this is AppleDnsException || this is UnknownHostException || this is ConnectException ||
            this is SocketTimeoutException || this is SSLException || this is IOException

    fun sessionOpened() { restored = true; offlineRestore = false }

    fun sessionClosed() { restored = false; offlineRestore = false }
}

class CirrusApplication : Application() {
    internal lateinit var container: CirrusContainer
        private set

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppSettings.localizedContext(base))
    }

    override fun onCreate() {
        super.onCreate()
        container = CirrusContainer(this)
    }

    companion object {
        internal fun container(context: Context): CirrusContainer =
            (context.applicationContext as CirrusApplication).container
    }
}
