package com.juko.app.core.network

import com.juko.app.core.data.TokenManager
import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json

/**
 * Creates the default kotlinx.serialization Json instance configured for flexible API parsing.
 */
fun createJson(): Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
    prettyPrint = false
    coerceInputValues = true
}

/**
 * Platform-specific HTTP client builder configured with platform engines
 * (OkHttp for Android, Darwin for iOS) and shared plugins (ContentNegotiation, Logging, Timeouts, Auth).
 */
expect fun createPlatformHttpClient(
    json: Json = createJson(),
    tokenManager: TokenManager? = null
): HttpClient

/**
 * Result of classifying a token refresh failure.
 */
enum class TokenRefreshFailureDisposition {
    /**
     * Definitive credential rejection (HTTP 400, 401, 403 or explicit invalid/expired token error).
     * Must clear local credentials and trigger session logout.
     */
    DEFINITIVE_REJECTION,

    /**
     * Transient failure (HTTP 5xx, 408, 429, timeouts, network/connection/parse errors).
     * Must NOT clear credentials or log out; current request fails temporarily.
     */
    TRANSIENT_FAILURE
}

/**
 * Classifies a token refresh HTTP status code and response body to decide whether
 * the session should be invalidated or treated as a temporary failure.
 */
fun classifyTokenRefreshResponse(statusCode: Int, responseBody: String?): TokenRefreshFailureDisposition {
    return when (statusCode) {
        400, 401, 403 -> {
            TokenRefreshFailureDisposition.DEFINITIVE_REJECTION
        }
        else -> {
            // Check if response body explicitly indicates invalid/expired token even on edge status codes
            if (responseBody != null && (
                    responseBody.contains("token_not_valid", ignoreCase = true) ||
                    responseBody.contains("token is invalid or expired", ignoreCase = true) ||
                    responseBody.contains("token is blacklisted", ignoreCase = true)
                )) {
                TokenRefreshFailureDisposition.DEFINITIVE_REJECTION
            } else {
                TokenRefreshFailureDisposition.TRANSIENT_FAILURE
            }
        }
    }
}

/**
 * Classifies a throwable occurring during token refresh.
 */
fun classifyTokenRefreshThrowable(throwable: Throwable): TokenRefreshFailureDisposition {
    // CancellationException must be handled/rethrown by coroutines caller, not classified here
    return TokenRefreshFailureDisposition.TRANSIENT_FAILURE
}
