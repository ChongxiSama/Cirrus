package us.chongxi.cirrus.api

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** dsInfo fields confirmed against the iCloud web bundle (2642Build23), 2026-11-30. */
class AccountProfileTest {
    @Test fun readsAppleIdAndFullName() {
        val profile = AccountParser.parse(
            JSONObject().put("appleId", "user@example.com").put("fullName", "Sample User")
                .put("firstName", "Sample").put("lastName", "User"),
            "user@example.com",
        )
        assertEquals("user@example.com", profile.appleId)
        assertEquals("Sample User", profile.fullName)
        assertEquals("user@example.com", profile.login)
    }

    @Test fun buildsFullNameFromPartsWhenNeeded() {
        val profile = AccountParser.parse(
            JSONObject().put("firstName", "Sample").put("lastName", "User"),
            "alias@example.com",
        )
        assertEquals("Sample User", profile.fullName)
        assertNull(profile.appleId)
    }

    @Test fun toleratesMissingFields() {
        val profile = AccountParser.parse(JSONObject(), "alias@example.com")
        assertNull(profile.appleId)
        assertNull(profile.fullName)
        assertEquals("alias@example.com", profile.login)
    }
}
