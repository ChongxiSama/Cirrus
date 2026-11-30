package us.chongxi.cirrus.auth

import org.json.JSONObject
import org.json.JSONTokener
import us.chongxi.cirrus.api.ApiFailure
import us.chongxi.cirrus.api.AppleApiException
import us.chongxi.cirrus.api.AppleHttp
import us.chongxi.cirrus.api.AppleResponse
import java.io.ByteArrayOutputStream
import java.net.URI
import java.nio.ByteBuffer
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.UUID

internal data class BridgeBoot(val data: JSONObject, val hasDevices: Boolean, val sourceAppId: String?) {
    val supported: Boolean get() = data.optString("apnsTopic").isNotBlank() &&
        (data.optString("webSocketUrl").isNotBlank() || data.optString("apnsEnvironment") in listOf("prod", "sandbox"))
    fun host(): String {
        val value = data.optString("webSocketUrl")
        val host = if (value.isNotBlank()) {
            val uri = URI(if ("://" in value) value else "wss://$value")
            require(uri.scheme == "wss" && uri.userInfo == null && uri.port in listOf(-1, 443)) { "Apple 推送地址无效" }
            uri.host?.lowercase() ?: error("Apple 推送地址无效")
        } else when (data.optString("apnsEnvironment")) {
            "prod" -> "websocket.push.apple.com"
            "sandbox" -> "websocket.sandbox.push.apple.com"
            else -> error("Apple 未提供推送环境")
        }
        require(host.endsWith(".push.apple.com")) { "Apple 推送地址不受支持" }
        return host
    }
    companion object {
        fun options(text: String): JSONObject {
            if (text.trimStart().startsWith('{')) return JSONObject(text)
            val scripts = Regex("<script\\b([^>]*)>([\\s\\S]*?)</script\\s*>", RegexOption.IGNORE_CASE)
            for (match in scripts.findAll(text)) {
                val classes = Regex("\\bclass\\s*=\\s*([\"'])(.*?)\\1", RegexOption.IGNORE_CASE)
                    .find(match.groupValues[1])?.groupValues?.get(2).orEmpty().split(Regex("\\s+"))
                if ("boot_args" in classes) return JSONObject(match.groupValues[2].trim())
            }
            throw AppleApiException(0, "Apple 未提供设备验证初始化信息，请选择短信或重新登录", ApiFailure.DEVICE_SETUP)
        }
        fun from(options: JSONObject): BridgeBoot {
            val direct = options.optJSONObject("direct") ?: options
            val two = direct.optJSONObject("twoSV") ?: direct
            return BridgeBoot(two.optJSONObject("bridgeInitiateData") ?: JSONObject(), direct.optBoolean("hasTrustedDevices"),
                two.opt("sourceAppId")?.toString()?.takeIf { it.isNotBlank() && it != "null" })
        }
    }
}

/** Protobuf subset used by Apple's webcourier. Bounded parsing; unknown wire types fail closed. */
internal object BridgeWire {
    fun number(field: Int, value: Long): ByteArray = varint((field.toLong() shl 3)) + varint(value)
    fun bytes(field: Int, data: ByteArray): ByteArray = varint((field.toLong() shl 3) or 2) + varint(data.size.toLong()) + data
    fun text(field: Int, data: String) = bytes(field, data.toByteArray(Charsets.UTF_8))
    private fun varint(value: Long): ByteArray {
        require(value >= 0)
        val out = ByteArrayOutputStream(); var remaining = value
        do { out.write(((remaining and 127) or if (remaining > 127) 128 else 0).toInt()); remaining = remaining ushr 7 } while (remaining != 0L)
        return out.toByteArray()
    }
    fun fields(data: ByteArray): Map<Int, List<Any>> {
        require(data.size <= 1024 * 1024)
        var offset = 0
        fun read(): Long {
            var value = 0L; var shift = 0
            while (shift <= 56) {
                require(offset < data.size) { "Apple 推送数据不完整" }
                val byte = data[offset++].toInt() and 255
                value = value or ((byte and 127).toLong() shl shift)
                if (byte and 128 == 0) return value
                shift += 7
            }
            error("Apple 推送整数无效")
        }
        val result = mutableMapOf<Int, MutableList<Any>>()
        while (offset < data.size) {
            val key = read(); val field = key ushr 3
            require(field in 1..536_870_911)
            val value: Any = when ((key and 7).toInt()) {
                0 -> read()
                2 -> {
                    val length = read()
                    require(length <= data.size - offset) { "Apple 推送数据不完整" }
                    data.copyOfRange(offset, offset + length.toInt()).also { offset += length.toInt() }
                }
                else -> error("Apple 推送数据格式不受支持")
            }
            result.getOrPut(field.toInt()) { mutableListOf() }.add(value)
        }
        return result
    }
}

