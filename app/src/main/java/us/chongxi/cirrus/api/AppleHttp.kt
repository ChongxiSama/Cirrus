package us.chongxi.cirrus.api

import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpCookie
import java.net.URL
import java.util.concurrent.TimeUnit

internal object AppleHosts {
    fun requireAllowed(url: String, content: Boolean = false): URL {
        val parsed = URL(url)
        val host = parsed.host.lowercase(java.util.Locale.ROOT)
        val domains = if (content) listOf("icloud.com", "icloud-content.com") else listOf("icloud.com", "apple.com")
        if (!(parsed.protocol == "https" && (parsed.port == -1 || parsed.port == 443) && parsed.userInfo == null &&
                domains.any { domain -> host == domain || host.endsWith(".$domain") })) {
            throw AppleApiException(0, "Apple 返回了不支持的服务地址", ApiFailure.DATA)
        }
        return parsed
    }
}

internal class AppleCookies {
    private data class Entry(val cookie: HttpCookie, val hostOnly: Boolean, val expires: Long?)
    private val entries = mutableListOf<Entry>()
    @Volatile var version: Long = 0L
        private set
    @Synchronized fun receive(url: URL, headers: Map<String, List<String>>) {
        receive(url, headers.entries.flatMap { entry -> entry.value.map { value -> entry.key to value } })
    }
    @Synchronized fun receive(url: URL, headers: List<Pair<String, String>>) {
        val setCookies = headers.filter { it.first.equals("Set-Cookie", true) }
        if (setCookies.isEmpty()) return
        val origin = url.host.lowercase(java.util.Locale.ROOT)
        setCookies.flatMap { (_, raw) ->
            // Some gateways combine Set-Cookie fields. A date comma is not a cookie separator.
            raw.split(Regex(",(?=\\s*[!#$%&'*+.^_`|~0-9A-Za-z-]+=)"))
        }.forEach cookieLoop@ { raw ->
                val parts = raw.split(';')
                val pair = parts.first().trim(); val equal = pair.indexOf('=')
                if (equal <= 0) return@cookieLoop
                val cookie = runCatching { HttpCookie(pair.substring(0, equal).trim(), pair.substring(equal + 1).trim()) }.getOrNull()
                    ?: return@cookieLoop
                if (cookie.value.any { it == '\r' || it == '\n' }) return@cookieLoop
                val attrs = parts.drop(1).associate { it.substringBefore('=').trim().lowercase(java.util.Locale.ROOT) to it.substringAfter('=', "").trim().trim('"') }
                val hostOnly = "domain" !in attrs
                val domain = attrs["domain"]?.trimStart('.')?.lowercase(java.util.Locale.ROOT) ?: origin
                if (origin != domain && !origin.endsWith(".$domain")) return@cookieLoop
                if (listOf("apple.com", "icloud.com", "icloud-content.com").none { domain == it || domain.endsWith(".$it") }) return@cookieLoop
                cookie.domain = domain
                cookie.secure = "secure" in attrs
                cookie.path = attrs["path"]?.takeIf { it.startsWith('/') }
                    ?: url.path.substringBeforeLast('/', "").ifEmpty { "/" }
                val age = attrs["max-age"]?.toLongOrNull()
                val expires = if (age != null) {
                    if (age <= 0) 0L else System.currentTimeMillis() + age.coerceAtMost(315_360_000L) * 1000
                } else attrs["expires"]?.let(::cookieExpiry)
                entries.removeAll { it.cookie.name == cookie.name && it.cookie.domain == domain && it.cookie.path == cookie.path }
                if (expires == null || expires > System.currentTimeMillis()) entries += Entry(cookie, hostOnly, expires)
        }
        version++
    }
    // RFC 6265 dates are token-based. Invalid Expires must be ignored, not delete a session.
    private fun cookieExpiry(value: String): Long? = runCatching {
        val tokens = value.split(Regex("[^0-9A-Za-z:]+"))
        var time: List<Int>? = null; var day: Int? = null; var month: Int? = null; var year: Int? = null
        val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
        for (token in tokens) {
            when {
                time == null && token.matches(Regex("\\d{1,2}:\\d{1,2}:\\d{1,2}")) -> time = token.split(':').map(String::toInt)
                day == null && token.matches(Regex("\\d{1,2}")) -> day = token.toInt()
                month == null && token.take(3).lowercase(java.util.Locale.ROOT) in months -> month = months.indexOf(token.take(3).lowercase(java.util.Locale.ROOT))
                year == null && token.matches(Regex("\\d{2,4}")) -> year = token.toInt()
            }
        }
        var y = requireNotNull(year)
        if (y in 0..69) y += 2000 else if (y in 70..99) y += 1900
        require(y >= 1601)
        val t = requireNotNull(time)
        java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("GMT"), java.util.Locale.US).apply {
            isLenient = false; clear(); set(y, requireNotNull(month), requireNotNull(day), t[0], t[1], t[2])
        }.timeInMillis
    }.getOrNull()
    @Synchronized fun header(url: URL): String {
        val origin = url.host.lowercase(java.util.Locale.ROOT)
        entries.removeAll { it.expires?.let { expiry -> expiry <= System.currentTimeMillis() } == true }
        return entries.filter {
            val path = url.path.ifEmpty { "/" }
            (origin == it.cookie.domain || (!it.hostOnly && origin.endsWith(".${it.cookie.domain}"))) &&
                (path == it.cookie.path || path.startsWith(it.cookie.path.let { p -> if (p.endsWith('/')) p else "$p/" })) &&
                (!it.cookie.secure || url.protocol == "https")
        }.sortedByDescending { it.cookie.path.length }.joinToString("; ") { "${it.cookie.name}=${it.cookie.value}" }
    }
    @Synchronized fun snapshot(): JSONArray = JSONArray().apply {
        entries.filter { it.expires == null || it.expires > System.currentTimeMillis() }.forEach {
            put(JSONObject().put("name", it.cookie.name).put("value", it.cookie.value).put("domain", it.cookie.domain)
                .put("path", it.cookie.path).put("hostOnly", it.hostOnly).put("secure", it.cookie.secure).put("expires", it.expires))
        }
    }
    @Synchronized fun restore(array: JSONArray) {
        entries.clear()
        repeat(array.length()) { index ->
            val o = array.getJSONObject(index)
            val cookie = HttpCookie(o.getString("name"), o.getString("value")).apply {
                domain = o.getString("domain"); path = o.getString("path"); secure = o.getBoolean("secure")
            }
            entries += Entry(cookie, o.getBoolean("hostOnly"), if (o.has("expires")) o.optLong("expires").takeIf { it > 0 } else null)
        }
        version++
    }
    @Synchronized fun clear() { entries.clear(); version++ }
    fun summary(url: URL): String {
        val names = header(url).split("; ").map { it.substringBefore('=') }.filter(String::isNotBlank).toSet()
        return "cookies=${names.size} webAuth=${"X-APPLE-WEBAUTH-TOKEN" in names} user=${"X-APPLE-WEBAUTH-USER" in names} validate=${"X-APPLE-WEBAUTH-VALIDATE" in names} pcs=${names.count { it.startsWith("X-APPLE-WEBAUTH-PCS-") || it.startsWith("X_APPLE_WEB_KB-") }}"
    }
}

