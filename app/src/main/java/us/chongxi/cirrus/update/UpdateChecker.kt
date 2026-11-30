package us.chongxi.cirrus.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

internal data class UpdateInfo(
    val version: String,
    val url: String,
)

internal class UpdateChecker(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build(),
) {
    suspend fun check(currentVersion: String): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(LATEST_URL)
                .header("User-Agent", "Cirrus/$currentVersion")
                .build()
            client.newCall(request).execute().use { response ->
                if (response.code !in 300..399) return@use null
                val location = response.header("Location") ?: return@use null
                parseLatestLocation(location, currentVersion)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val LATEST_URL = "https://github.com/ChongxiSama/Cirrus/releases/latest"
    }
}

private const val TAG_PREFIX = "https://github.com/ChongxiSama/Cirrus/releases/tag/"

internal fun parseLatestLocation(location: String, currentVersion: String): UpdateInfo? {
    val current = parseVersion(currentVersion) ?: return null
    val resolved = runCatching {
        URI("https://github.com/ChongxiSama/Cirrus/releases/latest").resolve(location).toString()
    }.getOrNull() ?: return null
    if (!resolved.startsWith(TAG_PREFIX)) return null
    val tag = resolved.removePrefix(TAG_PREFIX)
        .substringBefore('?')
        .substringBefore('#')
        .trimEnd('/')
    val latest = parseVersion(tag) ?: return null
    if (compareVersions(latest, current) <= 0) return null
    return UpdateInfo(tag.removePrefix("v").removePrefix("V"), resolved)
}

internal fun parseVersion(raw: String): List<Int>? {
    val clean = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')
    if (clean.isEmpty()) return null
    val parts = clean.split('.')
    if (parts.size > 4) return null
    val values = parts.map { part -> part.toIntOrNull() ?: return null }
    return values.takeIf { values.all { it >= 0 } }
}

internal fun compareVersions(left: List<Int>, right: List<Int>): Int {
    val count = maxOf(left.size, right.size)
    for (index in 0 until count) {
        val a = left.getOrElse(index) { 0 }
        val b = right.getOrElse(index) { 0 }
        if (a != b) return a.compareTo(b)
    }
    return 0
}
