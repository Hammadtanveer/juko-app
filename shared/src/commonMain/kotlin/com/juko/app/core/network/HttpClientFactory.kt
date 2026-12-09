package com.juko.app.core.network

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.AuthStateManager
import com.juko.app.core.data.TokenManager
import com.juko.app.core.network.dto.TokenRefreshRequestDto
import com.juko.app.core.network.dto.TokenRefreshResponseDto
import com.juko.app.core.network.dto.formatErrorElement
import com.juko.app.core.util.JukoLogger
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.AuthProvider
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.auth.HttpAuthHeader
import io.ktor.http.contentType
import io.ktor.http.encodedPath
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

private val tokenRefreshMutex = Mutex()
private var cachedRefreshClient: Pair<io.ktor.client.engine.HttpClientEngine, HttpClient>? = null

internal fun getCachedRefreshClient(): HttpClient? = cachedRefreshClient?.second


private fun getOrCreateRefreshClient(engine: io.ktor.client.engine.HttpClientEngine, json: Json): HttpClient {
    val existing = cachedRefreshClient
    return if (existing != null && existing.first === engine) {
        existing.second
    } else {
        val newClient = HttpClient(engine) {
            install(ContentNegotiation) { json(json) }
        }
        cachedRefreshClient = Pair(engine, newClient)
        newClient
    }
}

/**
 * Dynamic Bearer Auth Provider that reads tokens directly from [TokenManager] on every request.
 * Completely eliminates the stale in-memory token caching bug present in default Ktor BearerAuthProvider
 * across user logouts and re-logins.
 */
class DynamicBearerAuthProvider(
    private val tokenManager: TokenManager,
    private val json: Json,
    private val appConfig: AppConfig = AppConfig
) : AuthProvider {

    @Deprecated("Please use sendWithoutRequest function", ReplaceWith("true"))
    override val sendWithoutRequest: Boolean = true

    override fun isApplicable(auth: HttpAuthHeader): Boolean =
        auth.authScheme.equals("Bearer", ignoreCase = true)

    override suspend fun addRequestHeaders(request: HttpRequestBuilder, authHeader: HttpAuthHeader?) {
        val backendHost = try {
            Url(appConfig.baseUrl).host
        } catch (_: Throwable) {
            ""
        }
        val isBackendRequest = request.url.host.equals(backendHost, ignoreCase = true)
        val path = request.url.encodedPath
        val isUnauthenticated = path.contains("/users/login") ||
            path.contains("/users/register") ||
            path.contains("/users/otp") ||
            path.contains("/users/forgot-password") ||
            path.contains("/users/reset-password") ||
            path.contains("/auth/") ||
            path.contains("/token/refresh")

        if (!isBackendRequest || isUnauthenticated) {
            return
        }

        val currentToken = tokenManager.getAccessToken()
        if (!currentToken.isNullOrBlank()) {
            request.headers[HttpHeaders.Authorization] = "Bearer $currentToken"
        } else {
            request.headers.remove(HttpHeaders.Authorization)
        }
    }

    override suspend fun refreshToken(response: HttpResponse): Boolean {
        // If the 401 was returned by the token refresh endpoint itself, never attempt to refresh again!
        if (response.call.request.url.encodedPath.contains("/token/refresh")) {
            JukoLogger.d("AuthAPI", "Refresh endpoint itself returned 401. Clearing session.")
            tokenManager.clear()
            AuthStateManager.clearSessionAsync()
            return false
        }

        val failedRequestToken = response.call.request.headers[HttpHeaders.Authorization]
            ?.let { header ->
                if (header.startsWith("Bearer ", ignoreCase = true)) {
                    header.substring(7).trim().takeIf { it.isNotBlank() }
                } else {
                    null
                }
            }

        return tokenRefreshMutex.withLock {
            val latestAccessToken = tokenManager.getAccessToken()?.takeIf { it.isNotBlank() }
            if (latestAccessToken != null && failedRequestToken != null && latestAccessToken != failedRequestToken) {
                JukoLogger.d("AuthAPI", "Access token already refreshed by another request; skipping duplicate refresh.")
                return@withLock true
            }

            val currentRefreshToken = tokenManager.getRefreshToken()?.takeIf { it.isNotBlank() }
            if (currentRefreshToken.isNullOrBlank()) {
                JukoLogger.d("AuthAPI", "No refresh token available. Clearing session.")
                tokenManager.clear()
                AuthStateManager.clearSessionAsync()
                return@withLock false
            }

            try {
                JukoLogger.d("AuthAPI", "--> Attempting token refresh via /v1/users/token/refresh/")
                val refreshClient = getOrCreateRefreshClient(response.call.client.engine, json)
                val refreshResponse = refreshClient.post("${appConfig.baseUrl}/v1/users/token/refresh/") {
                    contentType(ContentType.Application.Json)
                    header("Product", "ride_sharing")
                    header("X-Product", "ride_sharing")
                    header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                    setBody(TokenRefreshRequestDto(refreshToken = currentRefreshToken))
                }

                val statusCode = refreshResponse.status.value
                val responseText = refreshResponse.bodyAsText()
                JukoLogger.response("AuthAPI", statusCode, responseText)

                if (refreshResponse.status.isSuccess()) {
                    val refreshData = try {
                        json.decodeFromString<TokenRefreshResponseDto>(responseText)
                    } catch (e: Exception) {
                        JukoLogger.w("AuthAPI", "Token refresh response deserialization warning: ${e.message}")
                        null
                    }
                    val tokenData = refreshData?.data
                    if (tokenData != null && tokenData.accessToken.isNotBlank()) {
                        val newAccess = tokenData.accessToken
                        val newRefresh = tokenData.refreshToken.ifBlank { currentRefreshToken }

                        tokenManager.saveAccessToken(newAccess)
                        tokenManager.saveRefreshToken(newRefresh)
                        JukoLogger.d("AuthAPI", "Token refresh successful; updated local tokens.")
                        true
                    } else {
                        false
                    }
                } else {
                    val disposition = classifyTokenRefreshResponse(statusCode, responseText)
                    if (disposition == TokenRefreshFailureDisposition.DEFINITIVE_REJECTION) {
                        JukoLogger.d("AuthAPI", "Token refresh rejected with status $statusCode. Clearing session.")
                        tokenManager.clear()
                        AuthStateManager.clearSessionAsync()
                    } else {
                        JukoLogger.w("AuthAPI", "Token refresh transient failure with status $statusCode. Retaining session credentials.")
                    }
                    false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val disposition = classifyTokenRefreshThrowable(e)
                if (disposition == TokenRefreshFailureDisposition.DEFINITIVE_REJECTION) {
                    JukoLogger.e("AuthAPI", "Token refresh definitive rejection exception", e)
                    tokenManager.clear()
                    AuthStateManager.clearSessionAsync()
                } else {
                    JukoLogger.w("AuthAPI", "Token refresh transient network/timeout exception (${e.message}). Retaining session credentials.")
                }
                false
            }
        }
    }
}

/**
 * Configures centralized Ktor Bearer Authentication on an HttpClientConfig.
 * Attaches the access token dynamically to backend requests and handles automatic token refreshing.
 */
fun HttpClientConfig<*>.configureAuthPlugin(
    tokenManager: TokenManager?,
    json: Json = createJson()
) {
    if (tokenManager == null) return

    install(Auth) {
        providers.add(DynamicBearerAuthProvider(tokenManager, json))
    }
}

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
