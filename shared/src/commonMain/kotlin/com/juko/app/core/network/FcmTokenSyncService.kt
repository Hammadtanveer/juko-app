package com.juko.app.core.network

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.TokenManager
import com.juko.app.core.util.JukoLogger
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UpdateFcmTokenRequestDto(
    @SerialName("device_id") val deviceId: String,
    @SerialName("fcm_token") val fcmToken: String
)

/**
 * Syncs rotated Firebase Cloud Messaging tokens to the backend for authenticated users.
 */
class FcmTokenSyncService(
    private val httpClient: HttpClient,
    private val tokenManager: TokenManager,
    private val appConfig: AppConfig = AppConfig
) {
    suspend fun syncToken(fcmToken: String): Result<Unit> {
        val cleanToken = fcmToken.trim()
        if (cleanToken.isBlank()) return Result.success(Unit)

        val accessToken = tokenManager.getAccessToken()?.takeIf { it.isNotBlank() }
            ?: return Result.success(Unit)

        return try {
            JukoLogger.d("FCM", "--> PUT ${appConfig.baseUrl}/v1/notifications/fcm-token/update/")
            val response = httpClient.put("${appConfig.baseUrl}/v1/notifications/fcm-token/update/") {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("Authorization", "Bearer $accessToken")
                setBody(
                    UpdateFcmTokenRequestDto(
                        deviceId = cleanToken.take(255),
                        fcmToken = cleanToken.take(512)
                    )
                )
            }
            val statusCode = response.status.value
            val body = response.bodyAsText()
            if (response.status.isSuccess()) {
                JukoLogger.d("FCM", "<-- HTTP $statusCode (token synced)")
                Result.success(Unit)
            } else {
                JukoLogger.w("FCM", "<-- HTTP $statusCode (token sync failed, size=${body.length})")
                Result.failure(Exception("FCM token sync failed with HTTP $statusCode"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            JukoLogger.w("FCM", "Token sync error: ${e.message}")
            Result.failure(e)
        }
    }
}
