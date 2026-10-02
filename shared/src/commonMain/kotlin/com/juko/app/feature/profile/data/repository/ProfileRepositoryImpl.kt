package com.juko.app.feature.profile.data.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.TokenManager
import com.juko.app.core.network.dto.CreateDriverDetailResponseDto
import com.juko.app.core.network.dto.CreateDriverVehicleResponseDto
import com.juko.app.core.network.dto.DriverVehicleDto
import com.juko.app.core.network.dto.RetrieveVehicleDetailResponseDto
import com.juko.app.core.network.dto.UpdateVehicleDetailResponseDto
import com.juko.app.core.network.dto.UpdateDriverDetailResponseDto
import com.juko.app.core.network.dto.DriverDetailDto
import com.juko.app.core.network.dto.RetrieveUserResponseDto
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
import io.ktor.client.request.post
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

    init {
        com.juko.app.core.data.AuthStateManager.registerOnLogoutListener {
            clearCache()
        }
    }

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
                        DriverProfileManager.driverDetailId = driver.id
                        DriverProfileManager.drivingLicenseNumber = driver.drivingLicenseNumber ?: ""
                        DriverProfileManager.isVerified = driver.isVerified
                        DriverProfileManager.avgRating = driver.avgRating?.takeIf { it.isNotBlank() && it != ".0" } ?: "5.0"
                        DriverProfileManager.totalCompletedRides = driver.totalCompletedRides

                        val resolvedFront = driver.drivingLicenseFrontImage?.takeIf { it.isNotBlank() }?.let { img ->
                            if (img.startsWith("http://") || img.startsWith("https://")) img
                            else "${appConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                        }
                        val resolvedBack = driver.drivingLicenseBackImage?.takeIf { it.isNotBlank() }?.let { img ->
                            if (img.startsWith("http://") || img.startsWith("https://")) img
                            else "${appConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                        }
                        DriverProfileManager.frontLicenceUri = resolvedFront
                        DriverProfileManager.backLicenceUri = resolvedBack
                    } else {
                        DriverProfileManager.isDriver = false
                        DriverProfileManager.driverDetailId = null
                        DriverProfileManager.drivingLicenseNumber = ""
                        DriverProfileManager.isVerified = false
                        DriverProfileManager.avgRating = "0.0"
                        DriverProfileManager.totalCompletedRides = 0
                        DriverProfileManager.frontLicenceUri = null
                        DriverProfileManager.backLicenceUri = null
                    }

                    DriverProfileManager.vehicles = userData.driverVehicles.map { it.toDomain(appConfig.baseUrl) }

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

    override suspend fun createDriverDetails(
        drivingLicenseNumber: String,
        frontImage: ProfileImageData?,
        backImage: ProfileImageData?,
        frontImageUri: String?,
        backImageUri: String?
    ): Result<DriverDetailDto> {
        return try {
            val token = tokenManager.getAccessToken()
            val hasBinaryImages = (frontImage != null && frontImage.bytes.isNotEmpty()) ||
                    (backImage != null && backImage.bytes.isNotEmpty())

            val response = if (hasBinaryImages) {
                println("[ProfileAPI] --> POST (multipart/form-data) ${appConfig.baseUrl}/v1/drivers/driver-details/create/")
                httpClient.submitFormWithBinaryData(
                    url = "${appConfig.baseUrl}/v1/drivers/driver-details/create/",
                    formData = formData {
                        if (drivingLicenseNumber.isNotBlank()) {
                            append("driving_license_number", drivingLicenseNumber.trim())
                        }
                        if (frontImage != null && frontImage.bytes.isNotEmpty()) {
                            append(
                                key = "driving_license_front_image",
                                value = frontImage.bytes,
                                headers = Headers.build {
                                    append(HttpHeaders.ContentType, frontImage.mimeType)
                                    append(HttpHeaders.ContentDisposition, "filename=\"${frontImage.fileName}\"")
                                }
                            )
                        } else if (!frontImageUri.isNullOrBlank()) {
                            append("driving_license_front_image", frontImageUri.trim())
                        }

                        if (backImage != null && backImage.bytes.isNotEmpty()) {
                            append(
                                key = "driving_license_back_image",
                                value = backImage.bytes,
                                headers = Headers.build {
                                    append(HttpHeaders.ContentType, backImage.mimeType)
                                    append(HttpHeaders.ContentDisposition, "filename=\"${backImage.fileName}\"")
                                }
                            )
                        } else if (!backImageUri.isNullOrBlank()) {
                            append("driving_license_back_image", backImageUri.trim())
                        }
                    }
                ) {
                    method = HttpMethod.Post
                    header("Product", "ride_sharing")
                    header("X-Product", "ride_sharing")
                    header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                    if (!token.isNullOrBlank()) {
                        header("Authorization", "Bearer $token")
                    }
                }
            } else {
                println("[ProfileAPI] --> POST (application/json) ${appConfig.baseUrl}/v1/drivers/driver-details/create/")
                val jsonBody = buildJsonObject {
                    if (drivingLicenseNumber.isNotBlank()) {
                        put("driving_license_number", drivingLicenseNumber.trim())
                    }
                    if (!frontImageUri.isNullOrBlank()) {
                        put("driving_license_front_image", frontImageUri.trim())
                    }
                    if (!backImageUri.isNullOrBlank()) {
                        put("driving_license_back_image", backImageUri.trim())
                    }
                }
                println("[ProfileAPI] Request Body: $jsonBody")

                httpClient.post("${appConfig.baseUrl}/v1/drivers/driver-details/create/") {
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

            if (response.status.isSuccess() || statusCode == 201) {
                val json = Json { ignoreUnknownKeys = true; isLenient = true }
                val detailResponse = json.decodeFromString<CreateDriverDetailResponseDto>(responseText)
                val driverData = detailResponse.data

                if (driverData != null) {
                    val resolvedFront = driverData.drivingLicenseFrontImage?.takeIf { it.isNotBlank() }?.let { img ->
                        if (img.startsWith("http://") || img.startsWith("https://")) img
                        else "${appConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                    }
                    val resolvedBack = driverData.drivingLicenseBackImage?.takeIf { it.isNotBlank() }?.let { img ->
                        if (img.startsWith("http://") || img.startsWith("https://")) img
                        else "${appConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                    }

                    // Sync with DriverProfileManager
                    DriverProfileManager.isDriver = true
                    DriverProfileManager.driverDetailId = driverData.id
                    DriverProfileManager.drivingLicenseNumber = driverData.drivingLicenseNumber ?: drivingLicenseNumber
                    DriverProfileManager.frontLicenceUri = resolvedFront ?: driverData.drivingLicenseFrontImage
                    DriverProfileManager.backLicenceUri = resolvedBack ?: driverData.drivingLicenseBackImage
                    DriverProfileManager.isVerified = driverData.isVerified
                    DriverProfileManager.avgRating = driverData.avgRating?.takeIf { it.isNotBlank() && it != ".0" } ?: "5.0"
                    DriverProfileManager.totalCompletedRides = driverData.totalCompletedRides

                    // Update cachedProfile if present
                    cachedProfile?.let { curr ->
                        cachedProfile = curr.copy(
                            driverDetail = driverData
                        )
                    }

                    Result.success(driverData)
                } else {
                    Result.failure(Exception("Failed to parse driver details response"))
                }
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            println("[ProfileAPI] Create driver details exception: ${e.message}")
            Result.failure(Exception(e.message ?: "Failed to create driver details"))
        }
    }

    override suspend fun updateDriverDetails(
        id: Int,
        drivingLicenseNumber: String,
        frontImage: ProfileImageData?,
        backImage: ProfileImageData?,
        frontImageUri: String?,
        backImageUri: String?
    ): Result<DriverDetailDto> {
        return try {
            val token = tokenManager.getAccessToken()
            val hasBinaryImages = (frontImage != null && frontImage.bytes.isNotEmpty()) ||
                    (backImage != null && backImage.bytes.isNotEmpty())

            val response = if (hasBinaryImages) {
                println("[ProfileAPI] --> PUT (multipart/form-data) ${appConfig.baseUrl}/v1/drivers/driver-details/update/$id/")
                httpClient.submitFormWithBinaryData(
                    url = "${appConfig.baseUrl}/v1/drivers/driver-details/update/$id/",
                    formData = formData {
                        if (drivingLicenseNumber.isNotBlank()) {
                            append("driving_license_number", drivingLicenseNumber.trim())
                        }
                        if (frontImage != null && frontImage.bytes.isNotEmpty()) {
                            append(
                                key = "driving_license_front_image",
                                value = frontImage.bytes,
                                headers = Headers.build {
                                    append(HttpHeaders.ContentType, frontImage.mimeType)
                                    append(HttpHeaders.ContentDisposition, "filename=\"${frontImage.fileName}\"")
                                }
                            )
                        } else if (!frontImageUri.isNullOrBlank()) {
                            append("driving_license_front_image", frontImageUri.trim())
                        }

                        if (backImage != null && backImage.bytes.isNotEmpty()) {
                            append(
                                key = "driving_license_back_image",
                                value = backImage.bytes,
                                headers = Headers.build {
                                    append(HttpHeaders.ContentType, backImage.mimeType)
                                    append(HttpHeaders.ContentDisposition, "filename=\"${backImage.fileName}\"")
                                }
                            )
                        } else if (!backImageUri.isNullOrBlank()) {
                            append("driving_license_back_image", backImageUri.trim())
                        }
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
                println("[ProfileAPI] --> PUT (application/json) ${appConfig.baseUrl}/v1/drivers/driver-details/update/$id/")
                val jsonBody = buildJsonObject {
                    if (drivingLicenseNumber.isNotBlank()) {
                        put("driving_license_number", drivingLicenseNumber.trim())
                    }
                    if (!frontImageUri.isNullOrBlank()) {
                        put("driving_license_front_image", frontImageUri.trim())
                    }
                    if (!backImageUri.isNullOrBlank()) {
                        put("driving_license_back_image", backImageUri.trim())
                    }
                }
                println("[ProfileAPI] Request Body: $jsonBody")

                httpClient.put("${appConfig.baseUrl}/v1/drivers/driver-details/update/$id/") {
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

            if (response.status.isSuccess() || statusCode == 200) {
                val json = Json { ignoreUnknownKeys = true; isLenient = true }
                val detailResponse = json.decodeFromString<UpdateDriverDetailResponseDto>(responseText)
                val driverData = detailResponse.data

                if (driverData != null) {
                    val resolvedFront = driverData.drivingLicenseFrontImage?.takeIf { it.isNotBlank() }?.let { img ->
                        if (img.startsWith("http://") || img.startsWith("https://")) img
                        else "${appConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                    }
                    val resolvedBack = driverData.drivingLicenseBackImage?.takeIf { it.isNotBlank() }?.let { img ->
                        if (img.startsWith("http://") || img.startsWith("https://")) img
                        else "${appConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                    }

                    // Sync with DriverProfileManager
                    DriverProfileManager.isDriver = true
                    DriverProfileManager.driverDetailId = driverData.id ?: id
                    DriverProfileManager.drivingLicenseNumber = driverData.drivingLicenseNumber ?: drivingLicenseNumber
                    DriverProfileManager.frontLicenceUri = resolvedFront ?: driverData.drivingLicenseFrontImage
                    DriverProfileManager.backLicenceUri = resolvedBack ?: driverData.drivingLicenseBackImage
                    DriverProfileManager.isVerified = driverData.isVerified
                    DriverProfileManager.avgRating = driverData.avgRating?.takeIf { it.isNotBlank() && it != ".0" } ?: "5.0"
                    DriverProfileManager.totalCompletedRides = driverData.totalCompletedRides

                    // Update cachedProfile if present
                    cachedProfile?.let { curr ->
                        cachedProfile = curr.copy(
                            driverDetail = driverData
                        )
                    }

                    Result.success(driverData)
                } else {
                    Result.failure(Exception("Failed to parse updated driver details response"))
                }
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            println("[ProfileAPI] Update driver details exception: ${e.message}")
            Result.failure(Exception(e.message ?: "Failed to update driver details"))
        }
    }

    override suspend fun createDriverVehicle(
        plateNumber: String,
        seatsCapacity: Int,
        name: String,
        hasRoofRack: Boolean,
        images: List<String>,
        imageFiles: List<ProfileImageData>
    ): Result<DriverVehicleDto> {
        return try {
            val token = tokenManager.getAccessToken()
            val hasBinaryImages = imageFiles.any { it.bytes.isNotEmpty() }

            val response = if (hasBinaryImages) {
                println("[ProfileAPI] --> POST (multipart/form-data) ${appConfig.baseUrl}/v1/drivers/vehicle-details/create/")
                httpClient.submitFormWithBinaryData(
                    url = "${appConfig.baseUrl}/v1/drivers/vehicle-details/create/",
                    formData = formData {
                        append("plate_number", plateNumber.trim())
                        append("seats_capacity", seatsCapacity.toString())
                        append("name", name.trim())
                        append("has_roof_rack", hasRoofRack.toString())
                        imageFiles.forEach { img ->
                            if (img.bytes.isNotEmpty()) {
                                append(
                                    key = "images",
                                    value = img.bytes,
                                    headers = Headers.build {
                                        append(HttpHeaders.ContentType, img.mimeType)
                                        append(HttpHeaders.ContentDisposition, "filename=\"${img.fileName}\"")
                                    }
                                )
                            }
                        }
                    }
                ) {
                    method = HttpMethod.Post
                    header("Product", "ride_sharing")
                    header("X-Product", "ride_sharing")
                    header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                    if (!token.isNullOrBlank()) {
                        header("Authorization", "Bearer $token")
                    }
                }
            } else {
                println("[ProfileAPI] --> POST (application/json) ${appConfig.baseUrl}/v1/drivers/vehicle-details/create/")
                val jsonBody = buildJsonObject {
                    put("plate_number", plateNumber.trim())
                    put("seats_capacity", seatsCapacity)
                    put("name", name.trim())
                    put("has_roof_rack", hasRoofRack)
                }
                println("[ProfileAPI] Request Body: $jsonBody")

                httpClient.post("${appConfig.baseUrl}/v1/drivers/vehicle-details/create/") {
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

            if (response.status.isSuccess() || statusCode == 201) {
                val json = Json { ignoreUnknownKeys = true; isLenient = true }
                val detailResponse = json.decodeFromString<CreateDriverVehicleResponseDto>(responseText)
                val vehicleData = detailResponse.data

                if (vehicleData != null) {
                    val domainItem = vehicleData.toDomain(appConfig.baseUrl)
                    val newVehicleItem = if (domainItem.photos.isEmpty() && images.isNotEmpty()) {
                        domainItem.copy(photos = images, imageUrl = images.firstOrNull())
                    } else {
                        domainItem
                    }
                    // Sync DriverProfileManager.vehicles
                    val currentVehicles = DriverProfileManager.vehicles.toMutableList()
                    val existingIndex = currentVehicles.indexOfFirst { it.id == newVehicleItem.id || it.plateNumber == newVehicleItem.plateNumber }
                    if (existingIndex >= 0) {
                        currentVehicles[existingIndex] = newVehicleItem
                    } else {
                        currentVehicles.add(newVehicleItem)
                    }
                    DriverProfileManager.vehicles = currentVehicles

                    // Update cachedProfile if present
                    cachedProfile?.let { curr ->
                        val updatedVehicles = curr.driverVehicles.toMutableList()
                        val vIdx = updatedVehicles.indexOfFirst { it.id == vehicleData.id || it.plateNumber == vehicleData.plateNumber }
                        if (vIdx >= 0) {
                            updatedVehicles[vIdx] = vehicleData
                        } else {
                            updatedVehicles.add(vehicleData)
                        }
                        cachedProfile = curr.copy(driverVehicles = updatedVehicles)
                    }

                    Result.success(vehicleData)
                } else {
                    Result.failure(Exception("Failed to parse vehicle details response"))
                }
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            println("[ProfileAPI] Create driver vehicle exception: ${e.message}")
            Result.failure(Exception(e.message ?: "Failed to create vehicle"))
        }
    }

    override suspend fun getDriverVehicle(vehicleId: Int): Result<DriverVehicleDto> {
        return try {
            val token = tokenManager.getAccessToken()
            println("[ProfileAPI] --> GET ${appConfig.baseUrl}/v1/drivers/vehicle-details/retrieve/$vehicleId/")

            val response = httpClient.get("${appConfig.baseUrl}/v1/drivers/vehicle-details/retrieve/$vehicleId/") {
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
                val retrieveResponse = json.decodeFromString<RetrieveVehicleDetailResponseDto>(responseText)
                val vehicleData = retrieveResponse.data
                if (vehicleData != null) {
                    Result.success(vehicleData)
                } else {
                    Result.failure(Exception("Vehicle details data is empty"))
                }
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            println("[ProfileAPI] Retrieve vehicle exception: ${e.message}")
            Result.failure(Exception(e.message ?: "Failed to retrieve vehicle details"))
        }
    }

    override suspend fun updateDriverVehicle(
        id: Int,
        plateNumber: String,
        seatsCapacity: Int,
        name: String,
        hasRoofRack: Boolean,
        images: List<String>,
        imageFiles: List<ProfileImageData>
    ): Result<DriverVehicleDto> {
        return try {
            val token = tokenManager.getAccessToken()
            val hasBinaryImages = imageFiles.any { it.bytes.isNotEmpty() }

            val response = if (hasBinaryImages) {
                println("[ProfileAPI] --> PUT (multipart/form-data) ${appConfig.baseUrl}/v1/drivers/vehicle-details/update/$id/")
                httpClient.submitFormWithBinaryData(
                    url = "${appConfig.baseUrl}/v1/drivers/vehicle-details/update/$id/",
                    formData = formData {
                        append("plate_number", plateNumber.trim())
                        append("seats_capacity", seatsCapacity.toString())
                        append("name", name.trim())
                        append("has_roof_rack", hasRoofRack.toString())
                        imageFiles.forEach { img ->
                            if (img.bytes.isNotEmpty()) {
                                append(
                                    key = "images",
                                    value = img.bytes,
                                    headers = Headers.build {
                                        append(HttpHeaders.ContentType, img.mimeType)
                                        append(HttpHeaders.ContentDisposition, "filename=\"${img.fileName}\"")
                                    }
                                )
                            }
                        }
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
                println("[ProfileAPI] --> PUT (application/json) ${appConfig.baseUrl}/v1/drivers/vehicle-details/update/$id/")
                val jsonBody = buildJsonObject {
                    put("plate_number", plateNumber.trim())
                    put("seats_capacity", seatsCapacity)
                    put("name", name.trim())
                    put("has_roof_rack", hasRoofRack)
                }
                println("[ProfileAPI] Request Body: $jsonBody")

                httpClient.put("${appConfig.baseUrl}/v1/drivers/vehicle-details/update/$id/") {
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

            if (response.status.isSuccess() || statusCode in 200..201) {
                val json = Json { ignoreUnknownKeys = true; isLenient = true }
                val detailResponse = json.decodeFromString<UpdateVehicleDetailResponseDto>(responseText)
                val vehicleData = detailResponse.data

                if (vehicleData != null) {
                    val domainItem = vehicleData.toDomain(appConfig.baseUrl)
                    val updatedVehicleItem = if (domainItem.photos.isEmpty() && images.isNotEmpty()) {
                        domainItem.copy(photos = images, imageUrl = images.firstOrNull())
                    } else {
                        domainItem
                    }
                    // Sync DriverProfileManager.vehicles
                    val currentVehicles = DriverProfileManager.vehicles.toMutableList()
                    val existingIndex = currentVehicles.indexOfFirst { it.id == updatedVehicleItem.id || it.plateNumber == updatedVehicleItem.plateNumber }
                    if (existingIndex >= 0) {
                        currentVehicles[existingIndex] = updatedVehicleItem
                    } else {
                        currentVehicles.add(updatedVehicleItem)
                    }
                    DriverProfileManager.vehicles = currentVehicles

                    // Update cachedProfile if present
                    cachedProfile?.let { curr ->
                        val updatedVehicles = curr.driverVehicles.toMutableList()
                        val vIdx = updatedVehicles.indexOfFirst { it.id == vehicleData.id || it.plateNumber == vehicleData.plateNumber }
                        if (vIdx >= 0) {
                            updatedVehicles[vIdx] = vehicleData
                        } else {
                            updatedVehicles.add(vehicleData)
                        }
                        cachedProfile = curr.copy(driverVehicles = updatedVehicles)
                    }

                    Result.success(vehicleData)
                } else {
                    Result.failure(Exception("Failed to parse updated vehicle details response"))
                }
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            println("[ProfileAPI] Update driver vehicle exception: ${e.message}")
            Result.failure(Exception(e.message ?: "Failed to update vehicle"))
        }
    }

    override suspend fun deleteDriverVehicle(vehicleId: Int): Result<Unit> {
        return try {
            val token = tokenManager.getAccessToken()
            println("[ProfileAPI] --> DELETE ${appConfig.baseUrl}/v1/drivers/vehicle-details/delete/$vehicleId/")

            val response = httpClient.delete("${appConfig.baseUrl}/v1/drivers/vehicle-details/delete/$vehicleId/") {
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

            if (response.status.isSuccess() || statusCode in 200..204) {
                // Remove from DriverProfileManager.vehicles
                val currentVehicles = DriverProfileManager.vehicles.filterNot { 
                    it.id == vehicleId.toString()
                }
                DriverProfileManager.vehicles = currentVehicles

                // Update cachedProfile if present
                cachedProfile?.let { curr ->
                    val updatedVehicles = curr.driverVehicles.filterNot { it.id == vehicleId }
                    cachedProfile = curr.copy(driverVehicles = updatedVehicles)
                }

                Result.success(Unit)
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            println("[ProfileAPI] Delete driver vehicle exception: ${e.message}")
            Result.failure(Exception(e.message ?: "Failed to delete vehicle"))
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
                com.juko.app.core.data.AuthStateManager.clearSessionAsync()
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
