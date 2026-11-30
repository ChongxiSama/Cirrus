package us.chongxi.cirrus.auth

import us.chongxi.cirrus.api.DohDns
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** Private, bounded WSS transport. No URL/cookie/token logging; TLS verifies the Apple host. */
internal class BridgeSocket(host: String, connection: String, userAgent: String) : AutoCloseable {
    private val messages = LinkedBlockingQueue<Result<ByteArray>>(64)
    private val random = SecureRandom()
    @Volatile private var closed = false
    private val socket: SSLSocket
    init {
        require(host == "push.apple.com" || host.endsWith(".push.apple.com")) { "不支持的 Apple 推送地址" }
        require(connection.length < 8192 && connection.all { it in '0'..'9' || it in 'a'..'f' })
        val raw = connect(host)
        try {
            socket = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(raw, host, 443, true) as SSLSocket
            socket.soTimeout = 20_000
            socket.sslParameters = socket.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
            socket.startHandshake()
            val key = Base64.getEncoder().encodeToString(ByteArray(16).also(random::nextBytes))
            val request = "GET /v2/$connection HTTP/1.1\r\nHost: $host\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nOrigin: https://idmsa.apple.com\r\nUser-Agent: $userAgent\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Key: $key\r\n\r\n"
            socket.outputStream.write(request.toByteArray(Charsets.US_ASCII))
            val header = ByteArrayOutputStream()
            while (true) {
                val next = socket.inputStream.read()
                if (next < 0) throw EOFException()
                header.write(next)
                require(header.size() <= 16 * 1024) { "Apple 推送握手响应过大" }
                val bytes = header.toByteArray()
                if (bytes.size >= 4 && bytes.takeLast(4) == listOf(13.toByte(), 10.toByte(), 13.toByte(), 10.toByte())) break
            }
            val lines = header.toString("US-ASCII").split("\r\n")
            require(lines.first().split(' ').getOrNull(1) == "101") { "Apple 推送通道握手未成功" }
            val headers = lines.drop(1).filter { ':' in it }.associate { it.substringBefore(':').trim().lowercase() to it.substringAfter(':').trim() }
            val accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1")
                .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray(Charsets.US_ASCII)))
            require(headers["sec-websocket-accept"] == accept && headers["upgrade"].equals("websocket", true)) { "Apple 推送通道握手验证失败" }
            socket.soTimeout = 0
        } catch (e: Exception) { raw.close(); throw e }
        Thread({
            try {
                while (!closed) {
                    val result = receiveMessage()
                    if (!messages.offer(Result.success(result))) throw IllegalStateException("Apple 推送队列已满")
                }
            } catch (e: Exception) {
                if (!closed) { messages.offer(Result.failure(e)); close() }
            }
        }, "cirrus-apple-push").apply { isDaemon = true; start() }
    }
    /** push.apple.com must resolve through the same DoH fallback as the HTTP client: on networks
     *  where the platform resolver is dead, HTTP only works because of that fallback. */
    private fun connect(host: String): Socket {
        val addresses = DohDns.lookup(host)
        var failure: IOException? = null
        for (address in addresses) {
            val candidate = Socket()
            try {
                candidate.connect(InetSocketAddress(address, 443), 15_000)
                return candidate
            } catch (e: IOException) {
                failure = e
                runCatching { candidate.close() }
            }
        }
        throw failure ?: UnknownHostException(host)
    }
    fun readUntil(deadlineNanos: Long): ByteArray =
        (messages.poll((deadlineNanos - System.nanoTime()).coerceAtLeast(0), TimeUnit.NANOSECONDS)
            ?: throw SocketTimeoutException("Apple push timeout")).getOrThrow()
    fun send(bytes: ByteArray) = frame(2, bytes)
    @Synchronized private fun frame(opcode: Int, data: ByteArray) {
        check(!closed) { "设备验证连接已关闭，请重新发送请求" }
        require(data.size <= 1024 * 1024)
        val out = socket.outputStream
        out.write(0x80 or opcode)
        if (data.size < 126) out.write(0x80 or data.size)
        else if (data.size <= 65535) { out.write(0x80 or 126); out.write(data.size ushr 8); out.write(data.size and 255) }
        else { out.write(0x80 or 127); repeat(8) { out.write((data.size.toLong() ushr (56 - 8 * it)).toInt() and 255) } }
        val mask = ByteArray(4).also(random::nextBytes)
        out.write(mask)
        out.write(ByteArray(data.size) { (data[it].toInt() xor mask[it % 4].toInt()).toByte() })
        out.flush()
    }
    private fun exact(size: Int): ByteArray {
        val bytes = ByteArray(size); var count = 0
        while (count < size) { val n = socket.inputStream.read(bytes, count, size - count); if (n < 0) throw EOFException(); count += n }
        return bytes
    }
    private fun receiveMessage(): ByteArray {
        val message = ByteArrayOutputStream(); var started = false
        while (true) {
            val first = exact(2); val a = first[0].toInt() and 255; val b = first[1].toInt() and 255
            require(a and 0x70 == 0 && b and 0x80 == 0) { "Apple 推送帧无效" }
            val opcode = a and 15; val finished = a and 128 != 0
            var length = (b and 127).toLong()
            if (length == 126L) length = exact(2).fold(0L) { n, byte -> (n shl 8) or (byte.toInt() and 255).toLong() }
            else if (length == 127L) length = exact(8).fold(0L) { n, byte -> (n shl 8) or (byte.toInt() and 255).toLong() }
            require(length in 0..1024 * 1024 && message.size() + length <= 1024 * 1024) { "Apple 推送帧过大" }
            if (opcode >= 8) require(finished && length <= 125)
            val payload = exact(length.toInt())
            when (opcode) {
                8 -> throw EOFException("Apple push closed")
                9 -> { frame(10, payload); continue }
                10 -> continue
                1, 2 -> { require(!started); started = true }
                0 -> require(started)
                else -> error("Apple 推送帧类型无效")
            }
            message.write(payload)
            if (finished) return message.toByteArray()
        }
    }
    override fun close() { closed = true; runCatching { socket.close() } }
}
