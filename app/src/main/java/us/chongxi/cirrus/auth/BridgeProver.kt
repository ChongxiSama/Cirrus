package us.chongxi.cirrus.auth

import org.bouncycastle.crypto.ec.CustomNamedCurves
import org.bouncycastle.crypto.generators.SCrypt
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Apple's SPAKE2Web challenge; ephemeral and never persisted. */
internal class BridgeProver(salt: String, code: String) : AutoCloseable {
    private val curve = CustomNamedCurves.getByName("secp256r1")
    private val m = curve.curve.decodePoint(hex("02886e2f97ace46e55ba9dd7242579f2993b64e16ef3dcab95afd497333d8fa12f"))
    private val n = curve.curve.decodePoint(hex("03d8bbd6c639c62937b04d997f38c3770719c629d7014d49a24b4f98baa1292b49"))
    private val x = generateSequence { BigInteger(256, SecureRandom()) }.first { it.signum() > 0 && it < curve.n }
    private val derived = SCrypt.generate(code.toByteArray(Charsets.UTF_8), decode(salt).also { require(it.size in 1..1024) }, 16384, 8, 1, 64)
    private val w0 = BigInteger(1, derived.copyOfRange(0, 32))
    private val w1 = BigInteger(1, derived.copyOfRange(32, 64))
    val message1: ByteArray = curve.g.multiply(x).add(m.multiply(w0)).normalize().getEncoded(false)
    private var confirmations = ByteArray(0)
    private var shared = ByteArray(0)
    private var verifierKey = ByteArray(0)

    init { derived.fill(0) }

    fun acceptServer(serverMessage: ByteArray, confirmation: ByteArray): ByteArray {
        require(serverMessage.size == 65 || serverMessage.size == 33) { "设备验证返回了无效的公钥" }
        val server = curve.curve.decodePoint(serverMessage).normalize()
        require(!server.isInfinity && server.isValid) { "设备验证返回了无效的公钥" }
        val adjusted = server.subtract(n.multiply(w0)).normalize()
        require(!adjusted.isInfinity) { "设备验证公钥无效" }
        val transcript = listOf("SPAKE2Web".toByteArray(), "com.apple.security.webprover".toByteArray(),
            "com.apple.security.webverifier".toByteArray(), m.getEncoded(false), n.getEncoded(false), message1,
            server.getEncoded(false), adjusted.multiply(x).normalize().getEncoded(false),
            adjusted.multiply(w1).normalize().getEncoded(false), unsigned(w0)).fold(ByteArray(0)) { all, part ->
            all + ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(part.size.toLong()).array() + part
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(transcript)
        confirmations = hkdf(digest, "ConfirmationKeys", 64)
        shared = hkdf(digest, "SharedKey", 32)
        val expected = hmac(confirmations.copyOfRange(32, 64), message1)
        require(MessageDigest.isEqual(expected, confirmation)) { "验证码未通过设备确认，请重新发送验证请求" }
        verifierKey = hkdf(shared, "webVerifier", 32)
        return hmac(confirmations.copyOfRange(0, 32), serverMessage)
    }
    fun decrypt(encrypted: String): String {
        require(verifierKey.size == 32)
        val data = decode(encrypted)
        require(data.size >= 29 && data[0] == 0.toByte()) { "设备验证返回了无效的确认数据" }
        val plaintext = Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(verifierKey, "AES"), GCMParameterSpec(128, data.copyOfRange(1, 13)))
            updateAAD(byteArrayOf(0))
            doFinal(data.copyOfRange(29, data.size) + data.copyOfRange(13, 29))
        }
        return try { String(plaintext, Charsets.UTF_8) } finally { plaintext.fill(0) }
    }
    override fun close() { derived.fill(0); confirmations.fill(0); shared.fill(0); verifierKey.fill(0) }
    private fun hkdf(key: ByteArray, label: String, length: Int): ByteArray {
        val prk = hmac(ByteArray(32), key)
        var result = ByteArray(0); var previous = ByteArray(0); var counter = 1
        while (result.size < length) {
            previous = hmac(prk, previous + label.toByteArray(Charsets.UTF_8) + byteArrayOf(counter++.toByte()))
            result += previous
        }
        prk.fill(0)
        return result.copyOf(length)
    }
    private fun hmac(key: ByteArray, data: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key, "HmacSHA256")); doFinal(data)
    }
    private fun unsigned(value: BigInteger) = value.toByteArray().let { if (it.size > 1 && it[0] == 0.toByte()) it.copyOfRange(1, it.size) else it }
    private fun decode(value: String) = Base64.getDecoder().decode(value)
    private fun hex(value: String) = value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
