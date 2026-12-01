package us.chongxi.cirrus.api

import org.json.JSONObject

internal data class AccountDevice(val name: String, val model: String, val os: String, val backup: String)
internal enum class ArchiveService(val wire: String) { CONTACTS("CONTACTS"), CALENDARS("CALENDAR-REMINDERS") }
internal data class AccountArchive(val id: String, val date: String)
internal data class ArchiveListing(val busy: Boolean, val archives: List<AccountArchive>)

internal object AccountServices {
    fun devices(json: JSONObject): List<AccountDevice> {
        val rows = json.getJSONArray("devices")
        return List(rows.length()) { i ->
            val row = rows.getJSONObject(i)
            AccountDevice(row.getString("name"), row.optString("modelDisplayName").ifBlank { row.optString("model") },
                row.optString("osVersion"), row.optString("latestBackup").takeUnless { it == "null" }.orEmpty())
        }
    }

    fun busy(json: JSONObject): Boolean = when (json.getString("status")) {
        "BUSY" -> true
        "FREE" -> false
        else -> throw AppleApiException(0, "Unknown recovery status", ApiFailure.DATA)
    }

    fun archives(json: JSONObject): List<AccountArchive> {
        val rows = json.optJSONArray("archives") ?: return emptyList()
        return List(rows.length()) { i ->
            val row = rows.getJSONObject(i)
            AccountArchive(row.getString("archiveId"), row.getString("dateCreated"))
        }
    }
}
