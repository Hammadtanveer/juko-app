package com.juko.app.core.network.dto

import com.juko.app.core.model.CustomerBookingModel
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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

