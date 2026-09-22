package com.juko.app.feature.profile.data.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.TokenManager
import com.juko.app.core.network.dto.RetrieveUserResponseDto
import com.juko.app.core.network.dto.UpdateProfileRequestDto
import com.juko.app.core.network.dto.UpdateUserResponseDto
import com.juko.app.core.network.dto.UpdatedUserProfileDto
import com.juko.app.core.network.dto.UserProfileDto
import com.juko.app.core.network.dto.toDomain
import com.juko.app.feature.profile.domain.DriverProfileManager
import com.juko.app.feature.profile.domain.repository.ProfileRepository
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import com.juko.app.core.util.ProfileImageData
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put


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

    override suspend fun updateProfile(
        name: String,
        phoneNumber: String,
        dob: String?,
        gender: Int?,
        profileImage: ProfileImageData?
    ): Result<UpdatedUserProfileDto> {
        return try {
            val token = tokenManager.getAccessToken()

            val response = if (profileImage != null && profileImage.bytes.isNotEmpty()) {
                println("[ProfileAPI] --> PUT (multipart/form-data) ${appConfig.baseUrl}/v1/users/update/")
                println("[ProfileAPI] Multipart: name=${name.trim()}, phone=${phoneNumber.trim()}, imageSize=${profileImage.bytes.size} bytes, mime=${profileImage.mimeType}, filename=${profileImage.fileName}")

                httpClient.submitFormWithBinaryData(
                    url = "${appConfig.baseUrl}/v1/users/update/",
                    formData = formData {
                        append("name", name.trim())
                        append("phone_number", phoneNumber.trim())
                        if (!dob.isNullOrBlank()) {
                            append("dob", dob)
                        }
                        if (gender != null) {
                            append("gender", gender.toString())
                        }
                        append(
                            key = "profile_image",
                            value = profileImage.bytes,
                            headers = Headers.build {
                                append(HttpHeaders.ContentType, profileImage.mimeType)
                                append(HttpHeaders.ContentDisposition, "filename=\"${profileImage.fileName}\"")
                            }
                        )
                    }
                ) {
                    method = HttpMethod.Put
                    header("Product", "ride_sharing")
                    header("X-Product", "ride_sharing")
                    header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                    if (!token.isNullOrBlank()) {
                        header("Authorization", "Bearer $token")
                    }
                }
            } else {
                println("[ProfileAPI] --> PUT (application/json) ${appConfig.baseUrl}/v1/users/update/")
                val jsonBody = buildJsonObject {
                    put("name", name.trim())
                    put("phone_number", phoneNumber.trim())
                    if (!dob.isNullOrBlank()) {
                        put("dob", dob)
                    }
                    if (gender != null) {
                        put("gender", gender)
                    }
                }
                println("[ProfileAPI] Request Body: $jsonBody")

                httpClient.put("${appConfig.baseUrl}/v1/users/update/") {
                    contentType(ContentType.Application.Json)
                    header("Product", "ride_sharing")
                    header("X-Product", "ride_sharing")
                    header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                    if (!token.isNullOrBlank()) {
                        header("Authorization", "Bearer $token")
                    }
                    setBody(jsonBody.toString())
                }
            }

            val statusCode = response.status.value
            val responseText = response.bodyAsText()
            println("[ProfileAPI] <-- HTTP $statusCode: $responseText")

            if (response.status.isSuccess()) {
                val json = Json { ignoreUnknownKeys = true; isLenient = true }
                val updateResponse = json.decodeFromString<UpdateUserResponseDto>(responseText)
                val updatedData = updateResponse.data

                if (updatedData != null) {
                    val resolvedImage = updatedData.profileImage?.takeIf { it.isNotBlank() }?.let { img ->
                        if (img.startsWith("http://") || img.startsWith("https://")) img
                        else "${appConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                    }

                    // Sync with DriverProfileManager for app-wide consistency
                    DriverProfileManager.fullName = updatedData.name
                    DriverProfileManager.email = updatedData.email
                    DriverProfileManager.profileImage = resolvedImage

                    if (!updatedData.phoneNumber.isNullOrBlank()) {
                        DriverProfileManager.phoneNumber = updatedData.phoneNumber.removePrefix("+91")
                        DriverProfileManager.isPhoneVerified = true
                    }

                    // Sync with AuthStateManager
                    com.juko.app.core.data.AuthStateManager.setLoggedIn(
                        loggedIn = true,
                        name = updatedData.name,
                        email = updatedData.email,
                        avatar = resolvedImage
                    )

                    // Update cachedProfile if present
                    cachedProfile?.let { curr ->
                        cachedProfile = curr.copy(
                            name = updatedData.name,
                            email = updatedData.email,
                            phoneNumber = updatedData.phoneNumber,
                            profileImage = updatedData.profileImage
                        )
                    }

                    Result.success(updatedData)
                } else {
                    Result.failure(Exception("Failed to parse updated profile data"))
                }
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            println("[ProfileAPI] Update profile exception: ${e.message}")
            Result.failure(Exception(e.message ?: "Failed to update profile"))
        }
    }

    override suspend fun deleteAccount(): Result<Unit> {
        return try {
            val token = tokenManager.getAccessToken()
            println("[ProfileAPI] --> DELETE ${appConfig.baseUrl}/v1/users/delete/")

            val response = httpClient.delete("${appConfig.baseUrl}/v1/users/delete/") {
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

            if (statusCode in 200..204 || response.status.isSuccess()) {
                clearCache()
                tokenManager.clear()
                com.juko.app.core.data.AuthStateManager.logout()
                Result.success(Unit)
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            println("[ProfileAPI] Delete account exception: ${e.message}")
            Result.failure(Exception(e.message ?: "Failed to delete account"))
        }
    }

    private fun parseErrorMessage(status: HttpStatusCode, bodyText: String): String {
        return try {
            val json = Json { ignoreUnknownKeys = true; isLenient = true }
            val element = json.parseToJsonElement(bodyText)
            if (element is JsonObject) {
                val errors = element["errors"]
                when (errors) {
                    is JsonPrimitive -> if (errors.isString) return errors.content
                    is JsonObject -> {
                        val firstEntry = errors.entries.firstOrNull()
                        if (firstEntry != null) {
                            val value = firstEntry.value
                            if (value is JsonArray) {
                                val firstVal = value.firstOrNull()
                                if (firstVal is JsonPrimitive) return "${firstEntry.key}: ${firstVal.content}"
                            } else if (value is JsonPrimitive) {
                                return "${firstEntry.key}: ${value.content}"
                            }
                        }
                    }
                    is JsonArray -> {
                        val firstVal = errors.firstOrNull()
                        if (firstVal is JsonPrimitive) return firstVal.content
                    }
                    else -> {}
                }
                val detail = element["detail"]
                if (detail is JsonPrimitive && detail.isString) {
                    return detail.content
                }
                val message = element["message"]
                if (message is JsonPrimitive && message.isString) {
                    return message.content
                }
            }
            "Request failed with status $status"
        } catch (_: Exception) {
            "Request failed with status $status"
        }
    }
}
