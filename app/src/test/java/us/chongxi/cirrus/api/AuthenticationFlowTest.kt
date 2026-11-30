package us.chongxi.cirrus.api

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import us.chongxi.cirrus.auth.SessionStore
import java.io.InputStream
import java.io.OutputStream
import java.net.URL

class AuthenticationFlowTest {
    private class MemoryStore : SessionStore {
        var saved: String? = null
        override fun load() = saved
        override fun save(json: String) { saved = json }
        override fun clear() { saved = null }
    }
    private class ScriptedHttp : AppleHttp() {
        data class Step(val method: String, val path: String, val status: Int, val body: String,
            val check: (String?, Map<String, String>) -> Unit = { _, _ -> })
        val steps = ArrayDeque<Step>()
        val requestedUrls = mutableListOf<String>()
        override fun request(url: String, method: String, body: String?, headers: Map<String, String>, content: Boolean,
            length: Long?, writeBody: ((OutputStream) -> Unit)?, readBody: ((InputStream, Long) -> Unit)?, followRedirects: Boolean, redirects: Int): AppleResponse {
            val step = steps.removeFirst()
            requestedUrls += url
            assertEquals(step.method, method)
            assertEquals(step.path, URL(url).path)
            step.check(body, headers)
            if (step.path.endsWith("/signin/complete")) {
                authState["X-Apple-Session-Token"] = "synthetic-session"
                authState["X-Apple-ID-Account-Country"] = "US"
                authState["scnt"] = "synthetic-scnt"
            }
            return AppleResponse(step.status, step.body, emptyMap())
        }
    }
    private fun loginSteps(http: ScriptedHttp, completeStatus: Int = 409) {
        val vector = JSONArray(javaClass.getResource("/srp-vectors.json")!!.readText()).getJSONObject(0)
        http.steps += ScriptedHttp.Step("GET", "/appleauth/auth/authorize/signin", 200, "")
        http.steps += ScriptedHttp.Step("POST", "/appleauth/auth/signin/init", 200,
            JSONObject().put("salt", vector.getString("salt")).put("b", vector.getString("b")).put("c", "synthetic-challenge")
                .put("iteration", 1000).put("protocol", "s2k").toString()) { body, _ ->
            val data = JSONObject(body!!)
            assertEquals(2, data.getJSONArray("protocols").length())
            assertFalse(data.has("password"))
        }
        http.steps += ScriptedHttp.Step("POST", "/appleauth/auth/signin/complete", completeStatus, "{}") { body, _ ->
            val data = JSONObject(body!!)
            assertEquals("synthetic-challenge", data.getString("c"))
            assertEquals(32, java.util.Base64.getDecoder().decode(data.getString("m1")).size)
            assertFalse(body.contains("Synthetic-test-password!"))
        }
    }
    private val accountData = """{"dsInfo":{"dsid":"synthetic-dsid","hsaVersion":2},"hsaTrustedBrowser":true,
        "webservices":{"drivews":{"url":"https://p42-drivews.icloud.com"},"docws":{"url":"https://p42-docws.icloud.com"}}}"""

