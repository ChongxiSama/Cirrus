package us.chongxi.cirrus.auth

import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** SRP-6a, RFC 5054 2048-bit group; Apple's s2k/s2k_fo password derivation. */
internal class AppleSrp(
    private val account: String,
    private val passwordHash: ByteArray,
    private val secret: BigInteger = BigInteger(2048, SecureRandom()).setBit(2047),
) {
    val publicKey: ByteArray = unsigned(G.modPow(secret, N))
    data class Proof(val m1: ByteArray, val m2: ByteArray)

    fun proof(salt: ByteArray, serverPublicKey: ByteArray, iterations: Int, protocol: String): Proof {
        try {
            require(iterations in 1..1_000_000) { "Apple 返回了无效的密钥迭代次数" }
            require(salt.isNotEmpty() && salt.size <= 1024 && serverPublicKey.size <= 256)
            val b = BigInteger(1, serverPublicKey)
            require(b > BigInteger.ZERO && b < N) { "Apple 返回了无效的 SRP 公钥" }
            val u = BigInteger(1, hash(pad(publicKey), pad(unsigned(b))))
            require(u != BigInteger.ZERO)
            val input = when (protocol) {
                "s2k" -> passwordHash.copyOf()
                "s2k_fo" -> passwordHash.joinToString("") { "%02x".format(it.toInt() and 255) }.toByteArray(Charsets.US_ASCII)
                else -> error("暂不支持 Apple 登录协议：$protocol")
            }
            val derived = try { pbkdf2(input, salt, iterations) } finally { input.fill(0) }
            val x = try { BigInteger(1, hash(salt, hash(byteArrayOf(58), derived))) } finally { derived.fill(0) }
            val k = BigInteger(1, hash(unsigned(N), pad(unsigned(G))))
            val shared = (b - k * G.modPow(x, N)).mod(N).modPow(secret + u * x, N)
            val key = hash(unsigned(shared))
            val xor = hash(unsigned(N)).zip(hash(pad(unsigned(G)))) { a, c -> (a.toInt() xor c.toInt()).toByte() }.toByteArray()
            val m1 = hash(xor, hash(account.toByteArray(Charsets.UTF_8)), salt, publicKey, unsigned(b), key)
            return Proof(m1, hash(publicKey, m1, key)).also { key.fill(0) }
        } finally {
            passwordHash.fill(0)
        }
    }

    companion object {
        private val N = BigInteger(
            "AC6BDB41324A9A9BF166DE5E1389582FAF72B6651987EE07FC3192943DB56050A37329CBB4" +
                "A099ED8193E0757767A13DD52312AB4B03310DCD7F48A9DA04FD50E8083969EDB767B0CF60" +
                "95179A163AB3661A05FBD5FAAAE82918A9962F0B93B855F97993EC975EEAA80D740ADBF4FF" +
                "747359D041D5C33EA71D281E446B14773BCA97B43A23FB801676BD207A436C6481F1D2B907" +
                "8717461A5B9D32E688F87748544523B524B0D57D5EA77A2775D2ECFA032CFBDBF52FB37861" +
                "60279004E57AE6AF874E7303CE53299CCC041C7BC308D82A5698F3A8D0C38271AE35F8E9DB" +
                "FBB694B5C803D89F7AE435DE236D525F54759B65E372FCD68EF20FA7111F9E4AFF73", 16,
        )
        private val G = BigInteger.valueOf(2)
        fun hash(vararg chunks: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").run {
            chunks.forEach(::update)
            digest()
        }
        private fun unsigned(value: BigInteger): ByteArray = value.toByteArray().let {
            if (it.size > 1 && it[0] == 0.toByte()) it.copyOfRange(1, it.size) else it
        }
        private fun pad(bytes: ByteArray) = ByteArray(256 - bytes.size) + bytes
        // PBEKeySpec converts chars; this protocol needs arbitrary binary password bytes.
        private fun pbkdf2(password: ByteArray, salt: ByteArray, iterations: Int): ByteArray {
            val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(password, "HmacSHA256")) }
            var u = mac.doFinal(salt + byteArrayOf(0, 0, 0, 1))
            val result = u.copyOf()
            repeat(iterations - 1) {
                val next = mac.doFinal(u)
                u.fill(0)
                u = next
                for (i in result.indices) result[i] = (result[i].toInt() xor u[i].toInt()).toByte()
            }
            u.fill(0)
            return result
        }
    }
}
