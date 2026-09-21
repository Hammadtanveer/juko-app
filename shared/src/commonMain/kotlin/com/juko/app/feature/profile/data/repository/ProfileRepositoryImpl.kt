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

    private var cachedProfile: UserProfileDto? = null
    private var lastToken: String? = null

    override fun clearCache() {
        cachedProfile = null
        lastToken = null
    }

    override suspend fun getProfile(forceRefresh: Boolean): Result<UserProfileDto> {
        return try {
            val token = tokenManager.getAccessToken()
            if (token != lastToken) {
                cachedProfile = null
                lastToken = token
            }

            if (!forceRefresh && cachedProfile != null) {
                println("[ProfileAPI] Returning cached profile for fast display")
                return Result.success(cachedProfile!!)
            }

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
                    val resolvedImage = userData.profileImage?.takeIf { it.isNotBlank() }?.let { img ->
                        if (img.startsWith("http://") || img.startsWith("https://")) img
                        else "${appConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                    }

                    // Sync with DriverProfileManager for app-wide consistency
                    DriverProfileManager.fullName = userData.name
                    DriverProfileManager.email = userData.email
                    DriverProfileManager.profileImage = resolvedImage

                    if (!userData.phoneNumber.isNullOrBlank()) {
                        DriverProfileManager.phoneNumber = userData.phoneNumber.removePrefix("+91")
                        DriverProfileManager.isPhoneVerified = true
                    } else {
                        DriverProfileManager.phoneNumber = ""
                        DriverProfileManager.isPhoneVerified = false
                    }

                    val driver = userData.driverDetail
                    if (driver != null) {
                        DriverProfileManager.isDriver = true
                        DriverProfileManager.isVerified = driver.isVerified
                        DriverProfileManager.avgRating = driver.avgRating?.takeIf { it.isNotBlank() && it != ".0" } ?: "5.0"
                        DriverProfileManager.totalCompletedRides = driver.totalCompletedRides
                        DriverProfileManager.frontLicenceUri = driver.drivingLicenseFrontImage
                        DriverProfileManager.backLicenceUri = driver.drivingLicenseBackImage
                    } else {
                        DriverProfileManager.isDriver = false
                        DriverProfileManager.isVerified = false
                        DriverProfileManager.avgRating = "0.0"
                        DriverProfileManager.totalCompletedRides = 0
                        DriverProfileManager.frontLicenceUri = null
                        DriverProfileManager.backLicenceUri = null
                    }

                    DriverProfileManager.vehicles = userData.driverVehicles.map { it.toDomain() }

                    // Sync with AuthStateManager
                    com.juko.app.core.data.AuthStateManager.setLoggedIn(
                        loggedIn = true,
                        name = userData.name,
                        email = userData.email,
                        avatar = resolvedImage
                    )

                    cachedProfile = userData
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
