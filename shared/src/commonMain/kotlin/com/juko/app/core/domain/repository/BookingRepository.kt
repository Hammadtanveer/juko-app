package com.juko.app.core.domain.repository

import com.juko.app.core.model.BookingRequestModel
import com.juko.app.core.model.CustomerBookingModel
import com.juko.app.core.model.HistoryRideModel
import kotlinx.coroutines.flow.StateFlow

/**
 * Domain repository for managing passenger bookings, incoming requests, and ride history.
 */
interface BookingRepository {
    /**
     * Active bookings booked by the current passenger.
     */
    val customerBookings: StateFlow<List<CustomerBookingModel>>

    /**
     * Pending booking requests awaiting driver action.
     */
    val bookingRequests: StateFlow<List<BookingRequestModel>>

    /**
     * Past completed and cancelled ride history.
     */
    val rideHistory: StateFlow<List<HistoryRideModel>>

    /**
     * Active sub-tab in MyRidesScreen (0: PUBLISH, 1: BOOKING, 2: HISTORY).
     */
    val selectedRidesTab: StateFlow<Int>

    /**
     * Select active sub-tab in MyRidesScreen.
     */
    fun selectRidesTab(tabIndex: Int)

    /**
     * Fetch customer bookings (GET /v1/rides/bookings/list/).
     */
    suspend fun getCustomerBookings(bookingStatus: List<Int>? = null): List<CustomerBookingModel>

    /**
     * Retrieve a booking by ID.
     */
    suspend fun getBookingById(bookingId: String): CustomerBookingModel?

    /**
     * Get passenger bookings placed on a ride published by the logged-in driver (GET /v1/rides/{id}/driver/bookings/).
     */
    suspend fun getDriverRideBookings(rideId: String, bookingStatus: List<Int>? = null): List<CustomerBookingModel>

    /**
     * Book seats on a published ride.
     */
    suspend fun bookRide(
        rideId: String,
        pickupStopIndex: Int,
        seats: Int,
        isFrontSeat: Boolean = false,
        isWindowSeat: Boolean = false,
        passengerName: String = "Passenger",
        source: String? = null,
        destination: String? = null,
        pickupLatitude: Double? = null,
        pickupLongitude: Double? = null,
        destinationLatitude: Double? = null,
        destinationLongitude: Double? = null,
        bookingType: Int = 1,
        driverName: String? = null,
        driverAvatar: String? = null,
        vehicleName: String? = null,
        departureDate: String? = null,
        departureTime: String? = null,
        driverId: Int = 0,
        isFrontSeatAvailable: Boolean = true
    ): Result<CustomerBookingModel>

    /**
     * Cancel an existing customer booking.
     */
    suspend fun cancelBooking(bookingId: String, reason: String? = null): Boolean

    /**
     * Accept a pending booking request.
     */
    suspend fun acceptRequest(requestId: String): Boolean

    /**
     * Reject a pending booking request.
     */
    suspend fun rejectRequest(requestId: String, reason: String? = null): Boolean

    /**
     * Submit a rating and review for a completed ride.
     * Hits POST /v1/feedbacks/ratings/create/
     */
    suspend fun submitReview(
        rideId: String,
        rating: Int,
        comment: String,
        ratingToId: Int? = null,
        actionBy: Int? = null
    ): Boolean

    /**
     * Fetch user ratings & reviews from GET /v1/feedbacks/ratings/list/.
     */
    suspend fun getRatings(
        page: Int = 1,
        pageSize: Int = 20,
        rideId: Int? = null,
        ratingToId: Int? = null
    ): List<com.juko.app.feature.sidebar.presentation.UserReviewItem>
}
