package com.juko.app.core.network.dto

import com.juko.app.feature.profile.presentation.VehicleItem
import com.juko.app.feature.sidebar.presentation.UserReviewItem
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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
data class DriverProfileDto(
    @SerialName("full_name") val fullName: String,
    @SerialName("email") val email: String,
    @SerialName("phone_country_code") val phoneCountryCode: String = "+91",
    @SerialName("phone_number") val phoneNumber: String,
    @SerialName("is_phone_verified") val isPhoneVerified: Boolean = true,
    @SerialName("front_licence_url") val frontLicenceUrl: String? = null,
    @SerialName("back_licence_url") val backLicenceUrl: String? = null,
    @SerialName("vehicles") val vehicles: List<VehicleDto> = emptyList()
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
