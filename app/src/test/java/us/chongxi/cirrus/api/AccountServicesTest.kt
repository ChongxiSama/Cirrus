package us.chongxi.cirrus.api

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AccountServicesTest {
    @Test fun deviceWithoutBackupIsStillListed() {
        val devices = AccountServices.devices(JSONObject("""{"devices":[{"name":"A","model":"Tablet"},
            {"name":"B","modelDisplayName":"Phone","latestBackup":"2026-01-01T00:00:00Z"}]}"""))
        assertEquals(listOf("A","B"), devices.map { it.name })
        assertEquals("", devices.first().backup)
        assertEquals("2026-01-01T00:00:00Z", devices.last().backup)
    }

    @Test fun recoveryParsesDatesAndServerAvailability() {
        val data = JSONObject("""{"archives":[{"archiveId":"id","dateCreated":"date"}],"status":"BUSY"}""")
        assertEquals(listOf(AccountArchive("id", "date")), AccountServices.archives(data))
        assertTrue(AccountServices.busy(data))
        assertFalse(AccountServices.busy(JSONObject("""{"status":"FREE"}""")))
        assertTrue(AccountServices.archives(JSONObject()).isEmpty())
    }

    @Test(expected = AppleApiException::class) fun unknownRecoveryStatusMustNotEnableRestore() {
        AccountServices.busy(JSONObject("""{"status":"UNKNOWN"}"""))
    }
}
