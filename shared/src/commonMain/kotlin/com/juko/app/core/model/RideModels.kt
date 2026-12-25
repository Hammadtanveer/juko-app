package com.juko.app.core.model

import kotlinx.serialization.Serializable

/**
 * Domain model for a customer's confirmed booking as a passenger.
 */
@Serializable
data class CustomerBookingModel(
    val id: String,
    val rideId: String = "",
    val origin: String,
    val boardingStop: String,
    val destination: String,
    val departureDate: String,
    val departureTime: String,
    val arrivalTime: String = "",
    val driverName: String,
    val driverAvatar: String?,
    val vehicleName: String,
    val seatsBooked: Int,
    val totalFare: Int,
    val boardingPin: String = "",
    val status: String = "Confirmed",
    val driverId: Int = 0
)

/**
 * Passenger entry on a driver's published ride, categorized by boarding stop.
 */
@Serializable
data class PassengerEntry(
    val id: String = "",
    val name: String,
    val boardingStop: String,
    val seats: Int,
    val totalFare: Int = 0,
    val phone: String = "",
    val avatar: String? = null,
    val status: String = "Confirmed",
    val bookingStatus: Int = 2,
    val destination: String = "",
    val customerId: Int = 0,
    val rideId: Int = 0
)

/**
 * Domain model for a ride published by a driver/host.
 */
@Serializable
data class PublishedRideModel(
    val id: String,
    val origin: String,
    val destination: String,
    val intermediateStops: List<String> = emptyList(),
    val dateTime: String,
    val departureTime: String = "08:00 AM",
    val departureDate: String = "Today",
    val status: String = "Active", // "Active", "Draft", "Completed", "Cancelled"
    val filledSeats: Int = 0,
    val totalSeats: Int = 4,
    val pricePerSeat: Int = 450,
    val vehicleName: String = "Car",
    val driverName: String = "Driver",
    val driverAvatar: String? = null,
    val driverRating: Double = 4.8,
    val routeLocations: List<RouteLocation> = emptyList(),
    val destinationPrices: Map<String, Int> = emptyMap(),
    val passengersList: List<PassengerEntry> = emptyList(),
    val isDriverVerified: Boolean = true,
    val departureDistanceKm: Double = 0.5,
    val arrivalDistanceKm: Double = 0.5,
    val durationMinutes: Int = 120,
    val frontSeatIsAvailable: Boolean = true,
    val frontSeatPrice: Int = 0,
    val autoAcceptBooking: Boolean = false,
    val driverId: Int = 0,
    val departureYear: Int? = null,
    val allowFullVehicle: Boolean = false,
    val wholeCarPrice: Int? = null,
    val hasRoofRack: Boolean = false
) {
    val availableSeats: Int get() = (totalSeats - filledSeats).coerceAtLeast(0)
}

/**
 * Domain model for a past completed or cancelled ride in History.
 */
@Serializable
data class HistoryRideModel(
    val id: String,
    val origin: String,
    val destination: String,
    val dateTime: String,
    val price: Int,
    val status: String, // "Completed", "Cancelled"
    val isReviewed: Boolean = false,
    val userSubmittedRating: Int = 0,
    val userRole: String = "PASSENGER", // "PASSENGER" or "DRIVER"
    val reviewComment: String = "",
    val targetUserId: Int? = null,
    val numericRideId: Int? = null
)

/**
 * Presentation model for a search result ride card.
 */
data class SearchRideItem(
    val id: String,
    val departureTime: String,
    val departureLocation: String,
    val viaStops: String,
    val duration: String,
    val arrivalTime: String,
    val arrivalLocation: String,
    val price: Int,
    val driverName: String,
    val driverRating: Double,
    val driverAvatar: String?,
    val seatsLeft: Int,
    val totalSeats: Int = 0,
    val vehicleName: String = "Car",
    val vehicleModel: String = "Car",
    val vehiclePlate: String = "",
    val routeLocations: List<RouteLocation> = emptyList(),
    val initialSelectedStopIndex: Int = 0,
    val isDriverVerified: Boolean = true,
    val departureDistanceKm: Double = 0.5,
    val arrivalDistanceKm: Double = 0.5,
    val durationMinutes: Int = 120,
    val frontSeatIsAvailable: Boolean = true,
    val frontSeatPrice: Int = 0,
    val driverId: Int = 0,
    val destinationPrices: Map<String, Int> = emptyMap(),
    val allowFullVehicle: Boolean = false,
    val wholeCarPrice: Int? = null
)

/** Converts a [PublishedRideModel] retrieved from `/v1/rides/{id}/retrieve/` into a bookable [SearchRideItem]. */
fun PublishedRideModel.toSearchRideItem(): SearchRideItem {
    val firstLocation = routeLocations.firstOrNull { it.isSource } ?: routeLocations.firstOrNull()
    val lastLocation = routeLocations.lastOrNull { it.isDestination } ?: routeLocations.lastOrNull()
    val resolvedDepartureTime = firstLocation?.estimatedTime?.ifBlank { null } ?: departureTime
    val resolvedArrivalTime = lastLocation?.estimatedTime?.ifBlank { null } ?: ""
    val hrs = durationMinutes / 60
    val mins = durationMinutes % 60
    val formattedDuration = when {
        hrs > 0 && mins > 0 -> "${hrs}h ${mins}m"
        hrs > 0 -> "${hrs}h"
        else -> "${mins}m"
    }
    return SearchRideItem(
        id = id,
        departureTime = resolvedDepartureTime,
        departureLocation = origin,
        viaStops = if (intermediateStops.isEmpty()) "Direct" else "Via ${intermediateStops.joinToString(", ")}",
        duration = formattedDuration,
        arrivalTime = resolvedArrivalTime,
        arrivalLocation = destination,
        price = pricePerSeat,
        driverName = driverName,
        driverRating = driverRating,
        driverAvatar = driverAvatar,
        seatsLeft = availableSeats,
        totalSeats = totalSeats,
        vehicleName = vehicleName,
        vehicleModel = vehicleName,
        routeLocations = routeLocations,
        isDriverVerified = isDriverVerified,
        departureDistanceKm = departureDistanceKm,
        arrivalDistanceKm = arrivalDistanceKm,
        durationMinutes = durationMinutes,
        frontSeatIsAvailable = frontSeatIsAvailable,
        frontSeatPrice = frontSeatPrice,
        driverId = driverId,
        destinationPrices = destinationPrices,
        allowFullVehicle = allowFullVehicle,
        wholeCarPrice = wholeCarPrice
    )
}

data class FareEstimate(
    val latitude: Double,
    val longitude: Double,
    val distanceKm: Double,
    val recommendedPrice: Int,
    val minimumPrice: Int,
    val maximumPrice: Int
)