    @Test fun smsChallengeIsNotPersistedUntilVerifiedAndExchangedForAnAccountSession() = runBlocking {
        val http = ScriptedHttp(); val vault = MemoryStore().apply { saved = "old-session" }; val client = ICloudClient(null, http, vault)
        loginSteps(http)
        http.steps += ScriptedHttp.Step("GET", "/appleauth/auth", 200,
            """<script class="boot_args">{"direct":{"hasTrustedDevices":false,"twoSV":{}}}</script>""")
        http.steps += ScriptedHttp.Step("GET", "/appleauth/auth", 200,
            """{"trustedPhoneNumbers":[{"id":7,"obfuscatedNumber":"•••12"}]}""")
        val password = "Synthetic-test-password!".toCharArray()
        val challenge = client.signIn("cirrus-test@example.invalid", password)!!
        assertNull(vault.saved)
        assertTrue(password.all { it == '\u0000' })
        assertEquals(7, challenge.phones.single().id)
        http.steps += ScriptedHttp.Step("PUT", "/appleauth/auth/verify/phone", 200, "{}") { body, headers ->
            assertEquals(7, JSONObject(body!!).getJSONObject("phoneNumber").getInt("id"))
            assertEquals("synthetic-scnt", headers["scnt"])
        }
        client.sendSms(challenge.phones.single())
        http.steps += ScriptedHttp.Step("POST", "/appleauth/auth/verify/phone/securitycode", 409, """{"securityCode":{"valid":true}}""") { body, _ ->
            assertEquals("123456", JSONObject(body!!).getJSONObject("securityCode").getString("code"))
        }
        http.steps += ScriptedHttp.Step("GET", "/appleauth/auth/2sv/trust", 200, "{}")
        http.steps += ScriptedHttp.Step("POST", "/setup/ws/1/accountLogin", 200, accountData) { body, _ ->
            assertEquals("synthetic-session", JSONObject(body!!).getString("dsWebAuthToken"))
        }
        client.verifyCode("123456")
        assertNotNull(vault.saved)
        assertFalse(vault.saved!!.contains("Synthetic-test-password!"))
        assertFalse(vault.saved!!.contains("123456"))
        assertTrue(http.steps.isEmpty())
    }
    @Test fun failedMfaCodeDoesNotTrustOrPersistSession() = runBlocking {
        val http = ScriptedHttp(); val vault = MemoryStore(); val client = ICloudClient(null, http, vault)
        http.steps += ScriptedHttp.Step("PUT", "/appleauth/auth/verify/phone", 200, "{}")
        client.sendSms(TrustedPhone(1, "test"))
        http.steps += ScriptedHttp.Step("POST", "/appleauth/auth/verify/phone/securitycode", 400, "{}")
        try { client.verifyCode("000000"); fail("Accepted rejected code") }
        catch (e: AppleApiException) { assertEquals(400, e.status) }
        assertNull(vault.saved); assertTrue(http.steps.isEmpty())
    }
    @Test fun expiredSavedSessionIsClearedAndReturnsToLogin() = runBlocking {
        val http = ScriptedHttp(); val vault = MemoryStore().apply {
            saved = """{"clientId":"test-client","account":"test@example.invalid","cookies":[],"auth":{"X-Apple-Session-Token":"synthetic"}}"""
        }
        http.steps += ScriptedHttp.Step("POST", "/setup/ws/1/validate", 421, "{}")
        http.steps += ScriptedHttp.Step("POST", "/setup/ws/1/accountLogin", 401, "{}")
        assertFalse(ICloudClient(null, http, vault).restore())
        assertNull(vault.saved); assertTrue(http.authState.isEmpty())
    }
    @Test fun successfulPasswordExchangeDiscoversServicesWithoutHardcodingPod() = runBlocking {
        val http = ScriptedHttp(); val vault = MemoryStore(); val client = ICloudClient(null, http, vault)
        loginSteps(http, 200)
        http.steps += ScriptedHttp.Step("POST", "/setup/ws/1/accountLogin", 200, accountData)
        assertNull(client.signIn("test@example.invalid", "Synthetic-test-password!".toCharArray()))
        http.steps += ScriptedHttp.Step("POST", "/retrieveItemDetailsInFolders", 200,
            """[{"drivewsid":"FOLDER::com.apple.CloudDocs::root","status":"OK","items":[]}]""") { body, _ ->
            assertEquals(ICloudClient.ROOT, JSONArray(body!!).getJSONObject(0).getString("drivewsid"))
        }
        assertEquals(0, client.listFolder(ICloudClient.ROOT).items.size)
        assertTrue(http.requestedUrls.last().startsWith("https://p42-drivews.icloud.com/"))
        assertNotNull(vault.saved); assertTrue(http.steps.isEmpty())
    }
}
