package com.juko.app.core.util

import com.juko.app.core.config.AppConfig
import com.juko.app.core.config.AppEnvironment

/**
 * Secure logging utility that suppresses debug output in production and release environments
 * and redacts sensitive data (passwords, JWT tokens, personal info, GPS coordinates, chat messages)
 * in diagnostic logs.
 */
object JukoLogger {

    private val SENSITIVE_JSON_KEY_REGEX = Regex(
        "\"(device_id|fcm_token|access_token|refresh_token|auth_token|access|refresh|token|sessionToken|session_token|sessiontoken|password|confirm_password|current_password|new_password|otp|code|pin|boarding_pin|driving_license_number|license_number|phone_number|phone|email|text|secret|client_secret|credential)\"\\s*:\\s*\"[^\"]*\"",
        RegexOption.IGNORE_CASE
    )

    private val SENSITIVE_COORD_REGEX = Regex(
        "\"(pickup_|destination_)?(latitude|longitude|lat|lng)\"\\s*:\\s*[-+]?[0-9]*\\.?[0-9]+",
        RegexOption.IGNORE_CASE
    )

    private val BEARER_AUTH_REGEX = Regex(
        "Bearer\\s+[A-Za-z0-9\\-_.]+",
        RegexOption.IGNORE_CASE
    )

    private val SENSITIVE_HEADER_REGEX = Regex(
        """(?m)(^|\r|\n|\s*(?:->\s*)?)([a-zA-Z0-9_-]*(?:authorization|auth|token|key|secret|cookie|credential|session|password)[a-zA-Z0-9_-]*)\s*:\s*([^\r\n,]+)""",
        RegexOption.IGNORE_CASE
    )

    private val QUERY_PARAM_SENSITIVE_REGEX = Regex(
        "([?&](?:key|api_key|apikey|sessionToken|sessiontoken|session_token|password|token|access_token|refresh_token|auth_token|auth|access|refresh|secret|client_secret|credential|otp|code|email|phone)=)[^&#\"\\s]+",
        RegexOption.IGNORE_CASE
    )

    private val COOKIE_HEADER_REGEX = Regex(
        "(?:Cookie|Set-Cookie):\\s*[^\\r\\n]+",
        RegexOption.IGNORE_CASE
    )

    private val RAW_EMAIL_REGEX = Regex(
        "[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}"
    )

    private val RAW_PHONE_REGEX = Regex(
        "(?:\\+91[\\s-]?)?[6-9]\\d{9}"
    )

    /**
     * Strict allowlist of safe, known backend error codes verified against contract/DTO specifications.
     * Any backend code not explicitly present in this set is strictly omitted from logs.
     */
    private val SAFE_ERROR_CODE_ALLOWLIST: Set<String> = setOf(
        "token_not_valid",
        "invalid_credentials",
        "token_blacklisted",
        "user_not_found",
        "authentication_failed",
        "not_authenticated",
        "permission_denied",
        "validation_error",
        "chat_rate_limit",
        "rate_limit_exceeded",
        "not_found",
        "bad_request"
    )

    /**
     * Injectable log output handler used for testing console output suppression without fragile global stdout redirection.
     * Defaults to standard console println.
     */
    internal var outputHandler: (String) -> Unit = { println(it) }

    val isLoggingAllowed: Boolean
        get() = AppConfig.isDebug && AppConfig.environment != AppEnvironment.PROD

    fun d(tag: String, message: String) {
        if (!isLoggingAllowed) return
        outputHandler("[$tag] ${sanitize(message)}")
    }

    fun formatResponseLog(tag: String, statusCode: Int, bodyText: String): String {
        return if (statusCode in 200..299) {
            "[$tag] <-- HTTP $statusCode OK (size=${bodyText.length} bytes)"
        } else {
            val category = classifyHttpStatus(statusCode)
            val errorCode = extractSafeErrorCode(bodyText)
            val codeSuffix = if (errorCode != null) ", code=$errorCode" else ""
            "[$tag] <-- HTTP $statusCode $category$codeSuffix (size=${bodyText.length} bytes)"
        }
    }

