package com.juko.app.core.network.dto

import com.juko.app.feature.profile.presentation.VehicleItem
import com.juko.app.feature.sidebar.presentation.UserReviewItem
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class VehicleDto(
    @SerialName("id") val id: String,
    @SerialName("brand") val brand: String = "",
    @SerialName("model") val model: String,
    @SerialName("plate_number") val plateNumber: String,
    @SerialName("seating_capacity") val seatingCapacity: Int = 5,
    @SerialName("photos") val photos: List<String> = emptyList(),
    @SerialName("image_url") val imageUrl: String? = photos.firstOrNull()
)

@Serializable
data class ReviewDto(
    @SerialName("id") val id: String,
    @SerialName("reviewer_name") val reviewerName: String,
    @SerialName("reviewer_avatar") val reviewerAvatar: String? = null,
    @SerialName("role") val role: String = "Passenger",
    @SerialName("route") val route: String,
    @SerialName("rating") val rating: Int,
    @SerialName("date") val date: String,
    @SerialName("comment") val comment: String
)

@Serializable
data class CreateReviewRequestDto(
    @SerialName("ride_id") val rideId: String,
    @SerialName("rating") val rating: Int,
    @SerialName("comment") val comment: String
)

// Mappings: VehicleDto <-> VehicleItem
fun VehicleDto.toDomain(): VehicleItem = VehicleItem(
    id = id,
    brand = brand,
    model = model,
    plateNumber = plateNumber,
    seatingCapacity = seatingCapacity,
    photos = photos,
    imageUrl = imageUrl ?: photos.firstOrNull()
)

fun VehicleItem.toDto(): VehicleDto = VehicleDto(
    id = id,
    brand = brand,
    model = model,
    plateNumber = plateNumber,
    seatingCapacity = seatingCapacity,
    photos = photos,
    imageUrl = imageUrl
)

// Mappings: ReviewDto <-> UserReviewItem
fun ReviewDto.toDomain(): UserReviewItem = UserReviewItem(
    id = id,
    reviewerName = reviewerName,
    reviewerAvatar = reviewerAvatar,
    role = role,
    route = route,
    rating = rating,
    date = date,
    comment = comment
)

fun UserReviewItem.toDto(): ReviewDto = ReviewDto(
    id = id,
    reviewerName = reviewerName,
    reviewerAvatar = reviewerAvatar,
    role = role,
    route = route,
    rating = rating,
    date = date,
    comment = comment
)

@Serializable
data class RetrieveUserResponseDto(
    @SerialName("data") val data: UserProfileDto? = null,
    @SerialName("errors") val errors: JsonElement? = null
)

@Serializable
data class UserProfileDto(
    @SerialName("id") val id: Int,
    @SerialName("name") val name: String,
    @SerialName("email") val email: String,
    @SerialName("phone_number") val phoneNumber: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("profile_image") val profileImage: String? = null,
    @SerialName("date_created") val dateCreated: String? = null,
    @SerialName("driver_detail") val driverDetail: DriverDetailDto? = null,
    @SerialName("driver_vehicles") val driverVehicles: List<DriverVehicleDto> = emptyList()
)

@Serializable
data class DriverDetailDto(
    @SerialName("id") val id: Int? = null,
    @SerialName("uuid") val uuid: String? = null,
    @SerialName("driving_license_number") val drivingLicenseNumber: String? = null,
    @SerialName("driving_license_front_image") val drivingLicenseFrontImage: String? = null,
    @SerialName("driving_license_back_image") val drivingLicenseBackImage: String? = null,
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("avg_rating") val avgRating: String? = null,
    @SerialName("total_completed_rides") val totalCompletedRides: Int = 0,
    @SerialName("driver") val driver: Int? = null
)

@Serializable
data class CreateDriverDetailRequestDto(
    @SerialName("driving_license_number") val drivingLicenseNumber: String? = null,
    @SerialName("driving_license_front_image") val drivingLicenseFrontImage: String? = null,
    @SerialName("driving_license_back_image") val drivingLicenseBackImage: String? = null
)

@Serializable
data class CreateDriverDetailResponseDto(
    @SerialName("data") val data: DriverDetailDto? = null,
    @SerialName("errors") val errors: JsonElement? = null
)

