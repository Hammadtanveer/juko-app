package com.juko.app.feature.profile.data.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.TokenManager
import com.juko.app.core.network.dto.RetrieveUserResponseDto
import com.juko.app.core.network.dto.UserProfileDto
import com.juko.app.core.network.dto.toDomain
import com.juko.app.feature.profile.domain.DriverProfileManager
import com.juko.app.feature.profile.domain.repository.ProfileRepository
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class ProfileRepositoryImpl(
    private val httpClient: HttpClient,
    private val tokenManager: TokenManager,
    private val appConfig: AppConfig = AppConfig
) : ProfileRepository {

    override suspend fun getProfile(): Result<UserProfileDto> {
        return try {
            val token = tokenManager.getAccessToken()
            println("[ProfileAPI] --> GET ${appConfig.baseUrl}/v1/users/retrieve/")

            val response = httpClient.get("${appConfig.baseUrl}/v1/users/retrieve/") {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                if (!token.isNullOrBlank()) {
                    header("Authorization", "Bearer $token")
                }
            }

            val statusCode = response.status.value
            val responseText = response.bodyAsText()
            println("[ProfileAPI] <-- HTTP $statusCode: $responseText")

            if (response.status.isSuccess()) {
                val json = Json { ignoreUnknownKeys = true; isLenient = true }
                val profileResponse = json.decodeFromString<RetrieveUserResponseDto>(responseText)
                val userData = profileResponse.data

                if (userData != null) {
                    // Sync with DriverProfileManager for app-wide consistency
                    DriverProfileManager.fullName = userData.name
                    DriverProfileManager.email = userData.email
                    if (!userData.phoneNumber.isNullOrBlank()) {
                        DriverProfileManager.phoneNumber = userData.phoneNumber.removePrefix("+91")
                        DriverProfileManager.isPhoneVerified = true
                    }
                    val driver = userData.driverDetail
                    if (driver != null) {
                        DriverProfileManager.frontLicenceUri = driver.drivingLicenseFrontImage
                        DriverProfileManager.backLicenceUri = driver.drivingLicenseBackImage
                    }
                    if (userData.driverVehicles.isNotEmpty()) {
                        DriverProfileManager.vehicles = userData.driverVehicles.map { it.toDomain() }
                    }

                    Result.success(userData)
                } else {
                    Result.failure(Exception("Failed to parse user profile"))
                }
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            println("[ProfileAPI] Profile exception: ${e.message}")
            Result.failure(Exception(e.message ?: "Failed to retrieve profile"))
        }
    }

    private fun parseErrorMessage(status: HttpStatusCode, bodyText: String): String {
        return try {
            val json = Json { ignoreUnknownKeys = true; isLenient = true }
            val element = json.parseToJsonElement(bodyText)
            if (element is JsonObject) {
                val errors = element["errors"]
                if (errors is JsonPrimitive && errors.isString) {
                    return errors.content
                }
                val detail = element["detail"]
                if (detail is JsonPrimitive && detail.isString) {
                    return detail.content
                }
            }
            "Request failed with status $status"
        } catch (_: Exception) {
            "Request failed with status $status"
        }
    }
}