    fun response(tag: String, statusCode: Int, bodyText: String) {
        if (!isLoggingAllowed) return
        outputHandler(formatResponseLog(tag, statusCode, bodyText))
    }

    fun w(tag: String, message: String) {
        if (!isLoggingAllowed) return
        outputHandler("[$tag] WARN: ${sanitize(message)}")
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        if (!isLoggingAllowed) return
        val suffix = throwable?.message?.let { " - ${sanitize(it)}" }.orEmpty()
        outputHandler("[$tag] ERROR: ${sanitize(message)}$suffix")
    }

    private val SAFE_ERROR_CODE_REGEX = Regex(
        "\"code\"\\s*:\\s*\"([a-zA-Z0-9_-]{3,50})\"",
        RegexOption.IGNORE_CASE
    )

    fun extractSafeErrorCode(bodyText: String): String? {
        if (bodyText.isBlank()) return null
        val matchedCode = SAFE_ERROR_CODE_REGEX.find(bodyText)?.groupValues?.get(1)?.lowercase()
        return if (matchedCode != null && matchedCode in SAFE_ERROR_CODE_ALLOWLIST) {
            matchedCode
        } else {
            null
        }
    }

    fun classifyHttpStatus(statusCode: Int): String {
        return when (statusCode) {
            400 -> "BAD_REQUEST"
            401 -> "UNAUTHORIZED"
            403 -> "FORBIDDEN"
            404 -> "NOT_FOUND"
            405 -> "METHOD_NOT_ALLOWED"
            408 -> "TIMEOUT"
            409 -> "CONFLICT"
            422 -> "VALIDATION_ERROR"
            429 -> "RATE_LIMITED"
            in 400..499 -> "CLIENT_ERROR"
            500 -> "INTERNAL_SERVER_ERROR"
            502 -> "BAD_GATEWAY"
            503 -> "SERVICE_UNAVAILABLE"
            504 -> "GATEWAY_TIMEOUT"
            in 500..599 -> "SERVER_ERROR"
            else -> "HTTP_ERROR"
        }
    }

    fun sanitize(text: String): String {
        var result = text.replace(SENSITIVE_JSON_KEY_REGEX) { matchResult ->
            val key = matchResult.groupValues[1]
            "\"$key\":\"[REDACTED]\""
        }
        result = result.replace(SENSITIVE_COORD_REGEX) { matchResult ->
            val prefix = matchResult.groupValues[1]
            val key = matchResult.groupValues[2]
            "\"$prefix$key\":\"[REDACTED_COORD]\""
        }
        result = result.replace(BEARER_AUTH_REGEX, "Bearer [REDACTED]")
        result = result.replace(COOKIE_HEADER_REGEX, "Cookie: [REDACTED]")
        result = result.replace(SENSITIVE_HEADER_REGEX) { matchResult ->
            val prefix = matchResult.groupValues[1]
            val header = matchResult.groupValues[2]
            val value = matchResult.groupValues[3].trim()
            if (value.startsWith("Bearer [REDACTED]", ignoreCase = true) || value == "[REDACTED]") {
                matchResult.value
            } else if (value.startsWith("Bearer ", ignoreCase = true)) {
                "$prefix$header: Bearer [REDACTED]"
            } else {
                "$prefix$header: [REDACTED]"
            }
        }
        result = result.replace(QUERY_PARAM_SENSITIVE_REGEX) { matchResult ->
            val prefix = matchResult.groupValues[1]
            "${prefix}[REDACTED]"
        }
        result = result.replace(RAW_EMAIL_REGEX, "[REDACTED_EMAIL]")
        result = result.replace(RAW_PHONE_REGEX, "[REDACTED_PHONE]")
        return result
    }
}
