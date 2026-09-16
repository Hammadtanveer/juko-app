package com.juko.app.core.network.dto

import com.juko.app.core.model.BookingRequestModel
import com.juko.app.core.model.CustomerBookingModel
import com.juko.app.core.model.HistoryRideModel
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
data class BookingRequestDto(
    @SerialName("id") val id: String,
    @SerialName("ride_id") val rideId: String = "",
    @SerialName("passenger_name") val passengerName: String,
    @SerialName("rating") val rating: Double = 4.8,
    @SerialName("rides_count") val ridesCount: Int = 0,
    @SerialName("seats_requested") val seatsRequested: Int = 1,
    @SerialName("distance_away") val distanceAway: String = "1.2 km away",
    @SerialName("pickup_station") val pickupStation: String,
    @SerialName("route_stops") val routeStops: List<String> = emptyList(),
    @SerialName("date") val date: String = "Today",
    @SerialName("time_slot") val timeSlot: String = "08:00 AM",
    @SerialName("is_whole_car") val isWholeCar: Boolean = false,
    @SerialName("seat_preference") val seatPreference: String? = null,
    @SerialName("to_earn") val toEarn: Int,
    @SerialName("fare_breakdown") val fareBreakdown: String? = null,
    @SerialName("time_ago") val timeAgo: String = "Just now",
    @SerialName("avatar_url") val avatarUrl: String? = null
)

@Serializable
data class CreateBookingRequestDto(
    @SerialName("ride_id") val rideId: String,
    @SerialName("boarding_stop") val boardingStop: String,
    @SerialName("seats") val seats: Int,
    @SerialName("total_fare") val totalFare: Int
)

@Serializable
data class BookingActionRequestDto(
    @SerialName("action") val action: String, // "ACCEPT", "REJECT", "CANCEL"
    @SerialName("reason") val reason: String? = null
)

@Serializable
data class HistoryRideDto(
    @SerialName("id") val id: String,
    @SerialName("origin") val origin: String,
    @SerialName("destination") val destination: String,
    @SerialName("date_time") val dateTime: String,
    @SerialName("price") val price: Int,
    @SerialName("status") val status: String, // "Completed", "Cancelled"
    @SerialName("is_reviewed") val isReviewed: Boolean = false,
    @SerialName("user_submitted_rating") val userSubmittedRating: Int = 0,
    @SerialName("user_role") val userRole: String = "PASSENGER",
    @SerialName("review_comment") val reviewComment: String = ""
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

// Mappings: BookingRequestDto <-> BookingRequestModel
fun BookingRequestDto.toDomain(): BookingRequestModel = BookingRequestModel(
    id = id,
    rideId = rideId,
    passengerName = passengerName,
    rating = rating,
    ridesCount = ridesCount,
    seatsRequested = seatsRequested,
    distanceAway = distanceAway,
    pickupStation = pickupStation,
    routeStops = routeStops,
    date = date,
    timeSlot = timeSlot,
    isWholeCar = isWholeCar,
    seatPreference = seatPreference,
    toEarn = toEarn,
    fareBreakdown = fareBreakdown,
    timeAgo = timeAgo,
    avatarUrl = avatarUrl
)

fun BookingRequestModel.toDto(): BookingRequestDto = BookingRequestDto(
    id = id,
    rideId = rideId,
    passengerName = passengerName,
    rating = rating,
    ridesCount = ridesCount,
    seatsRequested = seatsRequested,
    distanceAway = distanceAway,
    pickupStation = pickupStation,
    routeStops = routeStops,
    date = date,
    timeSlot = timeSlot,
    isWholeCar = isWholeCar,
    seatPreference = seatPreference,
    toEarn = toEarn,
    fareBreakdown = fareBreakdown,
    timeAgo = timeAgo,
    avatarUrl = avatarUrl
)

// Mappings: HistoryRideDto <-> HistoryRideModel
fun HistoryRideDto.toDomain(): HistoryRideModel = HistoryRideModel(
    id = id,
    origin = origin,
    destination = destination,
    dateTime = dateTime,
    price = price,
    status = status,
    isReviewed = isReviewed,
    userSubmittedRating = userSubmittedRating,
    userRole = userRole,
    reviewComment = reviewComment
)

fun HistoryRideModel.toDto(): HistoryRideDto = HistoryRideDto(
    id = id,
    origin = origin,
    destination = destination,
    dateTime = dateTime,
    price = price,
    status = status,
    isReviewed = isReviewed,
    userSubmittedRating = userSubmittedRating,
    userRole = userRole,
    reviewComment = reviewComment
)
