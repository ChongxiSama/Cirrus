package us.chongxi.cirrus.api

/** Metadata only. Never store queries, headers, bodies, account names or file names. */
internal class NativeDiagnostics {
    private val lines = ArrayDeque<String>()
    @Synchronized fun event(method: String, host: String, path: String, result: String) {
        val stage = if (path.contains("/download/by_id/")) {
            "download/by_id"
        } else {
            stages.filter { path.endsWith("/$it") }.maxByOrNull(String::length) ?: "content"
        }
        val time = java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.ROOT).format(java.util.Date())
        lines += "$time $method $host stage=$stage $result"
        while (lines.size > 150) lines.removeFirst()
    }
    @Synchronized fun snapshot() = lines.joinToString("\n")
    private companion object {
        val stages = listOf("authorize/signin", "signin/init", "signin/complete", "verify/phone/securitycode",
            "verify/trusteddevice/securitycode", "verify/phone", "2sv/trust", "accountLogin", "validate",
            "requestWebAccessState", "enableDeviceConsentForPCS", "requestPCS", "storageUsageInfo", "retrieveItemDetailsInFolders",
            "download/by_id", "upload/web", "update/documents", "bridge/connect", "bridge/prompt",
            "bridge/step/0", "bridge/step/2", "bridge/step/4", "bridge/step/6", "bridge/code/validate",
            "avatar")
    }
}
