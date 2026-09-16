package com.juko.app.core.data.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.RideStateManager
import com.juko.app.core.domain.repository.BookingRepository
import com.juko.app.core.model.BookingRequestModel
import com.juko.app.core.model.CustomerBookingModel
import com.juko.app.core.model.HistoryRideModel
import com.juko.app.core.network.dto.BookingActionRequestDto
import com.juko.app.core.network.dto.CreateBookingRequestDto
import com.juko.app.core.network.dto.CreateReviewRequestDto
import com.juko.app.core.network.dto.CustomerBookingDto
import com.juko.app.core.network.dto.toDomain
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.flow.StateFlow

/**
 * Repository implementation for managing passenger bookings, driver requests, and ride reviews.
 * Connects to Ktor HTTP endpoints with automatic RideStateManager synchronization.
 */
class BookingRepositoryImpl(
    private val httpClient: HttpClient,
    private val appConfig: AppConfig = AppConfig
) : BookingRepository {

    override val customerBookings: StateFlow<List<CustomerBookingModel>> = RideStateManager.customerBookings
    override val bookingRequests: StateFlow<List<BookingRequestModel>> = RideStateManager.bookingRequests
    override val rideHistory: StateFlow<List<HistoryRideModel>> = RideStateManager.rideHistory
    override val selectedRidesTab: StateFlow<Int> = RideStateManager.selectedRidesTab

    override fun selectRidesTab(tabIndex: Int) {
        RideStateManager.selectRidesTab(tabIndex)
    }

    override suspend fun getCustomerBookings(): List<CustomerBookingModel> {
        return try {
            val response = httpClient.get("${appConfig.baseUrl}/api/v1/bookings")
            val dtos: List<CustomerBookingDto> = response.body()
            dtos.map { it.toDomain() }
        } catch (e: Exception) {
            RideStateManager.customerBookings.value
        }
    }

    override suspend fun getBookingById(bookingId: String): CustomerBookingModel? {
        return try {
            val response = httpClient.get("${appConfig.baseUrl}/api/v1/bookings/$bookingId")
            val dto: CustomerBookingDto = response.body()
            dto.toDomain()
        } catch (e: Exception) {
            RideStateManager.getBookingById(bookingId)
        }
    }

    override suspend fun bookRide(
        rideId: String,
        pickupStopIndex: Int,
        seats: Int,
        isFrontSeat: Boolean,
        isWindowSeat: Boolean,
        passengerName: String
    ): Result<CustomerBookingModel> {
        val localResult = RideStateManager.bookRide(
            rideId = rideId,
            pickupStopIndex = pickupStopIndex,
            seats = seats,
            isFrontSeat = isFrontSeat,
            isWindowSeat = isWindowSeat,
            passengerName = passengerName
        )

        if (localResult.isSuccess) {
            val booking = localResult.getOrThrow()
            try {
                // Server calculates total fare based on ride_id, boarding_stop, and seats
                val requestDto = CreateBookingRequestDto(
                    rideId = rideId,
                    boardingStop = booking.boardingStop,
                    seats = seats
                )
                httpClient.post("${appConfig.baseUrl}/api/v1/rides/$rideId/book") {
                    contentType(ContentType.Application.Json)
                    setBody(requestDto)
                }
            } catch (_: Exception) {}
        }

        return localResult
    }

    override suspend fun cancelBooking(bookingId: String): Boolean {
        val cancelled = RideStateManager.cancelBooking(bookingId)
        try {
            val requestDto = BookingActionRequestDto(action = "CANCEL")
            httpClient.post("${appConfig.baseUrl}/api/v1/bookings/$bookingId/cancel") {
                contentType(ContentType.Application.Json)
                setBody(requestDto)
            }
        } catch (_: Exception) {}
        return cancelled
    }

    override suspend fun acceptRequest(requestId: String): Boolean {
        val accepted = RideStateManager.acceptRequest(requestId)
        try {
            val requestDto = BookingActionRequestDto(action = "ACCEPT")
            httpClient.post("${appConfig.baseUrl}/api/v1/bookings/requests/$requestId/action") {
                contentType(ContentType.Application.Json)
                setBody(requestDto)
            }
        } catch (_: Exception) {}
        return accepted
    }

    override suspend fun rejectRequest(requestId: String): Boolean {
        val rejected = RideStateManager.rejectRequest(requestId)
        try {
            val requestDto = BookingActionRequestDto(action = "REJECT")
            httpClient.post("${appConfig.baseUrl}/api/v1/bookings/requests/$requestId/action") {
                contentType(ContentType.Application.Json)
                setBody(requestDto)
            }
        } catch (_: Exception) {}
        return rejected
    }

    override suspend fun submitReview(rideId: String, rating: Int, comment: String): Boolean {
        val reviewed = RideStateManager.submitReview(rideId, rating, comment)
        try {
            val requestDto = CreateReviewRequestDto(
                rideId = rideId,
                rating = rating,
                comment = comment
            )
            httpClient.post("${appConfig.baseUrl}/api/v1/reviews") {
                contentType(ContentType.Application.Json)
                setBody(requestDto)
            }
        } catch (_: Exception) {}
        return reviewed
    }
}
