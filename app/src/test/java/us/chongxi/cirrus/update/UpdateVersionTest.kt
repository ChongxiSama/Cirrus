package us.chongxi.cirrus.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateVersionTest {
    @Test
    fun parsesVersionTags() {
        assertEquals(listOf(0, 1, 1), parseVersion("v0.1.1"))
        assertEquals(listOf(0, 1, 0), parseVersion("0.1.0"))
        assertEquals(listOf(0, 1, 1), parseVersion("v0.1.1-beta1"))
        assertNull(parseVersion("v"))
        assertNull(parseVersion("1.x"))
    }

    @Test
    fun comparesVersions() {
        assertEquals(0, compareVersions(listOf(0, 1, 0), listOf(0, 1)))
        assertEquals(1, compareVersions(listOf(0, 1, 1), listOf(0, 1, 0)))
        assertEquals(1, compareVersions(listOf(1, 0), listOf(0, 9, 9)))
        assertEquals(-1, compareVersions(listOf(0, 0, 9), listOf(0, 1, 0)))
    }

    @Test
    fun parsesLatestRedirect() {
        val update = parseLatestLocation(
            "https://github.com/ChongxiSama/Cirrus/releases/tag/v0.1.1",
            "0.1.0",
        )
        assertNotNull(update)
        assertEquals("0.1.1", update!!.version)
        assertEquals("https://github.com/ChongxiSama/Cirrus/releases/tag/v0.1.1", update.url)
    }

    @Test
    fun resolvesRelativeRedirect() {
        val update = parseLatestLocation("/ChongxiSama/Cirrus/releases/tag/v0.1.1", "0.1.0")
        assertNotNull(update)
        assertEquals("0.1.1", update!!.version)
    }

    @Test
    fun ignoresNonTagRedirects() {
        assertNull(parseLatestLocation("https://github.com/ChongxiSama/Cirrus/releases", "0.1.0"))
        assertNull(parseLatestLocation("https://example.com/evil", "0.1.0"))
        assertNull(parseLatestLocation("https://github.com/ChongxiSama/Cirrus/releases/tag/v0.1.0", "0.1.0"))
    }
}