internal data class AppleResponse(val status: Int, val text: String, val headers: Map<String, List<String>>) {
    fun json(): JSONObject = try { JSONObject(text) } catch (_: Exception) {
        throw AppleApiException(status, "Apple 返回了无法解析的响应（HTTP $status）", ApiFailure.DATA, listOf(status))
    }
    fun check() {
        if (status in 200..299) return
        val message = when (status) {
            401, 421 -> "登录会话已失效，请重新登录"
            403 -> "Apple 拒绝访问，请确认账户状态或批准设备上的 iCloud 数据访问请求"
            409 -> "Apple 要求完成双重认证或账户设置"
            412 -> "Apple 要求完成账户设置，请在 Apple 设备上检查账户"
            429 -> "请求过于频繁，请稍后重试"
            in 500..599 -> "Apple 服务暂时不可用（HTTP $status），请稍后重试"
            else -> "Apple 请求未成功（HTTP $status）"
        }
        val failure = when (status) {
            401, 421 -> ApiFailure.SESSION
            403 -> ApiFailure.ACCESS
            409 -> ApiFailure.MFA
            412 -> ApiFailure.SETUP
            429 -> ApiFailure.RATE_LIMIT
            in 500..599 -> ApiFailure.SERVER
            else -> ApiFailure.HTTP
        }
        throw AppleApiException(
            status,
            message,
            failure,
            if (failure == ApiFailure.SERVER || failure == ApiFailure.HTTP) listOf(status) else emptyList(),
        )
    }
}

