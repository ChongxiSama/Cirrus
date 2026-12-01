package us.chongxi.cirrus.api

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import us.chongxi.cirrus.auth.AppleSrp
import us.chongxi.cirrus.auth.SessionVault
import us.chongxi.cirrus.auth.SessionStore
import us.chongxi.cirrus.auth.BridgeBoot
import us.chongxi.cirrus.auth.TrustedDeviceBridge
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.util.Base64
import java.util.UUID

internal data class TrustedPhone(val id: Int, val label: String)
internal data class AuthChallenge(val phones: List<TrustedPhone>, val securityKeyRequired: Boolean, val hasTrustedDevices: Boolean = false)
internal data class DriveItem(val id: String, val name: String, val folder: Boolean, val size: Long?,
    val documentId: String, val zone: String, val etag: String? = null, val modifiedAt: Long? = null,
    val extension: String? = null, val shareId: String? = null)
internal data class DriveFolder(val id: String, val items: List<DriveItem>, val complete: Boolean,
    val documentId: String?, val zone: String, val expectedCount: Long? = null)
/** A paged read of one of the Drive web lists (`favorites`, `recentDocs`, `sharedByMe`, `sharedToMe`). */
internal data class DriveListPage(val items: List<DriveItem>, val nextPage: String?)
internal enum class DriveListKind(val path: String, val limit: Int) {
    FAVORITES("favorites", 10),
    RECENT("recentDocs", 50),
    SHARED_BY_ME("sharedByMe", 50),
    SHARED_WITH_ME("sharedToMe", 50),
}
internal data class StorageCategory(val key: String, val label: String, val bytes: Long, val color: String? = null)
internal data class FamilyMember(val name: String, val bytes: Long, val dsid: String? = null)
internal data class FamilyMemberProfile(
    val dsid: String,
    val name: String,
    val appleId: String? = null,
    val isOrganizer: Boolean = false,
    val ageGroup: String? = null,
    val photoBytes: ByteArray? = null,
)
internal data class FamilyInfo(
    val isMember: Boolean,
    val members: List<FamilyMemberProfile> = emptyList(),
    val pendingInvitations: Int = 0,
)
internal enum class StoragePlanSource { PURCHASED, APPLE_ONE, FAMILY_SHARED, COMPED, MANAGED, UNKNOWN }
internal data class SubscriptionFeature(
    val key: String,
    val canUse: Boolean,
    val limit: Long? = null,
    val limitUnits: String? = null,
)
internal data class IcloudPlanInfo(
    val source: StoragePlanSource = StoragePlanSource.UNKNOWN,
    val features: List<SubscriptionFeature> = emptyList(),
    val price: String? = null,
    val renewalPeriod: String? = null,
)
internal data class StorageUsage(
    val used: Long,
    val total: Long,
    val categories: List<StorageCategory> = emptyList(),
    val almostFull: Boolean = false,
    val overQuota: Boolean = false,
    val paidQuota: Boolean = false,
    val maxTier: Boolean = false,
    val familyLabel: String? = null,
    val familyBytes: Long? = null,
    val familyColor: String? = null,
    val familyMembers: List<FamilyMember> = emptyList(),
)
internal data class AccountProfile(val login: String, val appleId: String?, val fullName: String?)

/** dsInfo fields confirmed against the iCloud web bundle (2642Build23), 2026-11-30. */
internal object AccountParser {
    fun parse(info: JSONObject, login: String): AccountProfile {
        val appleId = info.optString("appleId").takeIf(String::isNotBlank)
        val fullName = info.optString("fullName").takeIf(String::isNotBlank)
            ?: listOfNotNull(
                info.optString("firstName").takeIf(String::isNotBlank),
                info.optString("lastName").takeIf(String::isNotBlank),
            ).joinToString(" ").takeIf(String::isNotBlank)
        return AccountProfile(login, appleId, fullName)
    }
}

/**
 * Reader for `setup/ws/1/storageUsageInfo`. Shape confirmed in the iCloud web bundle
 * (2642Build23, 2026-11-30): `{ storageUsageInfo: { usedStorageInBytes, totalStorageInBytes, ... },
 * storageUsageByMedia: [{ mediaKey, displayLabel, displayColor, usageInBytes }], quotaStatus: { ... },
 * familyStorageUsageInfo?: { displayLabel, usageInBytes, familyMembers: [...] } }`. Over-quota is a
 * valid state (used can exceed total), so only negative or non-positive values are rejected.
 */
internal object StorageParser {
    fun parse(data: JSONObject): StorageUsage? {
        val info = data.optJSONObject("storageUsageInfo") ?: return null
        val used = info.long("usedStorageInBytes") ?: return null
        val total = info.long("totalStorageInBytes") ?: return null
        if (used < 0 || total <= 0) return null
        val media = data.optJSONArray("storageUsageByMedia")
        val parsed = if (media == null) emptyList() else (0 until media.length()).mapNotNull { index ->
            val entry = media.optJSONObject(index) ?: return@mapNotNull null
            val bytes = entry.long("usageInBytes")?.takeIf { it > 0 } ?: return@mapNotNull null
            val key = entry.optString("mediaKey")
            StorageCategory(
                key = key,
                label = entry.optString("displayLabel").ifBlank { key },
                bytes = bytes,
                color = entry.cleanString("displayColor"),
            )
        }
        val familyMedia = parsed.firstOrNull { it.key == "family" }
        val categories = parsed.filter { it.key != "family" }.sortedByDescending { it.bytes }
        val family = data.optJSONObject("familyStorageUsageInfo")
        val members = family?.optJSONArray("familyMembers")?.let { array ->
            (0 until array.length()).mapNotNull { index ->
                val entry = array.optJSONObject(index) ?: return@mapNotNull null
                val bytes = entry.long("usageInBytes")?.takeIf { it > 0 } ?: return@mapNotNull null
                val name = entry.cleanString("fullName")
                    ?: listOfNotNull(entry.cleanString("firstName"), entry.cleanString("lastName"))
                        .joinToString(" ").takeIf(String::isNotBlank)
                    ?: entry.cleanString("appleId")
                    ?: ""
                val memberDsid = entry.cleanString("dsid") ?: entry.cleanString("memberId")
                FamilyMember(name, bytes, memberDsid)
            }.sortedByDescending { it.bytes }
        } ?: emptyList()
        val quota = data.optJSONObject("quotaStatus")
        val familyBytes = family?.long("usageInBytes")?.takeIf { it > 0 }
            ?: members.sumOf { it.bytes }.takeIf { it > 0 }
            ?: familyMedia?.bytes
        return StorageUsage(
            used = used,
            total = total,
            categories = categories,
            almostFull = quota?.optBoolean("almost-full") == true,
            overQuota = quota?.optBoolean("overQuota") == true || used > total,
            paidQuota = quota?.optBoolean("paidQuota") == true,
            maxTier = quota?.optBoolean("haveMaxQuotaTier") == true,
            familyLabel = family?.cleanString("displayLabel") ?: familyMedia?.label,
            familyBytes = familyBytes,
            familyColor = family?.cleanString("displayColor") ?: familyMedia?.color,
            familyMembers = members,
        )
    }

    private fun JSONObject.long(key: String): Long? =
        if (!has(key) || isNull(key)) null else runCatching { getLong(key) }.getOrNull()

    private fun JSONObject.cleanString(key: String): String? =
        optString(key).takeIf { it.isNotBlank() && it != "null" }
}

