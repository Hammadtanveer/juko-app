package com.juko.app.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * ActionByEnum representing who performs the rating action.
 * 1 = Driver, 2 = Customer
 */
object RatingActionBy {
    const val DRIVER = 1
    const val CUSTOMER = 2
}

/**
 * Request payload for POST /v1/feedbacks/ratings/create/
 */
@Serializable
data class CreateRatingRequestDto(
    @SerialName("ride_id") val rideId: Int,
    @SerialName("rating_to_id") val ratingToId: Int,
    @SerialName("action_by") val actionBy: Int, // 1 = Driver, 2 = Customer
    @SerialName("rating") val rating: String,   // decimal string format: e.g. "5.0"
    @SerialName("comment") val comment: String? = null
)

/**
 * Output data model for CreateRatingResponse (POST /v1/feedbacks/ratings/create/)
 */
@Serializable
data class CreateRatingOutputDto(
    @SerialName("id") val id: Int = 0,
    @SerialName("uuid") val uuid: String? = null,
    @SerialName("action_by") val actionBy: Int = 1,
    @SerialName("rating") val rating: String? = null,
    @SerialName("comment") val comment: String? = null,
    @SerialName("ride") val ride: Int = 0,
    @SerialName("rating_by") val ratingBy: Int = 0,
    @SerialName("rating_to") val ratingTo: Int = 0
)

/**
 * Response envelope for POST /v1/feedbacks/ratings/create/
 */
@Serializable
data class CreateRatingResponseDto(
    @SerialName("data") val data: CreateRatingOutputDto? = null,
    @SerialName("errors") val errors: JsonElement? = null,
    @SerialName("message") val message: String? = null
)

/**
 * Output data model for ListRatingResponse (GET /v1/feedbacks/ratings/list/)
 */
@Serializable
data class ListRatingOutputDto(
    @SerialName("id") val id: Int = 0,
    @SerialName("uuid") val uuid: String? = null,
    @SerialName("action_by") val actionBy: Int = 1,
    @SerialName("rating") val rating: String? = null,
    @SerialName("comment") val comment: String? = null,
    @SerialName("ride") val ride: Int = 0,
    @SerialName("rating_by") val ratingBy: Int = 0,
    @SerialName("rating_to") val ratingTo: Int = 0
)

/**
 * Pagination metadata for ListRatingResponse (GET /v1/feedbacks/ratings/list/)
 */
@Serializable
data class ListRatingPaginationDto(
    @SerialName("page") val page: Int = 1,
    @SerialName("page_size") val pageSize: Int = 20,
    @SerialName("total") val total: Int = 0,
    @SerialName("total_pages") val totalPages: Int = 0,
    @SerialName("next") val next: String? = null,
    @SerialName("previous") val previous: String? = null
)

/**
 * Response envelope for GET /v1/feedbacks/ratings/list/
 */
@Serializable
data class ListRatingResponseDto(
    @SerialName("data") val data: List<ListRatingOutputDto>? = null,
    @SerialName("errors") val errors: JsonElement? = null,
    @SerialName("message") val message: String? = null,
    @SerialName("pagination") val pagination: ListRatingPaginationDto? = null
)

/**
 * Convert ListRatingOutputDto to domain UserReviewItem
 */
fun ListRatingOutputDto.toUserReviewItem(): com.juko.app.feature.sidebar.presentation.UserReviewItem {
    val numericRating = rating?.toDoubleOrNull()?.toInt()?.coerceIn(1, 5) ?: 5
    val roleStr = if (actionBy == RatingActionBy.DRIVER) "Driver" else "Passenger"
    return com.juko.app.feature.sidebar.presentation.UserReviewItem(
        id = uuid ?: id.toString(),
        reviewerName = if (ratingBy > 0) "User #$ratingBy" else "Verified Member",
        reviewerAvatar = null,
        role = roleStr,
        route = if (ride > 0) "Ride #$ride" else "Completed Ride",
        rating = numericRating,
        date = "Recent",
        comment = comment?.takeIf { it.isNotBlank() } ?: "Great ride experience!"
    )
}