/** Per-request state shared with the retry loop: whether the connection was established. */
internal class SendState { @Volatile var established = false }

/** App-private HTTP client. Built on OkHttp so name resolution can be supplied directly (see [DohDns]),
 *  which keeps Apple reachable when the device resolver is broken. Requests that never reached the
 *  server are retried with a short backoff; a request that already sent bytes is never replayed. */
internal open class AppleHttp(val cookies: AppleCookies = AppleCookies()) {
    val authState = mutableMapOf<String, String>()
    val diagnostics = NativeDiagnostics()
    /** Appends a short description of the active network to transient-failure logs. */
    var networkState: (() -> String)? = null
    /** Delay before each retry; an empty array disables retries (used by tests). */
    protected open val retryDelays = longArrayOf(500L, 1_500L)

    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .dns(DohDns)
        .build()

    init { DohDns.onRoute = { route -> diagnostics.event("DNS", route, "", "fallback") } }

    open fun request(url: String, method: String = "GET", body: String? = null,
        headers: Map<String, String> = emptyMap(), content: Boolean = false,
        length: Long? = null, writeBody: ((OutputStream) -> Unit)? = null,
        readBody: ((InputStream, Long) -> Unit)? = null, followRedirects: Boolean = false, redirects: Int = 0): AppleResponse {
        var retries = 0
        while (true) {
            val sent = SendState()
            try {
                return execute(url, method, body, headers, content, length, writeBody, readBody, followRedirects, redirects, sent)
            } catch (e: Exception) {
                val streaming = readBody != null || writeBody != null
                if (retries >= retryDelays.size || !isRetryable(e, sent.established, method, streaming)) throw e
                val host = runCatching { URL(url).host }.getOrDefault("unknown")
                val path = runCatching { URL(url).path }.getOrDefault("")
                diagnostics.event(method, host, path,
                    "retry=${retries + 1}/${retryDelays.size} exception=${e.javaClass.simpleName} net=${networkState?.invoke() ?: "unknown"}")
                Thread.sleep(retryDelays[retries++])
            }
        }
    }

