package com.juko.app.core.network.dto

import com.juko.app.core.model.CustomerBookingModel
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class BookingPointDto(
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null
)

/**
 * Request payload for POST /v1/rides/bookings/create/
 */
@Serializable
data class CreateBookingInputDto(
    @SerialName("ride") val ride: Int,
    @SerialName("seats_booked") val seatsBooked: Int,
    @SerialName("booking_type") val bookingType: Int = 1,
    @SerialName("seat_type") val seatType: Int = 1,
    @SerialName("source") val source: String,
    @SerialName("destination") val destination: String,
    @SerialName("pickup_latitude") val pickupLatitude: String,
    @SerialName("pickup_longitude") val pickupLongitude: String,
    @SerialName("destination_latitude") val destinationLatitude: String,
    @SerialName("destination_longitude") val destinationLongitude: String
)

/**
 * Detailed booking payload returned by backend for Create / Retrieve / Update.
 */
@Serializable
data class BookingDetailOutputDto(
    @SerialName("id") val id: Int = 0,
    @SerialName("source_point") val sourcePoint: BookingPointDto? = null,
    @SerialName("destination_point") val destinationPoint: BookingPointDto? = null,
    @SerialName("uuid") val uuid: String = "",
    @SerialName("seats_booked") val seatsBooked: Int = 1,
    @SerialName("booking_type") val bookingType: Int? = 1,
    @SerialName("seat_type") val seatType: Int? = 1,
    @SerialName("source") val source: String = "",
    @SerialName("destination") val destination: String = "",
    @Serializable(with = LenientStringSerializer::class)
    @SerialName("total_amount") val totalAmount: String? = null,
    @SerialName("booking_status") val bookingStatus: Int? = 1,
    @SerialName("reason") val reason: String? = null,
    @SerialName("payment_mode") val paymentMode: Int? = 1,
    @SerialName("ride") val ride: Int? = null,
    @SerialName("customer") val customer: Int? = null
)

/**
 * Top-level response wrapper for POST /v1/rides/bookings/create/
 */
@Serializable
data class CreateBookingApiResponseDto(
    @SerialName("data") val data: BookingDetailOutputDto? = null,
    @SerialName("errors") val errors: JsonElement? = null
)

fun Int?.toBookingStatusString(): String = when (this) {
    1 -> "Pending"
    2 -> "Confirmed"
    3 -> "Rejected"
    4 -> "Cancelled"
    else -> "Confirmed"
}

fun BookingDetailOutputDto.toDomain(
    rideOriginFallback: String = "",
    rideDestFallback: String = "",
    departureDateFallback: String = "Today",
    departureTimeFallback: String = "08:00 AM",
    driverNameFallback: String = "Alex Rivera",
    driverAvatarFallback: String? = null,
    vehicleNameFallback: String = "Swift Dzire"
): CustomerBookingModel {
    val fareInt = totalAmount?.toDoubleOrNull()?.toInt()
        ?: totalAmount?.toIntOrNull()
        ?: 0
    val pin = if (uuid.isNotBlank()) uuid.takeLast(4).uppercase() else "1234"
    return CustomerBookingModel(
        id = id.toString(),
        rideId = (ride ?: 0).toString(),
        origin = source.ifBlank { rideOriginFallback },
        boardingStop = source.ifBlank { rideOriginFallback },
        destination = destination.ifBlank { rideDestFallback },
        departureDate = departureDateFallback,
        departureTime = departureTimeFallback,
        driverName = driverNameFallback,
        driverAvatar = driverAvatarFallback,
        vehicleName = vehicleNameFallback,
        seatsBooked = seatsBooked,
        totalFare = fareInt,
        boardingPin = pin,
        status = bookingStatus.toBookingStatusString()
    )
}

@Serializable
data class CustomerBookingDto(
    @SerialName("id") val id: String,
    @SerialName("ride_id") val rideId: String = "",
    @SerialName("origin") val origin: String,
    @SerialName("boarding_stop") val boardingStop: String,
    @SerialName("destination") val destination: String,
    @SerialName("departure_date") val departureDate: String,
    @SerialName("departure_time") val departureTime: String,
    @SerialName("driver_name") val driverName: String,
    @SerialName("driver_avatar") val driverAvatar: String? = null,
    @SerialName("vehicle_name") val vehicleName: String,
    @SerialName("seats_booked") val seatsBooked: Int,
    @SerialName("total_fare") val totalFare: Int,
    @SerialName("boarding_pin") val boardingPin: String = "",
    @SerialName("status") val status: String = "Confirmed"
)

@Serializable
data class CreateBookingRequestDto(
    @SerialName("ride_id") val rideId: String,
    @SerialName("boarding_stop") val boardingStop: String,
    @SerialName("seats") val seats: Int
)

@Serializable
data class BookingActionRequestDto(
    @SerialName("action") val action: String, // "ACCEPT", "REJECT", "CANCEL"
    @SerialName("reason") val reason: String? = null
)

// Mappings: CustomerBookingDto <-> CustomerBookingModel
fun CustomerBookingDto.toDomain(): CustomerBookingModel = CustomerBookingModel(
    id = id,
    rideId = rideId,
    origin = origin,
    boardingStop = boardingStop,
    destination = destination,
    departureDate = departureDate,
    departureTime = departureTime,
    driverName = driverName,
    driverAvatar = driverAvatar,
    vehicleName = vehicleName,
    seatsBooked = seatsBooked,
    totalFare = totalFare,
    boardingPin = boardingPin,
    status = status
)

fun CustomerBookingModel.toDto(): CustomerBookingDto = CustomerBookingDto(
    id = id,
    rideId = rideId,
    origin = origin,
    boardingStop = boardingStop,
    destination = destination,
    departureDate = departureDate,
    departureTime = departureTime,
    driverName = driverName,
    driverAvatar = driverAvatar,
    vehicleName = vehicleName,
    seatsBooked = seatsBooked,
    totalFare = totalFare,
    boardingPin = boardingPin,
    status = status
)
