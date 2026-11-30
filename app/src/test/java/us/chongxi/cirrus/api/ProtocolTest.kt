package us.chongxi.cirrus.api

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.URL

class ProtocolTest {
    @Test fun cookiesStayOnTheirOriginAndRespectPathBoundaries() {
        val cookies = AppleCookies()
        cookies.receive(URL("https://idmsa.apple.com/appleauth/auth/signin"), mapOf("Set-Cookie" to listOf("session=synthetic; Secure; HttpOnly; Path=/appleauth")))
        assertEquals("session=synthetic", cookies.header(URL("https://idmsa.apple.com/appleauth/auth")))
        assertEquals("", cookies.header(URL("https://idmsa.apple.com/appleauth-fake")))
        assertEquals("", cookies.header(URL("https://setup.icloud.com/appleauth")))
        assertEquals("", cookies.header(URL("https://evil.example/appleauth")))
        val restored = AppleCookies().apply { restore(cookies.snapshot()) }
        assertEquals("session=synthetic", restored.header(URL("https://idmsa.apple.com/appleauth/auth")))
    }
    @Test fun rejectsCrossDomainCookieInjectionAndHonorsDeletion() {
        val cookies = AppleCookies()
        cookies.receive(URL("https://www.icloud.com/"), mapOf("Set-Cookie" to listOf("bad=value; Domain=apple.com; Path=/", "suffix=value; Domain=.com; Path=/", "good=value; Domain=.icloud.com; Path=/")))
        assertEquals("good=value", cookies.header(URL("https://p163-docws.icloud.com/")))
        assertEquals("", cookies.header(URL("https://apple.com/")))
        cookies.receive(URL("https://www.icloud.com/"), mapOf("Set-Cookie" to listOf("good=; Domain=.icloud.com; Path=/; Max-Age=0")))
        assertEquals("", cookies.header(URL("https://www.icloud.com/")))
    }
    @Test fun dynamicServiceAndContentAddressesCannotLeakSessionToOtherHosts() {
        assertEquals("p123-docws.icloud.com", AppleHosts.requireAllowed("https://p123-docws.icloud.com:443").host)
        assertEquals("cws.icloud-content.com", AppleHosts.requireAllowed("https://cws.icloud-content.com/file", true).host)
        listOf("http://www.icloud.com/", "https://icloud.com.evil.example/", "https://evilicloud.com/",
            "https://www.icloud.com.cn/", "https://user@www.icloud.com/", "https://www.icloud.com:8080/").forEach { url ->
            try { AppleHosts.requireAllowed(url); fail("Accepted untrusted address: $url") } catch (_: AppleApiException) { }
        }
    }
    @Test fun parsesNativeFoldersAppLibrariesExtensionsAndPartialResults() {
        val folder = DriveParser.folder("""[{"drivewsid":"FOLDER::com.apple.CloudDocs::root","status":"OK","numberOfItems":4,"items":[
          {"drivewsid":"FILE::com.apple.CloudDocs::sample","name":"sample","extension":"txt","type":"FILE","size":85,"docwsid":"doc-id"},
          {"drivewsid":"FOLDER::com.apple.CloudDocs::folder","name":"Folder","type":"FOLDER"},
          {"drivewsid":"FOLDER::com.example.app::library","name":"Library","type":"APP_LIBRARY"}]}]""")
        assertEquals(3, folder.items.size)
        assertTrue(folder.items.first().folder)
        assertEquals("sample.txt", folder.items.last().name)
        assertEquals("doc-id", folder.items.last().documentId)
        assertEquals(85L, folder.items.last().size)
        assertFalse(folder.complete)
    }
    @Test(expected = AppleApiException::class) fun doesNotPresentMissingItemsAsAnEmptyFolder() {
        DriveParser.folder("""[{"drivewsid":"FOLDER::com.apple.CloudDocs::root","status":"OK"}]""")
    }
    @Test fun serviceOutagesAreNotReportedAsRejectedPasswords() {
        try { AppleResponse(503, "", emptyMap()).check(); fail("Expected error") }
        catch (e: AppleApiException) { assertEquals(503, e.status); assertTrue(e.message!!.contains("服务暂时不可用")) }
    }
    @Test fun diagnosticsNeverCaptureDynamicFilePaths() {
        val log = NativeDiagnostics()
        log.event("GET", "cvws.icloud-content.com", "/B/synthetic-secret/private-file.txt", "HTTP=200")
        assertFalse(log.snapshot().contains("synthetic-secret"))
        assertFalse(log.snapshot().contains("private-file"))
        log.event("POST", "idmsa.apple.com", "/appleauth/auth/signin/init", "HTTP=200")
        assertTrue(log.snapshot().contains("stage=signin/init"))
    }
}
