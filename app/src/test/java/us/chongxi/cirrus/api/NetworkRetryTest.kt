package us.chongxi.cirrus.api

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class NetworkRetryTest {
    /** Fails with the given exceptions in order, then succeeds. */
    private class FakeHttp(private val failures: List<Exception>, private val establish: Boolean = false) : AppleHttp() {
        override val retryDelays = longArrayOf(0L, 0L)
        var calls = 0
        override fun execute(url: String, method: String, body: String?, headers: Map<String, String>, content: Boolean,
            length: Long?, writeBody: ((OutputStream) -> Unit)?, readBody: ((InputStream, Long) -> Unit)?,
            followRedirects: Boolean, redirects: Int, sent: SendState): AppleResponse {
            calls++
            sent.established = establish
            failures.getOrNull(calls - 1)?.let { throw it }
            return AppleResponse(200, "{}", emptyMap())
        }
    }

    @Test fun dnsFailureIsRetriedBecauseNothingReachedTheServer() {
        val http = FakeHttp(listOf(UnknownHostException("setup.icloud.com"), UnknownHostException("setup.icloud.com")))
        assertEquals(200, http.request("https://setup.icloud.com/setup/ws/1/validate", "POST", "null").status)
        assertEquals(3, http.calls)
    }

    @Test fun retryGivesUpAfterTheConfiguredAttempts() {
        val http = FakeHttp(List(3) { UnknownHostException("setup.icloud.com") })
        try { http.request("https://setup.icloud.com/setup/ws/1/validate", "POST", "null"); fail("Expected failure") }
        catch (_: UnknownHostException) { }
        assertEquals(3, http.calls)
    }

    @Test fun requestIsNotReplayedOnceTheConnectionWasEstablished() {
        val http = FakeHttp(listOf(IOException("broken pipe")), establish = true)
        try { http.request("https://setup.icloud.com/setup/ws/1/validate", "POST", "null"); fail("Expected failure") }
        catch (_: IOException) { }
        assertEquals(1, http.calls)
    }

    @Test fun streamingTransferIsNotReplayedAfterConnect() {
        val http = FakeHttp(listOf(SocketTimeoutException("read timed out")), establish = true)
        try {
            http.request("https://cws.icloud-content.com/file", readBody = { _, _ -> })
            fail("Expected failure")
        } catch (_: SocketTimeoutException) { }
        assertEquals(1, http.calls)
    }
}
