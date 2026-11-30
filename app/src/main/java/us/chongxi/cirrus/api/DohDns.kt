package us.chongxi.cirrus.api

import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.Proxy
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** Resolves Apple host names even when the device resolver is dead: system first, then DNS-over-HTTPS
 *  endpoints addressed by IP literal (so they need no DNS themselves). Results are cached briefly and
 *  failures for a few seconds, which keeps the request retry loop cheap. */
internal object DohDns : Dns {
    private data class Entry(val addresses: List<InetAddress>, val expires: Long)
    private val cache = ConcurrentHashMap<String, Entry>()
    private val failures = ConcurrentHashMap<String, Long>()

    /** Invoked when a fallback answered (or all failed), for diagnostics. */
    @Volatile var onRoute: ((String) -> Unit)? = null

    private val client = OkHttpClient.Builder()
        .proxy(Proxy.NO_PROXY)
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .build()

    /** Domestic resolver first: it stays reachable on networks where foreign DoH is blocked. */
    private val endpoints = listOf(
        "https://223.5.5.5/resolve" to "AliDNS",
        "https://1.1.1.1/dns-query" to "Cloudflare",
        "https://8.8.8.8/resolve" to "Google",
    )

    override fun lookup(hostname: String): List<InetAddress> {
        val now = System.currentTimeMillis()
        cache[hostname]?.takeIf { it.expires > now }?.let { return it.addresses }
        if ((failures[hostname] ?: 0L) > now) throw java.net.UnknownHostException("$hostname (DNS unavailable)")

        HostResolver.resolve(hostname, timeoutMillis = 2_500)?.let { addresses ->
            cache[hostname] = Entry(addresses, now + 60_000)
            return addresses
        }
        for ((endpoint, name) in endpoints) {
            val addresses = query(endpoint, hostname, "A").ifEmpty { query(endpoint, hostname, "AAAA") }
            if (addresses.isNotEmpty()) {
                cache[hostname] = Entry(addresses, now + 300_000)
                onRoute?.invoke("$name:$hostname")
                return addresses
            }
        }
        failures[hostname] = now + 20_000
        onRoute?.invoke("unresolved:$hostname")
        throw java.net.UnknownHostException(hostname)
    }

    private fun query(endpoint: String, hostname: String, type: String): List<InetAddress> {
        val request = Request.Builder()
            .url("$endpoint?name=${URLEncoder.encode(hostname, "UTF-8")}&type=$type")
            .header("Accept", "application/dns-json")
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val answer = JSONObject(response.body?.string().orEmpty()).optJSONArray("Answer") ?: return emptyList()
                (0 until answer.length()).mapNotNull { index ->
                    val record = answer.optJSONObject(index) ?: return@mapNotNull null
                    if (record.optInt("type") !in listOf(1, 28)) return@mapNotNull null
                    record.optString("data").takeIf(String::isNotBlank)
                        ?.let { literal -> runCatching { InetAddress.getByName(literal) }.getOrNull() }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
