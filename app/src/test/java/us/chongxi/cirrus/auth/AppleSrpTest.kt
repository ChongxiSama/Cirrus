package us.chongxi.cirrus.auth

import org.json.JSONArray
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.util.Base64

class AppleSrpTest {
    @Test fun matchesIndependentPysrpVectorsForBothApplePasswordProtocols() {
        val fixture = javaClass.getResource("/srp-vectors.json")!!.readText()
        val vectors = JSONArray(fixture)
        repeat(vectors.length()) { index ->
            val v = vectors.getJSONObject(index)
            val digest = AppleSrp.hash(v.getString("password").toByteArray())
            val client = AppleSrp(v.getString("account"), digest, BigInteger(v.getString("a"), 16))
            assertEquals(v.getString("A"), Base64.getEncoder().encodeToString(client.publicKey))
            val proof = client.proof(Base64.getDecoder().decode(v.getString("salt")), Base64.getDecoder().decode(v.getString("b")),
                v.getInt("iterations"), v.getString("protocol"))
            assertEquals(v.getString("m1"), Base64.getEncoder().encodeToString(proof.m1))
            assertEquals(v.getString("m2"), Base64.getEncoder().encodeToString(proof.m2))
            assertTrue(digest.all { it == 0.toByte() })
        }
    }
    @Test fun rejectsInvalidServerPublicKeyAndErasesPasswordDigest() {
        val digest = ByteArray(32) { 42 }
        try {
            AppleSrp("test@example.invalid", digest).proof(byteArrayOf(1), byteArrayOf(0), 1000, "s2k")
            throw AssertionError("Accepted zero server public key")
        } catch (_: IllegalArgumentException) { assertArrayEquals(ByteArray(32), digest) }
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsUnboundedServerIterations() {
        AppleSrp("test@example.invalid", ByteArray(32)).proof(byteArrayOf(1), byteArrayOf(2), Int.MAX_VALUE, "s2k")
    }
}
