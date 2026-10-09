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