@Serializable
data class UpdateDriverDetailResponseDto(
    @SerialName("data") val data: DriverDetailDto? = null,
    @SerialName("errors") val errors: JsonElement? = null
)

@Serializable
data class CreateDriverVehicleRequestDto(
    @SerialName("plate_number") val plateNumber: String,
    @SerialName("seats_capacity") val seatsCapacity: Int,
    @SerialName("name") val name: String,
    @SerialName("has_roof_rack") val hasRoofRack: Boolean = false,
    @SerialName("images") val images: List<String> = emptyList()
)

@Serializable
data class CreateDriverVehicleResponseDto(
    @SerialName("data") val data: DriverVehicleDto? = null,
    @SerialName("errors") val errors: JsonElement? = null
)

@Serializable
data class DriverVehicleImageDto(
    @SerialName("id") val id: Int? = null,
    @SerialName("uuid") val uuid: String? = null,
    @SerialName("image") val image: String,
    @SerialName("vehicle") val vehicle: Int? = null
)

@Serializable
data class DriverVehicleDto(
    @SerialName("id") val id: Int? = null,
    @SerialName("uuid") val uuid: String? = null,
    @SerialName("plate_number") val plateNumber: String,
    @SerialName("seats_capacity") val seatsCapacity: Int = 4,
    @SerialName("name") val name: String,
    @SerialName("has_roof_rack") val hasRoofRack: Boolean = false,
    @SerialName("driver") val driver: Int? = null,
    @SerialName("images") val images: List<DriverVehicleImageDto> = emptyList()
)

@Serializable
data class RetrieveVehicleDetailResponseDto(
    @SerialName("data") val data: DriverVehicleDto? = null,
    @SerialName("errors") val errors: JsonElement? = null
)

@Serializable
data class UpdateVehicleDetailResponseDto(
    @SerialName("data") val data: DriverVehicleDto? = null,
    @SerialName("errors") val errors: JsonElement? = null
)

fun DriverVehicleDto.toDomain(baseUrl: String? = null): VehicleItem {
    val parts = name.trim().split(" ", limit = 2)
    val brand = parts.firstOrNull().orEmpty()
    val model = if (parts.size > 1) parts[1] else name
    val effectiveBaseUrl = baseUrl?.takeIf { it.isNotBlank() } ?: com.juko.app.core.config.AppConfig.baseUrl
    val resolvedPhotos = images.map { img ->
        val raw = img.image.trim()
        if (raw.contains("localhost:8000") || raw.contains("127.0.0.1:8000")) {
            val path = raw.substringAfter(":8000")
            "${effectiveBaseUrl.trimEnd('/')}/${path.trimStart('/')}"
        } else if (raw.startsWith("http://") || raw.startsWith("https://") || raw.startsWith("file://") || raw.startsWith("content://")) {
            raw
        } else {
            "${effectiveBaseUrl.trimEnd('/')}/${raw.trimStart('/')}"
        }
    }
    return VehicleItem(
        id = id?.toString() ?: uuid ?: "veh_${plateNumber}",
        brand = brand,
        model = model,
        plateNumber = plateNumber,
        seatingCapacity = seatsCapacity,
        photos = resolvedPhotos,
        imageUrl = resolvedPhotos.firstOrNull()
    )
}

@Serializable
data class UpdateUserResponseDto(
    @SerialName("data") val data: UpdatedUserProfileDto? = null,
    @SerialName("errors") val errors: JsonElement? = null
)

@Serializable
data class UpdatedUserProfileDto(
    @SerialName("id") val id: Int,
    @SerialName("last_login") val lastLogin: String? = null,
    @SerialName("uuid") val uuid: String? = null,
    @SerialName("name") val name: String,
    @SerialName("email") val email: String,
    @SerialName("phone_number") val phoneNumber: String? = null,
    @SerialName("dob") val dob: String? = null,
    @SerialName("gender") val gender: Int? = null,
    @SerialName("profile_image") val profileImage: String? = null,
    @SerialName("is_email_verified") val isEmailVerified: Boolean = false,
    @SerialName("is_phone_number_verified") val isPhoneNumberVerified: Boolean = false,
    @SerialName("is_active") val isActive: Boolean = true
)

