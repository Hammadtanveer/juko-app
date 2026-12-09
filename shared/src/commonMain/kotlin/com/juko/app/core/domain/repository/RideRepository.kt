package com.juko.app.core.domain.repository

import com.juko.app.core.location.PlaceLocation
import com.juko.app.core.model.FareEstimate
import com.juko.app.core.model.PublishedRideModel
import kotlinx.coroutines.flow.StateFlow

/**
 * Domain repository for managing driver's published rides.
 */
interface RideRepository {
    /**
     * Reactive state stream of all published rides for the active user.
     */
    val publishedRides: StateFlow<List<PublishedRideModel>>

    /**
     * Fetch all published rides.
     */
    suspend fun getPublishedRides(): List<PublishedRideModel>

    /**
     * Retrieve a specific published ride by its ID.
     */
    suspend fun getRideById(rideId: String): PublishedRideModel?

    /**
     * Publish a new ride (or save as draft).
     */
    suspend fun publishRide(
        origin: String,
        destination: String,
        stops: List<String>,
        departureDate: String = "Today",
        departureTime: String = "08:00 AM",
        arrivalDate: String = "",
        arrivalTime: String = "",
        totalSeats: Int = 4,
        pricePerSeat: Int = 450,
        destinationPrices: Map<String, Int> = emptyMap(),
        vehicleName: String = "Car",
        isDraft: Boolean = false,
        originLocation: PlaceLocation? = null,
        destinationLocation: PlaceLocation? = null,
        pickupLocations: List<PlaceLocation> = emptyList(),
        allowFullVehicle: Boolean = false,
        wholeCarPrice: Int? = null,
        autoAcceptBooking: Boolean = false,
        hasRoofRack: Boolean = false,
        isSeatPreferencesEnabled: Boolean = false,
        frontSeatPrice: Int = 0,
        windowSeatPrice: Int = 0
    ): PublishedRideModel

    /**
     * Update an existing published ride's details.
     */
    suspend fun updatePublishedRide(
        rideId: String,
        origin: String? = null,
        destination: String? = null,
        intermediateStops: List<String>? = null,
        departureDate: String? = null,
        departureTime: String? = null,
        totalSeats: Int? = null,
        pricePerSeat: Int? = null,
        destinationPrices: Map<String, Int>? = null,
        status: Int? = null,
        routeDurationMinutes: Int? = null
    ): Boolean

    /**
     * Cancel a published ride using Update Ride API (PUT /v1/rides/{id}/update/) with status = 5.
     */
    suspend fun cancelPublishedRide(rideId: String): Boolean

    /**
     * Delete or cancel a published ride (delegates to cancelPublishedRide).
     */
    suspend fun deletePublishedRide(rideId: String): Boolean = cancelPublishedRide(rideId)

    /**
     * Estimate recommended, minimum, and maximum per-seat fares for each boarding point to destination.
     */
    suspend fun estimateFares(
        startLocations: List<PlaceLocation>,
        destination: PlaceLocation
    ): List<FareEstimate> = emptyList()
}