    /** Downloads a small image from an allowed Apple host. Path and query are never logged: account
     *  avatar URLs embed account and card identifiers. Redirects are followed only to hosts that
     *  [AppleHosts] already allows. Best effort — any failure returns null. */
    fun image(url: String, maxBytes: Long = MAX_IMAGE_BYTES): ByteArray? {
        var target = runCatching { AppleHosts.requireAllowed(url, content = true) }.getOrNull() ?: return null
        var hop = 0
        while (hop < MAX_IMAGE_REDIRECTS) {
            diagnostics.event("GET", target.host, "/avatar", cookies.summary(target))
            val builder = Request.Builder()
                .url(target)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "image/*")
                .header("Referer", "https://www.icloud.com/")
            cookies.header(target).takeIf(String::isNotEmpty)?.let { builder.header("Cookie", it) }
            val response = try {
                client.newCall(builder.build()).execute()
            } catch (e: Exception) {
                diagnostics.event("GET", target.host, "/avatar", "exception=${e.javaClass.simpleName} hop=$hop")
                return null
            }
            response.use { result ->
                diagnostics.event("GET", target.host, "/avatar", "HTTP=${result.code} hop=$hop")
                if (result.code in listOf(301, 302, 303, 307, 308)) {
                    val location = result.header("Location") ?: return null
                    target = runCatching {
                        AppleHosts.requireAllowed(java.net.URL(target, location).toString(), content = true)
                    }.getOrNull() ?: return null
                    hop++
                    return@use
                }
                if (result.code !in 200..299) return null
                val body = result.body ?: return null
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                body.byteStream().use { stream ->
                    var total = 0L
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > maxBytes) {
                            diagnostics.event("GET", target.host, "/avatar", "tooLarge")
                            return null
                        }
                        out.write(buffer, 0, read)
                    }
                }
                return out.toByteArray().takeIf(::looksLikeImage)
            }
        }
        return null
    }

    private fun looksLikeImage(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val jpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()
        val png = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte()
        val gif = bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte()
        val webp = bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[8] == 'W'.code.toByte()
        val heif = bytes[4] == 'f'.code.toByte() && bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() && bytes[7] == 'p'.code.toByte()
        return jpeg || png || gif || webp || heif
    }

    /** Only failures that prove nothing reached Apple are retried. A request that connected may have
     *  been processed, so it is replayed only when it is a plain idempotent GET that timed out. */
    private fun isRetryable(e: Exception, established: Boolean, method: String, streaming: Boolean): Boolean = when {
        e is java.net.UnknownHostException -> true
        !established -> e is java.net.ConnectException || e is java.net.SocketTimeoutException ||
            e is javax.net.ssl.SSLException || e is java.io.IOException
        else -> !streaming && method == "GET" && e is java.net.SocketTimeoutException
    }

    protected open fun execute(url: String, method: String, body: String?, headers: Map<String, String>, content: Boolean,
        length: Long?, writeBody: ((OutputStream) -> Unit)?, readBody: ((InputStream, Long) -> Unit)?,
        followRedirects: Boolean, redirects: Int, sent: SendState): AppleResponse {
        val address = AppleHosts.requireAllowed(url, content)
        diagnostics.event(method, address.host, address.path, cookies.summary(address))
        val mediaType = headers.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value?.toMediaTypeOrNull()
        val bodyBytes = if (writeBody == null) body?.toByteArray(Charsets.UTF_8) else null
        val requestBody: RequestBody? = when {
            writeBody != null -> object : RequestBody() {
                override fun contentType(): MediaType = mediaType ?: "application/octet-stream".toMediaType()
                override fun contentLength(): Long = length ?: -1L
                override fun isOneShot(): Boolean = true
                override fun writeTo(sink: BufferedSink) { sent.established = true; writeBody(sink.outputStream()) }
            }
            bodyBytes != null -> object : RequestBody() {
                override fun contentType(): MediaType = mediaType ?: "text/plain;charset=UTF-8".toMediaType()
                override fun contentLength(): Long = bodyBytes.size.toLong()
                override fun writeTo(sink: BufferedSink) { sent.established = true; sink.write(bodyBytes) }
            }
            method in listOf("POST", "PUT", "PATCH") -> ByteArray(0).toRequestBody(mediaType)
            else -> null
        }
        val builder = Request.Builder()
            .url(address)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .header("Origin", "https://www.icloud.com")
            .header("Referer", "https://www.icloud.com/")
        cookies.header(address).takeIf(String::isNotEmpty)?.let { builder.header("Cookie", it) }
        headers.forEach { (key, value) -> builder.header(key, value) }
        builder.method(method, requestBody)
        try {
            client.newCall(builder.build()).execute().use { response ->
                val status = response.code
                sent.established = true
                diagnostics.event(method, address.host, address.path, "HTTP=$status")
                val responseHeaders = mutableListOf<Pair<String, String>>()
                response.headers.forEach { (name, value) -> responseHeaders += name to value }
                cookies.receive(address, responseHeaders)
                if (responseHeaders.any { it.first.equals("Set-Cookie", true) }) {
                    diagnostics.event(method, address.host, address.path, "receivedSetCookie=${responseHeaders.count { it.first.equals("Set-Cookie", true) }} ${cookies.summary(address)}")
                }
                if (address.host == "idmsa.apple.com") AUTH_HEADERS.forEach { header ->
                    response.header(header)?.let { authState[header] = it }
                }
                if (followRedirects && method == "GET" && status in listOf(301, 302, 303, 307, 308)) {
                    if (redirects >= 5) throw AppleApiException(status, "Apple 服务跳转次数过多", ApiFailure.REDIRECT)
                    val target = URL(address, response.header("Location") ?: throw AppleApiException(status, "Apple 未返回跳转地址", ApiFailure.REDIRECT))
                    AppleHosts.requireAllowed(target.toString(), content)
                    // Never forward IDMS authorization headers to another host.
                    val nextHeaders = if (target.host == address.host) headers else emptyMap()
                    return request(target.toString(), headers = nextHeaders, content = content, readBody = readBody,
                        followRedirects = true, redirects = redirects + 1)
                }
                val responseBody = response.body
                if (readBody != null && status in 200..299) {
                    val stream = responseBody?.byteStream() ?: throw AppleApiException(0, "Apple 未返回数据", ApiFailure.NO_ADDRESS)
                    stream.use { readBody(it, responseBody.contentLength()) }
                    return AppleResponse(status, "", response.headers.toMultimap())
                }
                val text = responseBody?.let { readLimited(it) }.orEmpty()
                if (status !in 200..299 && text.trimStart().startsWith('{')) {
                    val error = runCatching { JSONObject(text) }.getOrNull()
                    val reason = listOf("error", "reason", "errorMessage", "errorReason").mapNotNull { error?.optString(it)?.takeIf(String::isNotBlank) }.joinToString(" ")
                    val kind = when {
                        reason.contains("Missing X-APPLE-WEBAUTH-TOKEN", true) -> "missingWebAuthCookie"
                        reason.contains("Missing X-APPLE-WEBAUTH-USER", true) -> "missingWebAuthUser"
                        reason.contains("Missing PCS", true) -> "missingPcsCookies"
                        reason.contains("Invalid Session", true) || reason.contains("InvalidSession", true) -> "invalidSession"
                        else -> "unclassified"
                    }
                    diagnostics.event(method, address.host, address.path, "apiError=$kind")
                }
                return AppleResponse(status, text, response.headers.toMultimap())
            }
        } catch (e: AppleDnsException) {
            throw e
        } catch (e: java.net.UnknownHostException) {
            diagnostics.event(method, address.host, address.path, "exception=${e.javaClass.simpleName}")
            throw AppleDnsException(address.host, networkState?.invoke() ?: "unknown")
        } catch (e: Exception) {
            diagnostics.event(method, address.host, address.path, "exception=${e.javaClass.simpleName}")
            throw e
        }
    }

    private fun readLimited(body: ResponseBody): String {
        val source = body.source()
        source.request(MAX_RESPONSE_BYTES + 1)
        if (source.buffer.size > MAX_RESPONSE_BYTES) throw AppleApiException(0, "Apple 响应过大，无法安全解析", ApiFailure.RESPONSE_TOO_LARGE)
        return source.readUtf8()
    }

    companion object {
        const val USER_AGENT = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        val AUTH_HEADERS = listOf("scnt", "X-Apple-ID-Session-Id", "X-Apple-Auth-Attributes", "X-Apple-Session-Token",
            "X-Apple-ID-Account-Country", "X-Apple-TwoSV-Trust-Token")
        private const val MAX_RESPONSE_BYTES = 16L * 1024 * 1024
        private const val MAX_IMAGE_BYTES = 8L * 1024 * 1024
        private const val MAX_IMAGE_REDIRECTS = 4
        fun query(url: String, values: Map<String, String>): String = url + (if ('?' in url) "&" else "?") +
            values.entries.joinToString("&") { "${encode(it.key)}=${encode(it.value)}" }
        fun encode(value: String): String = java.net.URLEncoder.encode(value, "UTF-8")
    }
}
