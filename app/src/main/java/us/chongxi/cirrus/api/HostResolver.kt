package us.chongxi.cirrus.api

import java.net.InetAddress
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** The device's resolver has no timeout of its own. When the configured DNS server is unreachable
 *  (dead VPN, broken private DNS, bad Wi-Fi DNS) every request blocks for the full connect timeout
 *  before failing. Resolve up front with a watchdog so the failure is immediate and clearly attributed. */
internal object HostResolver {
    private val pool = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "cirrus-dns").apply { isDaemon = true }
    }

    fun resolve(host: String, timeoutMillis: Long = 4_000): List<InetAddress>? {
        val task = pool.submit(Callable { InetAddress.getAllByName(host).toList() })
        return try {
            task.get(timeoutMillis, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            task.cancel(true)
            null
        } catch (_: Exception) {
            null
        }
    }
}