internal object DriveParser {
    internal val ITEM_ORDER: Comparator<DriveItem> =
        compareByDescending<DriveItem> { it.folder }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }

    fun folder(json: String, shareId: String? = null): DriveFolder {
        val array = JSONArray(json)
        if (array.length() == 0) throw AppleApiException(0, "Apple 未返回文件夹数据", ApiFailure.FOLDER_DATA)
        val data = array.getJSONObject(0)
        val status = data.optString("status")
        if (status.isNotEmpty() && status !in listOf("OK", "SUCCESS", "MORE_AVAILABLE"))
            throw AppleApiException(0, "文件夹暂时无法读取（$status）", ApiFailure.FOLDER_STATUS, listOf(status))
        val items = data.optJSONArray("items")
            ?: throw AppleApiException(0, "Apple 未返回目录列表，可能需要批准数据访问", ApiFailure.FOLDER_DATA)
        val expected = if (data.has("numberOfItems") && !data.isNull("numberOfItems")) data.optLong("numberOfItems") else null
        return DriveFolder(data.getString("drivewsid"), (0 until items.length()).map { i ->
            item(items.getJSONObject(i), shareId)
        }.sortedWith(ITEM_ORDER),
            !data.optBoolean("partialData", false) && status != "MORE_AVAILABLE" &&
                (expected == null || expected <= items.length()),
            data.optString("docwsid").takeIf(String::isNotBlank)
                ?: "root".takeIf { data.getString("drivewsid") == ICloudClient.ROOT },
            data.optString("zone").ifBlank { data.getString("drivewsid").split("::").getOrNull(1) ?: "com.apple.CloudDocs" },
            expected)
    }

    private val FOLDER_TYPES = listOf("FOLDER", "APP_LIBRARY", "SHARED_FOLDER", "FOLDER_IN_SHARED_FOLDER")

    private fun item(item: JSONObject, inheritedShareId: String? = null): DriveItem {
        val id = item.getString("drivewsid")
        val ext = item.optString("extension")
        val name = item.optString("name").ifBlank { "—" }
        return DriveItem(id, if (ext.isNotBlank() && !name.endsWith(".$ext")) "$name.$ext" else name,
            item.optString("type") in FOLDER_TYPES,
            if (item.has("size") && !item.isNull("size")) item.optLong("size") else null,
            item.optString("docwsid").ifBlank { id.substringAfterLast("::") },
            item.optString("zone").ifBlank { id.split("::").getOrNull(1) ?: "com.apple.CloudDocs" },
            item.optString("etag").takeIf { !item.isNull("etag") && it.isNotBlank() },
            dateMillis(item, "dateModified") ?: dateMillis(item, "dateChanged"),
            ext.takeIf(String::isNotBlank), item.optJSONObject("shareID")?.toString() ?: inheritedShareId)
    }

    /**
     * Recently Deleted. Apple's navigator addresses the trash as the pseudo folder id
     * `TRASH_ROOT` on the drivews backend, or as the folder id `trash` on the docws enumerate
     * backend. Both return the folder shape; an empty trash legitimately has no `items` key.
     */
    fun trash(json: String): DriveFolder {
        val data = if (json.trimStart().startsWith("[")) {
            val array = JSONArray(json)
            if (array.length() == 0) throw AppleApiException(0, "Apple 未返回最近删除数据", ApiFailure.FOLDER_DATA)
            array.getJSONObject(0)
        } else JSONObject(json)
        val status = data.optString("status")
        if (status.isNotEmpty() && status !in listOf("OK", "SUCCESS", "MORE_AVAILABLE"))
            throw AppleApiException(0, "最近删除暂时无法读取（$status）", ApiFailure.FOLDER_STATUS, listOf(status))
        val items = data.optJSONArray("items") ?: data.optJSONArray("drive_item") ?: JSONArray()
        val parsed = (0 until items.length()).mapNotNull { index ->
            items.optJSONObject(index)?.takeIf { it.optString("drivewsid").isNotBlank() }?.let(::item)
        }.sortedByDescending { it.modifiedAt ?: 0L }
        return DriveFolder(ICloudClient.TRASH_ROOT, parsed, true, null, "com.apple.CloudDocs")
    }

    /**
     * `GET /v1/enumerate/{files|folders}/{folderId}?limit=…&unified_format=true` returns
     * `{ drive_item: [...] }`. Apple exposes no continuation cursor for folder content, so this is
     * only useful as a second, larger-limit source when the primary listing is marked partial.
     */
    fun unifiedItems(json: String, foldersEndpoint: Boolean): List<DriveItem> {
        val array = JSONObject(json).optJSONArray("drive_item") ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let { unifiedItem(it, foldersEndpoint) }
        }
    }

    /**
     * The paginated list shape used by favorites, recentDocs and the two sharing lists:
     * `{documents: [...], continuationMarker?, status}` (`DocwsPaginatedDocumentsResponse`).
     * Shared entries may omit `drivewsid`, so it is rebuilt from type/zone/docwsid.
     */
    fun documents(json: String): DriveListPage {
        val root = JSONObject(json)
        val array = root.optJSONArray("documents") ?: return DriveListPage(emptyList(), null)
        val items = (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let { unifiedItem(it, foldersEndpoint = false) }
        }
        val marker = root.optString("continuationMarker").takeIf { it.isNotBlank() && it != "null" }
        return DriveListPage(items, marker)
    }

    private fun unifiedItem(entry: JSONObject, foldersEndpoint: Boolean): DriveItem? {
        val type = entry.optString("type").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        val ext = entry.optString("extension").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        val name = entry.optString("name").ifBlank { "—" }
        val zone = entry.optString("zone").takeIf { it.isNotBlank() && it != "null" }
            ?: entry.optJSONObject("shareID")?.optJSONObject("zoneID")?.optString("zoneName").orEmpty()
                .takeIf(String::isNotBlank)
            ?: "com.apple.CloudDocs"
        val documentId = entry.optString("docwsid").takeIf { it.isNotBlank() && it != "null" }
            ?: entry.optString("item_id").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        val id = entry.optString("drivewsid").takeIf { it.isNotBlank() && it != "null" }
            ?: if (type.isBlank() || documentId.isBlank()) return null else "$type::$zone::$documentId"
        return DriveItem(
            id = id,
            name = if (ext.isNotBlank() && !name.endsWith(".$ext")) "$name.$ext" else name,
            folder = foldersEndpoint || type in FOLDER_TYPES,
            size = if (entry.has("size") && !entry.isNull("size")) entry.optLong("size") else null,
            documentId = documentId.ifBlank { id.substringAfterLast("::") },
            zone = zone,
            etag = entry.optString("etag").takeIf { !entry.isNull("etag") && it.isNotBlank() && it != "null" },
            modifiedAt = dateMillis(entry, "dateModified") ?: dateMillis(entry, "dateChanged"),
            extension = ext.takeIf(String::isNotBlank),
            shareId = entry.optJSONObject("shareID")?.toString(),
        )
    }

    /** Deduplicates by drivewsid and docwsid, keeps folders first, and completes when the count
     *  reported by the primary listing is reached. */
    fun merge(primary: DriveFolder, extra: List<DriveItem>): DriveFolder {
        val ids = HashSet<String>()
        val documents = HashSet<String>()
        val merged = ArrayList<DriveItem>(primary.items.size + extra.size)
        for (item in primary.items + extra) {
            if (!ids.add(item.id)) continue
            if (item.documentId.isNotBlank() && !documents.add(item.documentId)) continue
            merged += item
        }
        merged.sortWith(ITEM_ORDER)
        val complete = primary.complete || (primary.expectedCount?.let { merged.size >= it } == true)
        return primary.copy(items = merged, complete = complete)
    }

    private fun dateMillis(item: JSONObject, key: String): Long? {
        if (!item.has(key) || item.isNull(key)) return null
        return when (val value = item.opt(key)) {
            is Number -> value.toLong()
            is String -> runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()
            else -> null
        }
    }
}

/**
 * A display name safe to use as an upload name: no path separators, no control characters, and a
 * length Apple accepts. Shared-file providers are untrusted input.
 */
internal fun sanitizedUploadName(raw: String?, fallback: String = "上传文件"): String {
    val value = raw?.substringAfterLast('/')?.substringAfterLast('\\')
        ?.replace(Regex("[\\u0000-\\u001f\\u007f]"), "")
        ?.trim()
        ?.take(255)
    return value?.takeIf(String::isNotBlank) ?: fallback
}

/** Native iCloud protocol client. All blocking I/O runs on Dispatchers.IO. */
internal class ICloudClient(private val context: Context?, private val http: AppleHttp, private val vault: SessionStore) {
    constructor(context: Context) : this(context.applicationContext, AppleHttp(), SessionVault(context.applicationContext))
    private var clientId = UUID.randomUUID().toString()
    private var services = JSONObject()
    private var dsid: String? = null
    private var account = ""
    private var appleId: String? = null
    private var fullName: String? = null
    private var phone: TrustedPhone? = null
    private var sms = false
    private var mfaBoot: BridgeBoot? = null
    private var deviceBridge: TrustedDeviceBridge? = null
    var secondFactorAccepted = false; private set
    val devicePromptReady: Boolean get() = deviceBridge?.ready == true
    /** The signed-in Apple account. Blank until a session exists; never persisted anywhere else. */
    val accountName: String get() = account
    val accountProfile: AccountProfile? get() = account.takeIf(String::isNotBlank)?.let { AccountProfile(it, appleId, fullName) }
    @Volatile private var driveGrantedAt = 0L
    @Volatile private var photosGrantedAt = 0L
    private val folderMeta = java.util.concurrent.ConcurrentHashMap<String, Pair<String, String>>()
    private val recovery = Mutex()
    private val bootstrap = Mutex()
    @Volatile private var servicesLoaded = false
    private var savedCookies = -1L
    val hasSession: Boolean get() = account.isNotBlank()