internal class TrustedDeviceBridge(
    private val boot: BridgeBoot,
    private val http: AppleHttp,
    private val headers: () -> Map<String, String>,
) : AutoCloseable {
    private var socket: BridgeSocket? = null
    private var session = ""
    private var token = ""
    private var push = JSONObject()
    private var legacy = false
    var ready = false; private set
    private val topic = boot.data.optString("apnsTopic")
    private val topicHash = MessageDigest.getInstance("SHA-1").digest(topic.toByteArray(Charsets.UTF_8))
    private fun bridgeHeaders() = headers() + (boot.sourceAppId?.let { mapOf("X-Apple-App-Id" to it) } ?: emptyMap())
    private fun request(path: String, data: JSONObject): AppleResponse {
        val response = http.request("https://idmsa.apple.com/appleauth/auth$path", "POST", data.toString(), bridgeHeaders())
        if (response.status !in listOf(200, 204, 409)) response.check()
        return response
    }
    fun start() {
        close()
        require(boot.supported && topic.length <= 256) { "Apple 未提供可用的设备验证请求信息，请选择短信验证" }
        val host = boot.host()
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val pub = pair.public as ECPublicKey
        fun coordinate(n: java.math.BigInteger): ByteArray = n.toByteArray().let {
            val raw = if (it.size > 32 && it[0] == 0.toByte()) it.copyOfRange(1, it.size) else it
            require(raw.size <= 32); ByteArray(32 - raw.size) + raw
        }
        val public = byteArrayOf(4) + coordinate(pub.w.affineX) + coordinate(pub.w.affineY)
        var timestamp = System.currentTimeMillis()
        try {
            for (attempt in 0..1) {
                val nonce = byteArrayOf(0) + ByteBuffer.allocate(8).putLong(timestamp).array() + ByteArray(8).also { SecureRandom().nextBytes(it) }
                val signature = Signature.getInstance("SHA256withECDSA").run { initSign(pair.private); update(nonce); sign() }
                val connection = BridgeWire.bytes(1, BridgeWire.bytes(1, public) + BridgeWire.bytes(2, nonce) +
                    BridgeWire.bytes(3, byteArrayOf(1, 3) + signature) + BridgeWire.bytes(5, BridgeWire.number(1, 86400)))
                http.diagnostics.event("WSS", host, "/bridge/connect", "connecting")
                socket = BridgeSocket(host, connection.toHex(), AppleHttp.USER_AGENT)
                val deadline = System.nanoTime() + 30_000_000_000L
                var retry = false
                while (System.nanoTime() < deadline) {
                    val message = BridgeWire.fields(requireNotNull(socket).readUntil(deadline))
                    val raw = message[1]?.firstOrNull() ?: continue
                    val response = BridgeWire.fields(raw as? ByteArray ?: error("Apple 推送响应无效"))
                    val status = response[2]?.firstOrNull() ?: 0L
                    require(status is Long)
                    if (status == 2L && attempt == 0) {
                        timestamp = Math.multiplyExact(response[3]?.firstOrNull() as? Long ?: error("Apple 推送时间无效"), 1000L)
                        socket?.close(); socket = null; retry = true; break
                    }
                    require(status == 0L) { "Apple 推送连接未被接受" }
                    val encoded = response[1]?.firstOrNull() as? ByteArray ?: error("Apple 未返回推送令牌")
                    token = Base64.getDecoder().decode(String(encoded, Charsets.US_ASCII)).toHex()
                    require(token.isNotEmpty() && token.length <= 4096)
                    socket!!.send(BridgeWire.bytes(3, BridgeWire.text(1, topic)))
                    session = "${UUID.randomUUID()}-${System.currentTimeMillis() / 1000}"
                    // This POST must precede waiting for the first push: it triggers the device request.
                    request("/bridge/step/0", JSONObject().put("sessionUUID", session).put("ptkn", token))
                    push = readPush(initial = true)
                    legacy = push.optString("txnid").endsWith("_W")
                    ready = true
                    http.diagnostics.event("WSS", host, "/bridge/prompt", if (legacy) "ready route=legacy" else "ready route=spake2")
                    return
                }
                if (!retry) throw java.net.SocketTimeoutException("Apple push bootstrap timeout")
            }
            throw AppleApiException(0, "Apple 推送时间校验未成功，请重新发送", ApiFailure.DEVICE_UNAVAILABLE)
        } catch (e: Exception) {
            http.diagnostics.event("WSS", host, "/bridge/prompt", "failed=${e.javaClass.simpleName}")
            close(); throw e
        }
    }
    private fun readPush(initial: Boolean = false): JSONObject {
        val deadline = System.nanoTime() + 30_000_000_000L
        while (System.nanoTime() < deadline) {
            val fields = BridgeWire.fields(requireNotNull(socket).readUntil(deadline))
            val raw = fields[2]?.firstOrNull()
            if (raw == null) {
                http.diagnostics.event("WSS", boot.host(), "/bridge/prompt", "pushFrame=nonNotification initial=$initial")
                continue
            }
            val message = BridgeWire.fields(raw as? ByteArray ?: error("Apple 设备消息无效"))
            val receivedTopic = message[1]?.firstOrNull() as? ByteArray ?: error("Apple 设备消息缺少主题")
            val id = message[2]?.firstOrNull() as? Long ?: error("Apple 设备消息标识无效")
            socket!!.send(BridgeWire.bytes(2, BridgeWire.bytes(1, receivedTopic) + BridgeWire.number(2, id)))
            if (!receivedTopic.contentEquals(topicHash) && String(receivedTopic, Charsets.UTF_8) != topic) {
                http.diagnostics.event("WSS", boot.host(), "/bridge/prompt", "pushFrame=topicMismatch initial=$initial")
                continue
            }
            http.diagnostics.event("WSS", boot.host(), "/bridge/prompt", "pushFrame=matchedTopic initial=$initial")
            val bytes = message[4]?.firstOrNull() as? ByteArray ?: error("Apple 设备消息内容无效")
            val text = String(bytes, Charsets.UTF_8)
            var offset = text.indexOf('{'); var count = 0
            var data: JSONObject? = null
            while (offset >= 0 && count++ < 128) {
                data = runCatching { JSONTokener(text.substring(offset)).nextValue() as? JSONObject }.getOrNull()
                if (data != null) break
                offset = text.indexOf('{', offset + 1)
            }
            val result = data ?: error("Apple 设备消息无法解析")
            val echoedSession = result.optString("sessionUUID").takeIf(String::isNotBlank)
            val flow = echoedSession ?: result.optString("flowid").takeIf(String::isNotBlank) ?: error("Apple 设备消息缺少会话标识")
            require(if (initial) echoedSession == null || echoedSession == session else flow == session) { "Apple 设备消息会话不匹配" }
            require(result.optInt("ec", 0) == 0) { "Apple 设备拒绝了此次验证请求" }
            if (initial) session = flow
            return result
        }
        throw java.net.SocketTimeoutException("Apple device push timeout")
    }
    fun verify(code: String) {
        check(ready && socket != null) { "设备验证请求已失效，请重新发送" }
        try {
            if (legacy) {
                val result = request("/verify/trusteddevice/securitycode", JSONObject().put("securityCode", JSONObject().put("code", code)))
                if (result.status == 409 && result.json().optJSONObject("securityCode")?.optBoolean("valid") != true)
                    throw AppleApiException(409, "设备验证码未被接受，请重新发送验证请求", ApiFailure.CODE_INVALID)
                return
            }
            BridgeProver(push.getString("salt"), code).use { prover ->
                step(2, Base64.getEncoder().encodeToString(prover.message1))
                push = readPush()
                require(push.optString("nextStep") == "4") { "Apple 设备验证步骤不匹配" }
                val parts = String(Base64.getDecoder().decode(push.getString("data")), Charsets.UTF_8).split('_', limit = 2)
                require(parts.size == 2) { "Apple 设备验证响应不完整" }
                val confirmation = prover.acceptServer(Base64.getDecoder().decode(parts[0]), Base64.getDecoder().decode(parts[1]))
                step(4, Base64.getEncoder().encodeToString(confirmation))
                push = readPush()
                require(push.optString("nextStep") in listOf("4", "6")) { "Apple 设备确认步骤不匹配" }
                val validationCode = prover.decrypt(push.getString("encryptedCode"))
                val response = http.request("https://idmsa.apple.com/appleauth/auth/bridge/code/validate", "POST",
                    JSONObject().put("sessionUUID", session).put("code", validationCode).toString(), bridgeHeaders())
                if (response.status !in listOf(200, 204, 409)) response.check()
                // Validation has already succeeded; failure to acknowledge completion must not replay the OTP.
                runCatching { step(if (push.optString("nextStep") == "6") 6 else 4, "ZG9uZQ==") }
            }
        } finally { close() }
    }
    private fun step(number: Int, data: String) {
        val body = JSONObject().put("sessionUUID", session).put("data", data).put("ptkn", token).put("nextStep", number)
        push.optString("idmsdata").takeIf(String::isNotBlank)?.let { body.put("idmsdata", it) }
        push.opt("akdata")?.takeUnless { it == JSONObject.NULL }?.let { body.put("akdata", if (it is JSONObject) it.toString() else it) }
        request("/bridge/step/$number", body)
    }
    override fun close() { ready = false; socket?.close(); socket = null; token = ""; push = JSONObject() }
    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it.toInt() and 255) }
}
