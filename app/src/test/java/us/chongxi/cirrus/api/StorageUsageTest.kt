package us.chongxi.cirrus.api

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Shape confirmed in the iCloud web bundle (2642Build23); the parser must still fail closed. */
class StorageUsageTest {
    private fun response(): JSONObject = JSONObject()
        .put("storageUsageInfo", JSONObject()
            .put("usedStorageInBytes", 5_000_000_000L)
            .put("totalStorageInBytes", 50_000_000_000L)
            .put("compStorageInBytes", 48_000_000_000L)
            .put("commerceStorageInBytes", 2_000_000_000L))
        .put("storageUsageByMedia", JSONArray()
            .put(JSONObject().put("mediaKey", "docs").put("displayLabel", "Documents")
                .put("displayColor", "#FF9500").put("usageInBytes", 1_200_000_000L))
            .put(JSONObject().put("mediaKey", "photos").put("displayLabel", "Photos")
                .put("displayColor", "rgb(10, 132, 255)").put("usageInBytes", 3_500_000_000L))
            .put(JSONObject().put("mediaKey", "empty").put("displayLabel", "Empty").put("usageInBytes", 0L)))
        .put("quotaStatus", JSONObject()
            .put("overQuota", false).put("almost-full", true).put("paidQuota", true)
            .put("haveMaxQuotaTier", false))
        .put("familyStorageUsageInfo", JSONObject()
            .put("mediaKey", "family").put("displayLabel", "Family")
            .put("displayColor", "#FF6482").put("usageInBytes", 300_000_000L)
            .put("familyMembers", JSONArray()
                .put(JSONObject().put("fullName", "Alex").put("usageInBytes", 200_000_000L))
                .put(JSONObject().put("firstName", "Sam").put("lastName", "Lee").put("usageInBytes", 100_000_000L))))

    @Test fun parsesNestedUsageAndBreakdown() {
        val usage = StorageParser.parse(response())
        assertEquals(5_000_000_000L, usage?.used)
        assertEquals(50_000_000_000L, usage?.total)
        assertEquals(listOf("Photos", "Documents"), usage?.categories?.map { it.label })
        assertEquals("#FF9500", usage?.categories?.first { it.key == "docs" }?.color)
        assertEquals(true, usage?.almostFull)
        assertEquals(false, usage?.overQuota)
        assertEquals(true, usage?.paidQuota)
        assertEquals(false, usage?.maxTier)
        assertEquals("Family", usage?.familyLabel)
        assertEquals(300_000_000L, usage?.familyBytes)
        assertEquals("#FF6482", usage?.familyColor)
        assertEquals(listOf("Alex", "Sam Lee"), usage?.familyMembers?.map { it.name })
    }

    @Test fun acceptsOverQuotaAndKeepsFamilySeparate() {
        val data = JSONObject()
            .put("storageUsageInfo", JSONObject().put("usedStorageInBytes", 120L).put("totalStorageInBytes", 100L))
            .put("storageUsageByMedia", JSONArray()
                .put(JSONObject().put("mediaKey", "family").put("displayLabel", "Family").put("usageInBytes", 20L))
                .put(JSONObject().put("mediaKey", "docs").put("displayLabel", "Docs").put("usageInBytes", 100L)))
            .put("familyStorageUsageInfo", JSONObject()
                .put("displayLabel", "Family").put("usageInBytes", 20L))
        val usage = StorageParser.parse(data)
        assertEquals(120L, usage?.used)
        assertEquals(100L, usage?.total)
        assertEquals(true, usage?.overQuota)
        assertEquals(listOf("docs"), usage?.categories?.map { it.key })
        assertEquals(20L, usage?.familyBytes)
    }

    @Test fun usesMemberTotalWhenFamilyAggregateMissing() {
        val data = JSONObject()
            .put("storageUsageInfo", JSONObject().put("usedStorageInBytes", 50L).put("totalStorageInBytes", 100L))
            .put("familyStorageUsageInfo", JSONObject()
                .put("familyMembers", JSONArray()
                    .put(JSONObject().put("fullName", "Alex").put("usageInBytes", 30L))
                    .put(JSONObject().put("firstName", "Sam").put("usageInBytes", 10L))))
        val usage = StorageParser.parse(data)
        assertEquals(40L, usage?.familyBytes)
        assertEquals(40L, usage?.familyMembers?.sumOf { it.bytes })
    }

    @Test fun usesMediaKeyWhenLabelIsMissing() {
        val data = JSONObject()
            .put("storageUsageInfo", JSONObject().put("usedStorageInBytes", 10L).put("totalStorageInBytes", 20L))
            .put("storageUsageByMedia", JSONArray().put(JSONObject().put("mediaKey", "mail").put("usageInBytes", 3L)))
        val usage = StorageParser.parse(data)
        assertEquals("mail", usage?.categories?.first()?.label)
        assertEquals(false, usage?.almostFull)
        assertNull(usage?.familyBytes)
    }

    @Test fun acceptsNumericStrings() {
        val data = JSONObject().put("storageUsageInfo", JSONObject()
            .put("usedStorageInBytes", "1024").put("totalStorageInBytes", "2048"))
        val usage = StorageParser.parse(data)
        assertEquals(1024L, usage?.used)
        assertEquals(2048L, usage?.total)
    }

    @Test fun hidesUnexpectedShapesInsteadOfGuessing() {
        assertNull(StorageParser.parse(JSONObject().put("usedStorage", 100L)))
        assertNull(StorageParser.parse(JSONObject().put("storageUsageInfo", JSONObject().put("usedStorageInBytes", 100L))))
        assertNull(StorageParser.parse(JSONObject().put("storageUsageInfo", JSONObject()
            .put("usedStorageInBytes", -1L).put("totalStorageInBytes", 100L))))
        assertNull(StorageParser.parse(JSONObject().put("storageUsageInfo", JSONObject()
            .put("usedStorageInBytes", 10L).put("totalStorageInBytes", 0L))))
    }
}