    init {
        this.context?.cacheDir?.listFiles()?.filter { it.name.startsWith("cirrus-upload-") && it.name.endsWith(".tmp") }?.forEach { it.delete() }
        this.context?.let { ctx -> http.networkState = { networkSummary(ctx) } }
    }

    /** Coarse network description for diagnostics only; never used to block or alter requests. */
    private fun networkSummary(context: Context): String = runCatching {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return@runCatching "unknown"
        val network = manager.activeNetwork ?: return@runCatching "none"
        val capabilities = manager.getNetworkCapabilities(network) ?: return@runCatching "none"
        val link = manager.getLinkProperties(network)
        buildList {
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) add("internet")
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) add("validated")
            when {
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> add("vpn")
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> add("wifi")
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> add("cellular")
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> add("ethernet")
                else -> add("other")
            }
            link?.let { properties ->
                val servers = properties.dnsServers.mapNotNull { it.hostAddress }.filter(String::isNotBlank)
                add("dns=" + servers.joinToString(",").ifEmpty { "none" })
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    properties.privateDnsServerName?.let { add("privateDns=$it") }
                }
            }
        }.joinToString("+")
    }.getOrDefault("unknown")

    private fun params(): Map<String, String> = buildMap {
        put("clientBuildNumber", "2642Build23"); put("clientMasteringNumber", "2642Build23"); put("clientId", clientId)
        dsid?.let { put("dsid", it) }
    }
    private fun setup(path: String) = AppleHttp.query("$SETUP/$path", params())
    private fun authHeaders(): Map<String, String> = buildMap {
        put("Accept", "application/json, text/javascript"); put("Content-Type", "application/json")
        put("Referer", "https://idmsa.apple.com/")
        put("X-Apple-OAuth-Client-Id", WIDGET); put("X-Apple-Widget-Key", WIDGET)
        put("X-Apple-OAuth-Client-Type", "firstPartyAuth"); put("X-Apple-OAuth-Redirect-URI", "https://www.icloud.com")
        put("X-Apple-OAuth-Require-Grant-Code", "true"); put("X-Apple-OAuth-Response-Mode", "web_message")
        put("X-Apple-OAuth-Response-Type", "code"); put("X-Apple-OAuth-State", clientId); put("X-Apple-Frame-Id", clientId)
        put("X-Apple-FD-Client-Info", JSONObject().put("U", AppleHttp.USER_AGENT).put("L", "en-US").put("Z", "GMT+00:00").put("V", "1.1").put("F", "").toString())
        listOf("scnt", "X-Apple-ID-Session-Id", "X-Apple-Auth-Attributes").forEach { header -> http.authState[header]?.let { put(header, it) } }
    }
    private fun auth(path: String, method: String = "GET", body: JSONObject? = null): AppleResponse =
        http.request("$AUTH$path", method, body?.toString(), authHeaders())

    suspend fun restore(): Boolean = withContext(Dispatchers.IO) {
        val saved = vault.load() ?: return@withContext false
        val data = JSONObject(saved)
        clientId = data.getString("clientId"); account = data.optString("account")
        appleId = data.optString("appleId").takeIf(String::isNotBlank)
        fullName = data.optString("fullName").takeIf(String::isNotBlank)
        http.cookies.restore(data.getJSONArray("cookies"))
        val headers = data.getJSONObject("auth")
        headers.keys().forEach { key -> if (key in AppleHttp.AUTH_HEADERS) http.authState[key] = headers.getString(key) }
        val result = http.request(setup("validate"), "POST", "null")
        if (result.status in listOf(401, 421)) {
            if (http.authState["X-Apple-Session-Token"] != null) {
                try {
                    accountLogin()
                    return@withContext true
                } catch (e: AppleApiException) {
                    if (e.status !in listOf(401, 409, 421)) throw e
                }
            }
            clear(); return@withContext false
        }
        result.check()
        acceptAccount(result.json())
        save()
        true
    }

    suspend fun signIn(username: String, password: CharArray): AuthChallenge? = withContext(Dispatchers.IO) {
        val bytes = String(password).toByteArray(Charsets.UTF_8)
        val passwordHash = try { AppleSrp.hash(bytes) } finally { bytes.fill(0); password.fill('\u0000') }
        try {
            clear()
            account = username.trim(); clientId = UUID.randomUUID().toString(); sms = false; phone = null
            val authorize = AppleHttp.query("$AUTH/authorize/signin", mapOf("frame_id" to clientId, "skVersion" to "7",
                "iframeid" to clientId, "client_id" to WIDGET, "response_type" to "code", "redirect_uri" to "https://www.icloud.com",
                "response_mode" to "web_message", "state" to clientId, "authVersion" to "latest"))
            http.request(authorize, headers = authHeaders() + ("Accept" to "text/html"), followRedirects = true).check()
            val srp = try { AppleSrp(account, passwordHash) } catch (e: Exception) {
                throw AppleApiException(0, e.message ?: "Apple 登录协议不受支持", ApiFailure.SRP)
            }
            val init = auth("/signin/init", "POST", JSONObject().put("a", b64(srp.publicKey)).put("accountName", account)
                .put("protocols", JSONArray(listOf("s2k", "s2k_fo"))))
            checkCredentials(init)
            val challenge = init.json()
            val proof = try {
                srp.proof(unb64(challenge.getString("salt")), unb64(challenge.getString("b")),
                    challenge.getInt("iteration"), challenge.getString("protocol"))
            } catch (e: Exception) {
                throw AppleApiException(0, e.message ?: "Apple 登录协议不受支持", ApiFailure.SRP)
            }
            val complete = auth("/signin/complete?isRememberMeEnabled=true", "POST", JSONObject().put("accountName", account)
                .put("c", challenge.getString("c")).put("m1", b64(proof.m1)).put("m2", b64(proof.m2))
                .put("rememberMe", true).put("trustTokens", JSONArray()))
            if (complete.status == 409) {
                val html = http.request(AUTH, headers = authHeaders() + ("Accept" to "text/html"))
                if (html.status != 409) html.check()
                val bootOptions = runCatching { BridgeBoot.options(html.text) }.getOrNull()
                mfaBoot = bootOptions?.let(BridgeBoot::from)
                val options = auth("")
                if (options.status != 409) options.check()
                val json = BridgeBoot.options(options.text)
                val jsonBoot = BridgeBoot.from(json)
                if (mfaBoot?.supported != true && jsonBoot.supported) mfaBoot = jsonBoot
                return@withContext parseChallenge(json)
            }
            checkCredentials(complete)
            accountLogin()
            null
        } finally { passwordHash.fill(0) }
    }

    private fun checkCredentials(response: AppleResponse) {
        if (response.status == 401) throw AppleApiException(
            401, "Apple 未接受账号或密码，请检查后重试；需使用 Apple 账户密码", ApiFailure.BAD_CREDENTIALS,
        )
        response.check()
    }
    private fun parseChallenge(data: JSONObject): AuthChallenge {
        val direct = data.optJSONObject("direct") ?: data
        val two = direct.optJSONObject("twoSV") ?: direct
        val verification = two.optJSONObject("phoneNumberVerification")
            ?: mfaBoot?.data?.optJSONObject("phoneNumberVerification") ?: JSONObject()
        val array = two.optJSONArray("trustedPhoneNumbers") ?: verification.optJSONArray("trustedPhoneNumbers") ?: JSONArray().apply {
            (two.optJSONObject("trustedPhoneNumber") ?: verification.optJSONObject("trustedPhoneNumber"))?.let(::put)
        }
        val phones = (0 until array.length()).map { i -> array.getJSONObject(i).let {
            TrustedPhone(it.getInt("id"), it.optString("obfuscatedNumber"))
        } }
        return AuthChallenge(phones, two.optJSONObject("fsaChallenge") != null || two.optBoolean("fsaChallenge") ||
            two.optJSONArray("keyNames")?.length()?.let { it > 0 } == true, mfaBoot?.let { it.hasDevices || it.supported } == true)
    }
    suspend fun requestDeviceCode() = withContext(Dispatchers.IO) {
        deviceBridge?.close(); deviceBridge = null; sms = false; secondFactorAccepted = false
        val boot = mfaBoot ?: throw AppleApiException(0, "Apple 未提供设备验证初始化信息，请选择短信验证", ApiFailure.DEVICE_SETUP)
        http.diagnostics.event("NATIVE", "idmsa.apple.com", "/bridge/prompt", "boot devices=${boot.hasDevices} supported=${boot.supported}")
        val bridge = TrustedDeviceBridge(boot, http, ::authHeaders)
        try { bridge.start(); deviceBridge = bridge }
        catch (e: Exception) {
            bridge.close()
            when (e) {
                is AppleApiException -> throw e
                is AppleDnsException -> throw e
                is java.net.SocketTimeoutException ->
                    throw AppleApiException(0, "等待 Apple 设备验证请求响应超时，请重新发送或选择短信验证", ApiFailure.DEVICE_TIMEOUT)
                else -> throw AppleApiException(0, "Apple 设备验证请求未能建立，请重新发送或选择短信验证", ApiFailure.DEVICE_UNAVAILABLE)
            }
        }
    }
    suspend fun sendSms(number: TrustedPhone) = withContext(Dispatchers.IO) {
        deviceBridge?.close(); deviceBridge = null; sms = false; secondFactorAccepted = false
        auth("/verify/phone", "PUT", JSONObject().put("phoneNumber", JSONObject().put("id", number.id)).put("mode", "sms")).check()
        phone = number; sms = true
    }
    suspend fun verifyCode(code: String, onAccepted: () -> Unit = {}) = withContext(Dispatchers.IO) {
        if (!secondFactorAccepted) {
        if (code.length != 6 || !code.all(Char::isDigit)) {
            throw AppleApiException(0, "请输入 6 位验证码", ApiFailure.CODE_FORMAT)
        }
        if (!sms) {
            val bridge = deviceBridge
                ?: throw AppleApiException(0, "请先向 Apple 设备发送验证请求，或选择短信验证", ApiFailure.DEVICE_UNAVAILABLE)
            try {
                bridge.verify(code)
            } catch (e: IllegalStateException) {
                throw AppleApiException(0, e.message ?: "设备验证连接已关闭，请重新发送请求", ApiFailure.DEVICE_CLOSED)
            } catch (e: IllegalArgumentException) {
                throw AppleApiException(0, e.message ?: "Apple 推送数据格式不受支持", ApiFailure.DEVICE_CLOSED)
            } finally { deviceBridge = null }
        } else {
        val body = JSONObject().put("securityCode", JSONObject().put("code", code))
        if (sms) body.put("phoneNumber", JSONObject().put("id", requireNotNull(phone).id)).put("mode", "sms")
        val result = auth(if (sms) "/verify/phone/securitycode" else "/verify/trusteddevice/securitycode", "POST", body)
        if (result.status !in 200..299 && !(result.status == 409 && result.json().optJSONObject("securityCode")?.optBoolean("valid") == true)) {
            if (result.status in listOf(400, 401))
                throw AppleApiException(result.status, "验证码未被接受，请检查验证码或重新获取", ApiFailure.CODE_INVALID, listOf(result.status))
            result.check()
        }
        }
        secondFactorAccepted = true
        }
        onAccepted()
        auth("/2sv/trust").check()
        accountLogin()
    }
    @Synchronized
    private fun accountLogin() {
        val token = http.authState["X-Apple-Session-Token"]
            ?: throw AppleApiException(0, "Apple 未返回登录会话，无法继续", ApiFailure.SESSION)
        val body = JSONObject().put("dsWebAuthToken", token).put("extended_login", true)
            .put("trustToken", http.authState["X-Apple-TwoSV-Trust-Token"].orEmpty())
        http.authState["X-Apple-ID-Account-Country"]?.let { body.put("accountCountryCode", it) }
        val response = http.request(setup("accountLogin"), "POST", body.toString(), mapOf("Content-Type" to "application/json"))
        response.check(); acceptAccount(response.json()); save(force = true)
    }
    private fun acceptAccount(data: JSONObject) {
        if (data.optBoolean("hsaChallengeRequired") ||
            (data.optJSONObject("dsInfo")?.optInt("hsaVersion") == 2 && !data.optBoolean("hsaTrustedBrowser")))
            throw AppleApiException(409, "Apple 会话仍需要双重认证，请重新登录", ApiFailure.MFA)
        val info = data.getJSONObject("dsInfo")
        dsid = info.get("dsid").toString()
        AccountParser.parse(info, account).also {
            // A sparse validate response must not erase a profile restored from the vault.
            appleId = it.appleId ?: appleId
            fullName = it.fullName ?: fullName
        }
        services = data.getJSONObject("webservices")
        service("drivews"); service("docws")
        servicesLoaded = true
    }
    private fun service(name: String): String = services.optJSONObject(name)?.optString("url")?.takeIf(String::isNotBlank)
        ?.trimEnd('/')?.also { AppleHosts.requireAllowed(it) }
        ?: throw AppleApiException(0, "账户未提供 iCloud Drive 服务，请检查账户设置", ApiFailure.DRIVE_ACCESS)
    @Synchronized
    private fun save(force: Boolean = false) {
        if (!force && http.cookies.version == savedCookies) return
        savedCookies = http.cookies.version
        vault.save(JSONObject().put("clientId", clientId).put("account", account).put("appleId", appleId).put("fullName", fullName)
            .put("auth", JSONObject(http.authState.toMap())).put("cookies", http.cookies.snapshot()).toString())
    }
    private fun clear() {
        deviceBridge?.close(); deviceBridge = null; mfaBoot = null; sms = false; phone = null; secondFactorAccepted = false
        vault.clear(); http.cookies.clear(); http.authState.clear(); dsid = null; services = JSONObject(); driveGrantedAt = 0; photosGrantedAt = 0
        appleId = null; fullName = null; account = ""; folderMeta.clear(); savedCookies = -1L; servicesLoaded = false
        // Remove the retired prototype's cookies without loading a WebView provider.
        context?.let { File(it.dataDir, "app_webview").deleteRecursively() }
    }
    suspend fun signOut() = withContext(Dispatchers.IO) { clear() }

    suspend fun requestDriveAccess(notice: (DriveNotice) -> Unit = {}) = requestAccess("iclouddrive", notice)

    private suspend fun requestAccess(app: String, notice: (DriveNotice) -> Unit = {}) = withContext(Dispatchers.IO) {
        val grantedAt = if (app == "photos") photosGrantedAt else driveGrantedAt
        fun granted() {
            val now = System.currentTimeMillis()
            if (app == "photos") photosGrantedAt = now else driveGrantedAt = now
        }
        if (grantedAt > 0 && System.currentTimeMillis() - grantedAt < 6 * 60 * 60 * 1000L) return@withContext
        fun webState(): JSONObject {
            var result = http.request(setup("requestWebAccessState"), "POST")
            if (result.status in listOf(401, 421)) {
                // Refresh only with the already trusted token; never replay the password or OTP.
                accountLogin()
                result = http.request(setup("requestWebAccessState"), "POST")
            }
            if (result.status == 421) throw AppleApiException(421,
                "Apple 账户验证已完成，但 iCloud 数据会话尚未建立。请复制诊断信息，无需重复验证设备验证码。",
                ApiFailure.DRIVE_ACCESS)
            result.check()
            return result.json()
        }
        var state = webState()
        if (!state.optBoolean("isICDRSDisabled")) { granted(); return@withContext }
        if (!state.optBoolean("isDeviceConsentedForPCS", true)) {
            http.request(setup("enableDeviceConsentForPCS"), "POST").check()
            notice(DriveNotice.APPROVE_ON_DEVICE)
            var attempts = 0
            while (!state.optBoolean("isDeviceConsentedForPCS", true) && attempts++ < 20) { delay(3_000); state = webState() }
            if (!state.optBoolean("isDeviceConsentedForPCS", true))
                throw AppleApiException(0, "等待 Apple 设备批准超时，可点击刷新重试", ApiFailure.DRIVE_TIMEOUT)
        }
        repeat(20) { attempt ->
            val response = http.request(setup("requestPCS"), "POST", JSONObject().put("appName", app).put("derivedFromUserAction", attempt == 0).toString())
            response.check()
            val body = response.json()
            if (body.optString("status") == "success") { granted(); save(force = true); return@withContext }
            if (body.optString("message") !in listOf("Requested the device to upload cookies.", "Cookies not available yet on server."))
                throw AppleApiException(0, "Apple 尚未允许访问 iCloud 数据，请检查设备上的授权提示", ApiFailure.DRIVE_ACCESS)
            notice(DriveNotice.WAITING_AUTHORIZATION); delay(3_000)
        }
        throw AppleApiException(0, "等待 Apple 数据授权超时，可点击刷新重试", ApiFailure.DRIVE_TIMEOUT)
    }

    private suspend fun photosQuery(body: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        withSession {
            requestAccess("photos")
            val base = service("ckdatabasews") + "/database/1/com.apple.photos.cloud/production/private/records/query"
            val url = AppleHttp.query(base, params() + mapOf("remapEnums" to "true", "getCurrentSyncToken" to "true"))
            val response = http.request(url, "POST", body.toString(), mapOf("Content-Type" to "text/plain"))
            if (response.status in listOf(403, 423, 424)) photosGrantedAt = 0
            response.check()
            response.json()
        }
    }

    val photos = PhotosClient(::photosQuery)

    suspend fun photoThumbnail(url: String): ByteArray? = withContext(Dispatchers.IO) {
        http.image(url, maxBytes = 2L * 1024 * 1024)
    }

    suspend fun listFolder(
        id: String,
        shareId: String? = null,
        onPartial: suspend (DriveFolder) -> Unit = {},
    ): DriveFolder = withContext(Dispatchers.IO) {
        withSession {
            val request = JSONObject().put("drivewsid", id).put("partialData", false)
            if (shareId != null) request.put("shareID", JSONObject(shareId))
            else request.put("includeHierarchy", true)
            val body = JSONArray().put(request)
            val scope = if (id == ROOT) "root" else "child"
            http.diagnostics.event(
                "POST", "drivews", "/retrieveItemDetailsInFolders",
                "scope=$scope shared=" + (shareId != null),
            )
            val result = driveResponse("retrieveItemDetailsInFolders", body.toString())
            var folder = DriveParser.folder(result.text, shareId)
            // Apple exposes no continuation cursor for folder listings. When the primary response says
            // it is partial, ask the web's own enumerate endpoint for both kinds with a much larger
            // limit and merge. This cannot reach past the server's own cap, but it does recover folders
            // that the primary call truncated below its reported numberOfItems.
            if (!folder.complete) {
                onPartial(folder)
                val extra = enumerateExtra(folder)
                if (extra.isNotEmpty()) {
                    folder = DriveParser.merge(folder, extra)
                    // Metadata only: helps device testing without recording folder ids or names.
                    http.diagnostics.event("GET", "drivews", "/retrieveItemDetailsInFolders",
                        "recovered added=${extra.size} complete=${folder.complete}")
                }
            }
            remember(folder)
            save()
            folder
        }
    }

    private fun remember(folder: DriveFolder) {
        folder.documentId?.let { folderMeta[folder.id] = it to folder.zone }
    }

    private suspend fun folderInfo(id: String): Pair<String, String> {
        folderMeta[id]?.let { return it }
        val folder = listFolder(id)
        return folderMeta[id]
            ?: ((folder.documentId ?: throw AppleApiException(0, "Apple 未提供文件夹上传信息", ApiFailure.FOLDER_DATA)) to folder.zone)
    }

    private suspend fun <T> withSession(block: suspend () -> T): T {
        try {
            ensureServices()
            return block()
        } catch (e: AppleApiException) {
            if (e.status != 401 && e.status != 421) throw e
            if (!renewSession()) throw AppleApiException(401, "登录会话已失效，请重新登录", ApiFailure.SESSION)
            ensureServices()
            return block()
        }
    }

    private val servicesReady: Boolean get() = servicesLoaded

    private suspend fun ensureServices() {
        if (servicesReady) return
        bootstrap.withLock {
            if (servicesReady) return@withLock
            val result = http.request(setup("validate"), "POST", "null")
            if (result.status in listOf(401, 421)) {
                accountLogin()
                return@withLock
            }
            result.check()
            val body = runCatching { result.json() }.getOrNull()
            if (body?.optJSONObject("webservices") != null) {
                acceptAccount(body)
                save(force = true)
            } else {
                accountLogin()
            }
        }
    }

    private suspend fun renewSession(): Boolean = recovery.withLock {
        if (http.authState["X-Apple-Session-Token"].isNullOrBlank()) return@withLock false
        val renewed = runCatching { accountLogin() }.isSuccess
        if (renewed) { driveGrantedAt = 0; photosGrantedAt = 0; save(force = true) }
        renewed
    }

    private suspend fun enumerateExtra(folder: DriveFolder): List<DriveItem> {
        val candidates = listOfNotNull(folder.documentId, folder.id).distinct()
        for (candidate in candidates) {
            val (files, folders) = coroutineScope {
                val filesRequest = async(enumerationDispatcher) { enumerate("files", candidate) }
                val foldersRequest = async(enumerationDispatcher) { enumerate("folders", candidate) }
                filesRequest.await() to foldersRequest.await()
            }
            if (files == null && folders == null) continue
            val all = folders.orEmpty() + files.orEmpty()
            if (all.isNotEmpty()) return all
            if (folder.items.isEmpty()) return emptyList()
        }
        return emptyList()
    }

    private suspend fun enumerate(kind: String, folderId: String): List<DriveItem>? {
        return try {
            enumerateWithFallback(kind, folderId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null // One failed endpoint must not discard items recovered by the other.
        }
    }

    private suspend fun enumerateWithFallback(kind: String, folderId: String): List<DriveItem>? {
        val base = "${service("docws")}/v1/enumerate/$kind/${AppleHttp.encode(folderId)}"
        for (limit in ENUMERATE_LIMITS) {
            currentCoroutineContext().ensureActive()
            val url = AppleHttp.query(base, params() + mapOf("limit" to limit.toString(), "unified_format" to "true"))
            val response = try {
                http.request(url)
            } catch (e: Exception) {
                if (limit == ENUMERATE_LIMITS.last()) throw e
                continue
            }
            if (response.status in 200..299) {
                return DriveParser.unifiedItems(response.text, foldersEndpoint = kind == "folders")
            }
        }
        return null
    }

    /**
     * iCloud storage usage, when Apple returns a shape this client understands. The web bundle
     * calls the `account` service with POST and no body, so mirror that; a failure here must never
     * interrupt browsing.
     */
    suspend fun storageUsage(): StorageUsage? = withContext(Dispatchers.IO) {
        runCatching {
            ensureServices()
            val response = http.request(accountUrl("setup/ws/1/storageUsageInfo"), "POST")
            if (response.status !in 200..299) null else StorageParser.parse(response.json())
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
    }

    /** The web app resolves quota calls against the discovered `account` service; fall back to the
     *  setup host for responses that do not advertise one. */
    private fun accountUrl(path: String): String {
        val base = services.optJSONObject("account")?.optString("url")?.takeIf(String::isNotBlank)?.trimEnd('/')
        return AppleHttp.query(if (base != null) "$base/$path" else "$SETUP/$path", params())
    }

    /**
     * The account's own contact photo — the image iCloud.com renders as the account avatar.
     * Two sources are tried because an Apple Account photo is not always mirrored into the
     * Contacts MeCard: the MeCard photo, then the family member photo for our own dsid.
     * Best effort only; an unfamiliar shape or a failed download returns null so the UI keeps
     * its initials.
     */
    suspend fun accountPhoto(): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            ensureServices()
            meCardPhotoBytes() ?: familyPhotoBytes()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
    }

    private suspend fun meCardPhotoBytes(): ByteArray? {
        val base = contactsUrl()
        if (base == null) {
            avatarLog("source=mecard service=missing")
            return null
        }
        val response = try {
            withSession {
                http.request(
                    AppleHttp.query("$base/co/mecard/", params()),
                    "GET",
                ).also { it.check() }
            }
        } catch (e: Exception) {
            avatarLog("source=mecard exception=${e.javaClass.simpleName}")
            return null
        }
        val photo = runCatching { meCardPhoto(response.json())?.trim() }.getOrNull()
        if (photo.isNullOrBlank()) {
            avatarLog("source=mecard status=${response.status} photo=none")
            return null
        }
        val url = photoUrl(photo)
        val bytes = when {
            url != null -> http.image(url).also { avatarLog("source=mecard kind=url result=${it != null}") }
            photo.startsWith("data:", ignoreCase = true) ->
                decodePhoto(photo.substringAfter(',', "")).also { avatarLog("source=mecard kind=data result=${it != null}") }
            else -> decodePhoto(photo).also { avatarLog("source=mecard kind=inline result=${it != null}") }
        }
        return bytes
    }

    private suspend fun familyPhotoBytes(): ByteArray? {
        val id = dsid ?: run {
            avatarLog("source=family dsid=missing")
            return null
        }
        val url = AppleHttp.query("${setupRoot()}/setup/web/family/getMemberPhoto", params() + ("memberId" to id))
        val bytes = http.image(url)
        avatarLog("source=family result=${bytes != null}")
        return bytes
    }

    suspend fun familyInfo(): FamilyInfo? = withContext(Dispatchers.IO) {
        runCatching {
            ensureServices()
            val url = AppleHttp.query("${setupRoot()}/setup/web/family/getFamilyDetails", params())
            val response = withSession { http.request(url, "GET").also { it.check() } }
            val json = response.json()
            val isMember = json.optBoolean("isMemberOfFamily", false)
            val rawMembers = json.optJSONArray("familyMembers")
            val invitations = json.optJSONArray("familyInvitations")?.length() ?: 0
            val members = if (rawMembers == null) emptyList() else (0 until rawMembers.length()).mapNotNull { idx ->
                val obj = rawMembers.optJSONObject(idx) ?: return@mapNotNull null
                val memberId = obj.optString("dsid").takeIf { it.isNotBlank() && it != "null" }
                    ?: obj.optString("memberId").takeIf { it.isNotBlank() && it != "null" }
                    ?: return@mapNotNull null
                val fullName = obj.optString("fullName").takeIf { it.isNotBlank() && it != "null" }
                    ?: listOfNotNull(
                        obj.optString("firstName").takeIf { it.isNotBlank() && it != "null" },
                        obj.optString("lastName").takeIf { it.isNotBlank() && it != "null" },
                    ).joinToString(" ").takeIf(String::isNotBlank)
                    ?: obj.optString("appleId").takeIf { it.isNotBlank() && it != "null" }
                    ?: ""
                val appleId = obj.optString("appleId").takeIf { it.isNotBlank() && it != "null" }
                val role = obj.optString("role").takeIf { it.isNotBlank() && it != "null" }
                val organizer = obj.optBoolean("isOrganizer", false) ||
                    role.equals("organizer", ignoreCase = true) ||
                    obj.optString("dsid") == json.optJSONObject("family")?.optString("organizer")
                val ageGroup = obj.optString("ageGroup").takeIf { it.isNotBlank() && it != "null" }
                val photoUrl = AppleHttp.query("${setupRoot()}/setup/web/family/getMemberPhoto", params() + ("memberId" to memberId))
                val photo = runCatching { http.image(photoUrl) }.getOrNull()
                FamilyMemberProfile(
                    dsid = memberId,
                    name = fullName,
                    appleId = appleId,
                    isOrganizer = organizer,
                    ageGroup = ageGroup,
                    photoBytes = photo,
                )
            }
            FamilyInfo(
                isMember = isMember || members.isNotEmpty(),
                members = members,
                pendingInvitations = invitations,
            )
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
    }

    suspend fun icloudPlan(): IcloudPlanInfo? = withContext(Dispatchers.IO) {
        runCatching {
            ensureServices()
            val id = dsid?.takeIf(String::isNotBlank) ?: return@runCatching null
            val gateway = gatewayUrl()

            val featuresUrl = AppleHttp.query("$gateway/acsegateway/v3/accounts/$id/subscriptions/features", params())
            val featuresResp = withSession { http.request(featuresUrl, "GET") }
            val features = if (featuresResp.status in 200..299) {
                val array = runCatching { JSONArray(featuresResp.text) }.getOrNull()
                if (array == null) emptyList() else (0 until array.length()).mapNotNull { idx ->
                    val obj = array.optJSONObject(idx) ?: return@mapNotNull null
                    val key = obj.optString("featureKey").takeIf(String::isNotBlank) ?: return@mapNotNull null
                    val canUse = obj.optBoolean("canUse", false)
                    val limit = if (obj.has("limit") && !obj.isNull("limit")) runCatching { obj.getLong("limit") }.getOrNull() else null
                    val units = obj.optString("limitUnits").takeIf { it.isNotBlank() && it != "null" }
                    SubscriptionFeature(key = key, canUse = canUse, limit = limit, limitUnits = units)
                }
            } else emptyList()

            val summaryUrl = AppleHttp.query("$gateway/acsegateway/v3/accounts/$id/subscriptions/features/cloud.storage/plan-summary", params())
            val summaryResp = withSession { http.request(summaryUrl, "GET") }
            val source = if (summaryResp.status in 200..299) {
                val obj = runCatching { summaryResp.json() }.getOrNull()
                when {
                    obj?.optJSONObject("includedWithAppleOnePlan")?.optBoolean("includedInPlan") == true -> StoragePlanSource.APPLE_ONE
                    obj?.optJSONObject("includedWithSharedPlan")?.optBoolean("includedInPlan") == true -> StoragePlanSource.FAMILY_SHARED
                    obj?.optJSONObject("includedWithAccountPurchasedPlan")?.optBoolean("includedInPlan") == true -> StoragePlanSource.PURCHASED
                    obj?.optJSONObject("includedWithCompedPlan")?.optBoolean("includedInPlan") == true -> StoragePlanSource.COMPED
                    obj?.optJSONObject("includedWithManagedPlan")?.optBoolean("includedInPlan") == true -> StoragePlanSource.MANAGED
                    else -> StoragePlanSource.UNKNOWN
                }
            } else StoragePlanSource.UNKNOWN

            val pricing = try {
                val url = AppleHttp.query("$gateway/acsegateway/v1/accounts/$id/plans/icloud/pricing", params())
                val response = withSession { http.request(url) }
                if (response.status in 200..299) response.json() else null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            val price = pricing?.takeIf { it.optBoolean("paidPlan") }?.optString("priceForDisplay")?.takeIf(String::isNotBlank)
            if (features.isEmpty() && source == StoragePlanSource.UNKNOWN && price == null) null
            else IcloudPlanInfo(source, features, price, pricing?.optString("renewalPeriod"))
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
    }

    private fun gatewayUrl() = services.optJSONObject("gatewayws")?.optString("url")?.trimEnd('/')
        ?.takeIf(String::isNotBlank)?.removeSuffix("/acsegateway") ?: "https://gatewayws.icloud.com"

    suspend fun accountDevices() = withContext(Dispatchers.IO) {
        withSession {
            val url = AppleHttp.query("${setupRoot()}/setup/web/device/getDevices", params())
            val response = http.request(url)
            response.check()
            AccountServices.devices(response.json())
        }
    }

    private fun archiveRequest(operation: String, kind: ArchiveService, archiveId: String? = null): JSONObject {
        val body = JSONObject().put("service", kind.wire)
        if (archiveId != null) body.put("archiveId", archiveId)
        val url = AppleHttp.query("${service("archivews")}/$operation", params())
        val response = http.request(url, "POST", body.toString(), mapOf("Content-Type" to "application/json"))
        response.check()
        return response.json()
    }

    suspend fun accountArchives(kind: ArchiveService) = withContext(Dispatchers.IO) {
        withSession {
            val busy = AccountServices.busy(archiveRequest("retrieveServiceStatus", kind))
            ArchiveListing(busy, AccountServices.archives(archiveRequest("listArchives", kind)))
        }
    }

    suspend fun restoreAccountArchive(kind: ArchiveService, id: String): Boolean = withContext(Dispatchers.IO) {
        val busy = withSession { AccountServices.busy(archiveRequest("retrieveServiceStatus", kind)) }
        if (busy) throw AppleApiException(409, "Restore in progress", ApiFailure.HTTP, listOf(409))
        AccountServices.busy(archiveRequest("restoreArchive", kind, id))
    }

    /** Metadata only: no photo URL, account id or image bytes reach the diagnostics buffer. */
    private fun avatarLog(result: String) {
        http.diagnostics.event("GET", "avatar", "/avatar", result)
    }

    private fun setupRoot(): String {
        // pyicloud resolves family endpoints against the `account` service, which the web bundle
        // points at the setup host; fall back to the setup service and finally the global host.
        for (name in listOf("account", "setup")) {
            val url = services.optJSONObject(name)?.optString("url")?.takeIf(String::isNotBlank)?.trimEnd('/')
                ?: continue
            val root = url.substringBefore("/setup/ws/")
            if (root.startsWith("https://")) return root
        }
        return "https://setup.icloud.com"
    }

    /** `webservices` names the Contacts shard differently across builds; accept both spellings. */
    private fun contactsUrl(): String? {
        val keys = services.keys().asSequence().toList()
        val key = keys.firstOrNull { it == "contacts" || it == "contactsws" }
            ?: keys.firstOrNull { it.contains("contact", ignoreCase = true) }
            ?: return null
        val url = services.optJSONObject(key)?.optString("url")?.takeIf(String::isNotBlank)?.trimEnd('/')
            ?: return null
        return url.takeIf { runCatching { AppleHosts.requireAllowed(it) }.isSuccess }
    }

    /** The MeCard photo is a bare string or a typed object (`{url, signature, crop}`) by build. */
    private fun meCardPhoto(json: JSONObject): String? {
        val contacts = json.optJSONArray("contacts") ?: json.optJSONArray("cards")
        if (contacts != null) {
            for (index in 0 until contacts.length()) {
                val card = contacts.optJSONObject(index) ?: continue
                photoValue(card.opt("photo"))?.takeIf(String::isNotBlank)?.let { return it }
            }
        }
        json.optJSONObject("contact")?.let { card ->
            photoValue(card.opt("photo"))?.takeIf(String::isNotBlank)?.let { return it }
        }
        return photoValue(json.opt("photo"))?.takeIf(String::isNotBlank)
    }

    private fun photoValue(value: Any?): String? = when (value) {
        null, JSONObject.NULL -> null
        is String -> value.takeIf(String::isNotBlank)
        is JSONObject -> PHOTO_KEYS.asSequence().mapNotNull { value.opt(it) }.mapNotNull(::photoValue).firstOrNull()
        is JSONArray -> (0 until value.length()).asSequence().mapNotNull { value.opt(it) }.mapNotNull(::photoValue).firstOrNull()
        else -> null
    }

    private fun photoUrl(raw: String): String? {
        val value = raw.trim()
        if (value.startsWith("//")) return "https:$value"
        if (value.startsWith("https://", ignoreCase = true) || value.startsWith("http://", ignoreCase = true)) return value
        if (value.startsWith("/")) return "https://gateway.icloud.com$value"
        val match = PHOTO_URL.find(value)?.value?.trim() ?: return null
        return when {
            match.startsWith("//") -> "https:$match"
            match.startsWith("http", ignoreCase = true) -> match
            else -> null
        }
    }

    private fun decodePhoto(value: String): ByteArray? {
        val compact = value.filterNot(Char::isWhitespace)
        if (compact.length < 16) return null
        val bytes = runCatching { Base64.getDecoder().decode(compact) }
            .recoverCatching { Base64.getMimeDecoder().decode(compact) }
            .recoverCatching { Base64.getUrlDecoder().decode(compact) }
            .getOrNull() ?: return null
        return bytes.takeIf { it.size >= 16 && it.size <= MAX_AVATAR_BYTES }
    }
    suspend fun createFolder(parentId: String, name: String) = withContext(Dispatchers.IO) {
        withSession {
            val folder = JSONObject().put("name", name).put("clientId", "FOLDER::UNKNOWN_ZONE::TempId-${UUID.randomUUID()}")
            changeItems("createFolders", "folders", JSONArray().put(folder), "destinationDrivewsId" to parentId)
        }
    }
    suspend fun rename(item: DriveItem, name: String) = withContext(Dispatchers.IO) {
        withSession { changeItems("renameItems", "items", JSONArray().put(editableItem(item, item.id).put("name", name))) }
    }
    suspend fun move(items: List<DriveItem>, destinationId: String) = withContext(Dispatchers.IO) {
        withSession {
            val entries = JSONArray()
            items.forEach { entries.put(editableItem(it, it.id)) }
            changeItems("moveItems", "items", entries, "destinationDrivewsId" to destinationId)
        }
    }
    suspend fun trash(items: List<DriveItem>) = withContext(Dispatchers.IO) {
        withSession {
            val entries = JSONArray()
            items.forEach { entries.put(editableItem(it, "FOLDER::UNKNOWN_ZONE::TempId-${UUID.randomUUID()}")) }
            changeItems("moveItemsToTrash", "items", entries)
        }
    }

    /**
     * Recently Deleted. The web client's unified backend reads the pseudo folder id
     * `TRASH_ROOT`; its default ENUMERATE backend instead enumerates `files/trash` and
     * `folders/trash` through docws. Both are tried because which one answers depends on the
     * account's Drive backend.
     */
    suspend fun trashFolder(): DriveFolder = withContext(Dispatchers.IO) {
        withSession {
            var folder: DriveFolder? = null
            try {
                val body = JSONArray().put(
                    JSONObject().put("drivewsid", TRASH_ROOT).put("partialData", false).put("includeHierarchy", true),
                )
                folder = DriveParser.trash(driveResponse("retrieveItemDetailsInFolders", body.toString()).text)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: AppleApiException) {
                if (e.failure == ApiFailure.SESSION) throw e
            } catch (_: Exception) {
            }
            if (folder != null && folder.items.isNotEmpty()) return@withSession folder
            val files = try {
                enumerate("files", TRASH_ENUMERATE_ID)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val folders = try {
                enumerate("folders", TRASH_ENUMERATE_ID)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (files == null && folders == null) {
                folder?.let { return@withSession it }
                throw AppleApiException(0, "Apple 未返回最近删除列表", ApiFailure.FOLDER_DATA)
            }
            val items = (folder?.items.orEmpty() + folders.orEmpty() + files.orEmpty())
                .distinctBy { it.documentId.ifBlank { it.id } }
                .sortedByDescending { it.modifiedAt ?: 0L }
            DriveFolder(TRASH_ROOT, items, true, null, "com.apple.CloudDocs")
        }
    }

    /** Restores trashed items to where they were deleted from; the account decides the parent. */
    suspend fun restoreFromTrash(items: List<DriveItem>): Int = withContext(Dispatchers.IO) {
        withSession { changeItems("putBackItemsFromTrash", "items", trashEntries(items)) }
    }

    /** Permanent deletion inside Recently Deleted. Not recoverable; omits the clientId the
     *  ordinary delete/move operations send. */
    suspend fun deleteForever(items: List<DriveItem>): Int = withContext(Dispatchers.IO) {
        withSession { changeItems("deleteItems", "items", trashEntries(items)) }
    }

    private fun trashEntries(items: List<DriveItem>): JSONArray = JSONArray().apply {
        items.forEach { item ->
            val etag = item.etag
                ?: throw AppleApiException(0, "Apple 未提供此项目的操作信息，请刷新最近删除", ApiFailure.ITEM_EDIT)
            put(JSONObject().put("drivewsid", item.id).put("etag", etag))
        }
    }

    /**
     * The web's paged Drive lists. `nextPage` is only sent when continuing; Apple reports the
     * cursor as `continuationMarker` on some builds and `nextPage` on others.
     */
    suspend fun listDrive(kind: DriveListKind, nextPage: String? = null): DriveListPage =
        withContext(Dispatchers.IO) {
            withSession {
                val listParams = if (kind == DriveListKind.SHARED_BY_ME || kind == DriveListKind.SHARED_WITH_ME) {
                    params()
                } else {
                    emptyMap()
                }
                val query = listParams + mapOf("limit" to kind.limit.toString(), "unified_format" to "true") +
                    (nextPage?.takeIf(String::isNotBlank)?.let { mapOf("nextPage" to it) } ?: emptyMap())
                val response = http.request(AppleHttp.query("${service("docws")}/ws/_all_/list/enumerate/${kind.path}", query))
                if (response.status == 304) return@withSession DriveListPage(emptyList(), null)
                response.check()
                DriveParser.documents(response.text)
            }
        }

    /**
     * drivews answers 423/424 when the PCS grant is missing or stale. Clearing the cached grant
     * makes the next refresh ask Apple again instead of failing every request the same way.
     */
    private fun driveResponse(operation: String, body: String): AppleResponse {
        val response = http.request(AppleHttp.query("${service("drivews")}/$operation", params()), "POST", body)
        if (response.status in listOf(403, 423, 424)) driveGrantedAt = 0
        if (response.status == 423 || response.status == 424)
            throw AppleApiException(response.status, "iCloud 数据访问授权已失效，请刷新后重新授权", ApiFailure.DRIVE_ACCESS)
        response.check()
        return response
    }
    private fun editableItem(item: DriveItem, clientId: String): JSONObject {
        val etag = item.etag ?: throw AppleApiException(0, "Apple 未提供此项目的编辑信息，请刷新目录", ApiFailure.ITEM_EDIT)
        return JSONObject().put("drivewsid", item.id).put("etag", etag).put("clientId", clientId)
    }
    private fun changeItems(operation: String, resultKey: String, entries: JSONArray, destination: Pair<String, String>? = null): Int {
        val body = JSONObject().put(resultKey, entries)
        destination?.let { body.put(it.first, it.second) }
        val response = driveResponse(operation, body.toString())
        val result = response.json()
        val records = result.optJSONArray(resultKey)
            ?: throw AppleApiException(response.status, "Apple 未返回操作结果，已请求刷新目录", ApiFailure.RESULT, listOf(response.status))
        return (0 until records.length()).count { index ->
            val record = records.optJSONObject(index) ?: return@count false
            val status = record.optString("status")
            status in listOf("OK", "SUCCESS") ||
                (status.isBlank() && !record.has("errorCode") && !record.has("error") && record.optString("drivewsid").isNotBlank())
        }.coerceAtMost(entries.length())
    }
    suspend fun download(item: DriveItem, destination: Uri, progress: (Long, Long) -> Unit) = withContext(Dispatchers.IO) {
        val context = requireNotNull(context)
        fetchInto(item, progress) {
            context.contentResolver.openOutputStream(destination, "w")
                ?: throw AppleApiException(0, "无法写入所选位置", ApiFailure.ACCESS)
        }
    }

    suspend fun download(item: DriveItem, file: File, progress: (Long, Long) -> Unit) = withContext(Dispatchers.IO) {
        try {
            fetchInto(item, progress) { file.outputStream() }
        } catch (e: Exception) {
            runCatching { file.delete() }
            throw e
        }
    }

    private suspend fun fetchInto(item: DriveItem, progress: (Long, Long) -> Unit, open: () -> OutputStream) {
        withSession {
            val sharedZone = item.shareId?.let { JSONObject(it).optJSONObject("zoneID") }
            val owner = sharedZone?.optString("ownerRecordName")
                ?.takeIf { it.isNotBlank() && it != "null" && it != "_defaultOwner" }
            val zone = sharedZone?.optString("zoneName")?.takeIf { it.isNotBlank() && it != "null" } ?: item.zone
            val ownerPath = owner?.let { "/" + AppleHttp.encode(it) }.orEmpty()
            val endpoint = service("docws") + "/ws/" + AppleHttp.encode(zone) + "/download/by_id" + ownerPath
            http.diagnostics.event("GET", "docws", "/download/by_id", "shared=" + (item.shareId != null) + " owner=" + (owner != null))
            val info = http.request(AppleHttp.query(endpoint, params() + ("document_id" to item.documentId)))
            info.check()
            val body = info.json()
            val address = body.optJSONObject("data_token")?.optString("url")?.takeIf(String::isNotBlank)
                ?: body.optJSONObject("package_token")?.optString("url")?.takeIf(String::isNotBlank)
                ?: throw AppleApiException(0, "Apple 未返回可下载的文件地址", ApiFailure.NO_ADDRESS)
            val coroutine = currentCoroutineContext()
            http.request(address, content = true, followRedirects = true, readBody = { input, length ->
                open().use { stream -> copy(input, stream, length, progress) { coroutine.ensureActive() } }
            }).check()
        }
    }
    suspend fun upload(
        folderId: String,
        uri: Uri,
        name: String? = null,
        progress: (Long, Long) -> Unit = { _, _ -> },
    ) = withContext(Dispatchers.IO) {
        val context = requireNotNull(context)
        val display = name ?: sanitizedUploadName(
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                }
            }.getOrNull(),
        )
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        val known = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
            }
        }.getOrNull()
        if (known != null && known == 0L) throw AppleApiException(0, "暂不支持上传空文件", ApiFailure.EMPTY_FILE)
        val coroutine = currentCoroutineContext()
        if (known != null && known > 0L) {
            uploadStream(folderId, display, mime, known) { output ->
                (context.contentResolver.openInputStream(uri)
                    ?: throw AppleApiException(0, "无法读取所选文件", ApiFailure.ACCESS))
                    .use { copy(it, output, known, progress) { coroutine.ensureActive() } }
            }
        } else {
            val temporary = File.createTempFile("cirrus-upload-", ".tmp", context.cacheDir)
            try {
                (context.contentResolver.openInputStream(uri)
                    ?: throw AppleApiException(0, "无法读取所选文件", ApiFailure.ACCESS))
                    .use { input -> temporary.outputStream().use { copy(input, it, -1, { _, _ -> }) { coroutine.ensureActive() } } }
                if (temporary.length() <= 0L) throw AppleApiException(0, "暂不支持上传空文件", ApiFailure.EMPTY_FILE)
                uploadStream(folderId, display, mime, temporary.length()) { output ->
                    temporary.inputStream().use { copy(it, output, temporary.length(), progress) { coroutine.ensureActive() } }
                }
            } finally { temporary.delete() }
        }
    }

    suspend fun upload(
        folderId: String,
        file: File,
        name: String,
        progress: (Long, Long) -> Unit = { _, _ -> },
    ) = withContext(Dispatchers.IO) {
        if (file.length() <= 0L) throw AppleApiException(0, "暂不支持上传空文件", ApiFailure.EMPTY_FILE)
        val coroutine = currentCoroutineContext()
        uploadStream(folderId, name, "application/octet-stream", file.length()) { output ->
            file.inputStream().use { copy(it, output, file.length(), progress) { coroutine.ensureActive() } }
        }
    }

    private suspend fun uploadStream(
        folderId: String,
        name: String,
        mime: String,
        size: Long,
        write: (OutputStream) -> Unit,
    ): String = withSession {
        val (parentId, zone) = folderInfo(folderId)
        val validateCookie = http.cookies.header(java.net.URL("https://www.icloud.com/")).split("; ")
            .firstOrNull { it.startsWith("X-APPLE-WEBAUTH-VALIDATE=") }?.substringAfter('=')?.trim('"')
        val token = validateCookie?.let { Regex("(?:^|:)t=([^:]+)").find(it)?.groupValues?.get(1) }
            ?: throw AppleApiException(401, "上传会话缺少授权，请重新登录", ApiFailure.UPLOAD_SESSION)
        val uploadParams = params() + ("token" to token)
        val init = http.request(
            AppleHttp.query("${service("docws")}/ws/${AppleHttp.encode(zone)}/upload/web", uploadParams), "POST",
            JSONObject().put("filename", name).put("type", "FILE").put("content_type", mime).put("size", size).toString(),
        )
        init.check()
        val target = JSONArray(init.text).getJSONObject(0)
        val boundary = "Cirrus${UUID.randomUUID()}"
        val multipartName = name.replace("\\", "\\\\").replace("\"", "\\\"").replace("\r", "").replace("\n", "")
        val prefix = "--$boundary\r\nContent-Disposition: form-data; name=\"$multipartName\"; filename=\"$multipartName\"\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray(Charsets.UTF_8)
        val suffix = "\r\n--$boundary--\r\n".toByteArray()
        val uploaded = http.request(
            target.getString("url"), "POST", content = true,
            headers = mapOf("Content-Type" to "multipart/form-data; boundary=$boundary"),
            length = prefix.size + size + suffix.size,
            writeBody = { output -> output.write(prefix); write(output); output.write(suffix) },
        )
        uploaded.check()
        val file = uploaded.json().getJSONObject("singleFile")
        val metadata = JSONObject().put("signature", file.get("fileChecksum")).put("wrapping_key", file.get("wrappingKey"))
            .put("reference_signature", file.get("referenceChecksum")).put("size", file.get("size"))
        if (file.has("receipt")) metadata.put("receipt", file.get("receipt"))
        val now = System.currentTimeMillis()
        val documentId = target.getString("document_id")
        val update = JSONObject().put("data", metadata).put("command", "add_file").put("create_short_guid", true)
            .put("document_id", documentId)
            .put("path", JSONObject().put("starting_document_id", parentId).put("path", name))
            .put("allow_conflict", true)
            .put("file_flags", JSONObject().put("is_writable", true).put("is_executable", false).put("is_hidden", false))
            .put("mtime", now).put("btime", now)
        val committed = http.request(
            AppleHttp.query("${service("docws")}/ws/${AppleHttp.encode(zone)}/update/documents", uploadParams), "POST", update.toString(),
        )
        committed.check()
        save()
        documentId
    }
    private fun copy(input: InputStream, output: OutputStream, size: Long, progress: (Long, Long) -> Unit, active: () -> Unit) {
        val buffer = ByteArray(64 * 1024)
        var done = 0L; var last = 0L
        while (true) {
            active()
            val count = input.read(buffer)
            if (count < 0) break
            output.write(buffer, 0, count); done += count
            val now = System.currentTimeMillis()
            if (now - last > 200) { progress(done, size); last = now }
        }
        if (size >= 0 && done != size) throw java.io.IOException("Incomplete transfer")
        progress(done, size)
    }
    fun diagnostics(): String = http.diagnostics.snapshot()
    fun close() { deviceBridge?.close(); deviceBridge = null }
    companion object {
        const val ROOT = "FOLDER::com.apple.CloudDocs::root"
        /** The trash pseudo-id the web's unified Drive backend uses; the ENUMERATE backend
         *  instead enumerates the folder id [TRASH_ENUMERATE_ID]. */
        const val TRASH_ROOT = "TRASH_ROOT"
        private const val TRASH_ENUMERATE_ID = "trash"
        /** The web client's default is 200 per kind. Ask for more when recovering a partial
         *  listing, and fall back to the known-good size if the server rejects it. */
        private val ENUMERATE_LIMITS = longArrayOf(2000L, 200L)
        private val enumerationDispatcher = Dispatchers.IO.limitedParallelism(4)
        private val PHOTO_URL = Regex("(?:https?:)?//[^\\s\"']+")
        private val PHOTO_KEYS = listOf("value", "url", "href", "data", "base64", "photo")
        private const val MAX_AVATAR_BYTES = 8L * 1024 * 1024
        private const val AUTH = "https://idmsa.apple.com/appleauth/auth"
        private const val SETUP = "https://setup.icloud.com/setup/ws/1"
        private const val WIDGET = "d39ba9916b7251055b22c7f910e2ea796ee65e98b2ddecea8f5dde8d9d1a815d"
        private fun b64(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)
        private fun unb64(text: String) = Base64.getDecoder().decode(text)
    }
}
