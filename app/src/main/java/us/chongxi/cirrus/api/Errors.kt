package us.chongxi.cirrus.api

internal enum class ApiFailure {
    SESSION,
    ACCESS,
    MFA,
    SETUP,
    RATE_LIMIT,
    SERVER,
    HTTP,
    REDIRECT,
    BAD_CREDENTIALS,
    CODE_FORMAT,
    CODE_INVALID,
    DEVICE_SETUP,
    DEVICE_UNAVAILABLE,
    DEVICE_TIMEOUT,
    DEVICE_CLOSED,
    FOLDER_DATA,
    FOLDER_STATUS,
    DRIVE_ACCESS,
    DRIVE_TIMEOUT,
    ITEM_EDIT,
    RESULT,
    UPLOAD_SESSION,
    EMPTY_FILE,
    RESPONSE_TOO_LARGE,
    NO_ADDRESS,
    INVALID_NAME,
    SAME_DESTINATION,
    INCOMPLETE,
    REPLACE_PARTIAL,
    DATA,
    KEYSTORE,
    SRP,
}

internal class AppleApiException(
    val status: Int,
    message: String,
    val failure: ApiFailure? = null,
    val args: List<Any> = emptyList(),
) : Exception(message)

internal enum class DriveNotice { APPROVE_ON_DEVICE, WAITING_AUTHORIZATION }

internal class AppleDnsException(val host: String, val network: String) :
    java.io.IOException("DNS failed for $host")
