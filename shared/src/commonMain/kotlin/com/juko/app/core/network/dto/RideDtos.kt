package com.juko.app.core.network.dto

import com.juko.app.core.model.PassengerEntry
import com.juko.app.core.model.PublishedRideModel
import com.juko.app.core.model.RouteLocation
import com.juko.app.core.model.SearchRideItem
import com.juko.app.feature.postride.domain.model.RideOffer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RouteLocationDto(
    @SerialName("id") val id: String,
    @SerialName("name") val name: String,
    @SerialName("order") val order: Int,
    @SerialName("is_source") val isSource: Boolean = false,
    @SerialName("is_destination") val isDestination: Boolean = false,
    @SerialName("estimated_time") val estimatedTime: String = "",
    @SerialName("price_from_previous") val priceFromPrevious: Int = 0,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null
)

@Serializable
data class PassengerEntryDto(
    @SerialName("id") val id: String = "",
    @SerialName("name") val name: String,
    @SerialName("boarding_stop") val boardingStop: String,
    @SerialName("seats") val seats: Int,
    @SerialName("total_fare") val totalFare: Int = 0,
    @SerialName("phone") val phone: String = "",
    @SerialName("avatar") val avatar: String? = null
)

@Serializable
data class RideDto(
    @SerialName("id") val id: String,
    @SerialName("driver_id") val driverId: String? = null,
    @SerialName("origin") val origin: String,
    @SerialName("destination") val destination: String,
    @SerialName("intermediate_stops") val intermediateStops: List<String> = emptyList(),
    @SerialName("date_time") val dateTime: String? = null,
    @SerialName("departure_date") val departureDate: String = "Today",
    @SerialName("departure_time") val departureTime: String = "08:00 AM",
    @SerialName("status") val status: String = "Active",
    @SerialName("filled_seats") val filledSeats: Int = 0,
    @SerialName("total_seats") val totalSeats: Int = 4,
    @SerialName("price_per_seat") val pricePerSeat: Int = 450,
    @SerialName("vehicle_name") val vehicleName: String = "Swift Dzire",
    @SerialName("vehicle_model") val vehicleModel: String? = null,
    @SerialName("vehicle_plate") val vehiclePlate: String? = null,
    @SerialName("driver_name") val driverName: String = "Alex Rivera",
    @SerialName("driver_avatar") val driverAvatar: String? = null,
    @SerialName("driver_rating") val driverRating: Double = 4.8,
    @SerialName("is_driver_verified") val isDriverVerified: Boolean = true,
    @SerialName("route_locations") val routeLocations: List<RouteLocationDto> = emptyList(),
    @SerialName("destination_prices") val destinationPrices: Map<String, Int> = emptyMap(),
    @SerialName("passengers") val passengersList: List<PassengerEntryDto> = emptyList(),
    @SerialName("departure_distance_km") val departureDistanceKm: Double = 0.5,
    @SerialName("arrival_distance_km") val arrivalDistanceKm: Double = 0.5,
    @SerialName("duration_minutes") val durationMinutes: Int = 120
)

@Serializable
data class SearchRidesRequestDto(
    @SerialName("from") val from: String,
    @SerialName("to") val to: String,
    @SerialName("date") val date: String? = null,
    @SerialName("passengers") val passengers: Int = 1
)

@Serializable
data class PublishRideRequestDto(
    @SerialName("id") val id: String? = null,
    @SerialName("driver_id") val driverId: String? = null,
    @SerialName("origin") val origin: String,
    @SerialName("destination") val destination: String,
    @SerialName("departure_time") val departureTime: Long,
    @SerialName("price_per_seat") val pricePerSeat: Int,
    @SerialName("available_seats") val availableSeats: Int,
    @SerialName("vehicle_id") val vehicleId: String,
    @SerialName("luggage_allowed") val luggageAllowed: Boolean = true,
    @SerialName("ac_available") val acAvailable: Boolean = true,
    @SerialName("max_two_back_seat") val maxTwoBackSeat: Boolean = true,
    @SerialName("smoking_allowed") val smokingAllowed: Boolean = false,
    @SerialName("pets_allowed") val petsAllowed: Boolean = false,
    @SerialName("notes") val notes: String = "",
    @SerialName("stops") val stops: List<String> = emptyList(),
    @SerialName("origin_latitude") val originLatitude: Double? = null,
    @SerialName("origin_longitude") val originLongitude: Double? = null,
    @SerialName("destination_latitude") val destinationLatitude: Double? = null,
    @SerialName("destination_longitude") val destinationLongitude: Double? = null
)

// Mappings: RouteLocation
fun RouteLocationDto.toDomain(): RouteLocation = RouteLocation(
    id = id,
    name = name,
    order = order,
    isSource = isSource,
    isDestination = isDestination,
    estimatedTime = estimatedTime,
    priceFromPrevious = priceFromPrevious,
    latitude = latitude,
    longitude = longitude
)

fun RouteLocation.toDto(): RouteLocationDto = RouteLocationDto(
    id = id,
    name = name,
    order = order,
    isSource = isSource,
    isDestination = isDestination,
    estimatedTime = estimatedTime,
    priceFromPrevious = priceFromPrevious,
    latitude = latitude,
    longitude = longitude
)

// Mappings: PassengerEntry
fun PassengerEntryDto.toDomain(): PassengerEntry = PassengerEntry(
    id = id,
    name = name,
    boardingStop = boardingStop,
    seats = seats,
    totalFare = totalFare,
    phone = phone,
    avatar = avatar
)

fun PassengerEntry.toDto(): PassengerEntryDto = PassengerEntryDto(
    id = id,
    name = name,
    boardingStop = boardingStop,
    seats = seats,
    totalFare = totalFare,
    phone = phone,
    avatar = avatar
)

// Mappings: RideDto <-> PublishedRideModel
fun RideDto.toPublishedRideModel(): PublishedRideModel = PublishedRideModel(
    id = id,
    origin = origin,
    destination = destination,
    intermediateStops = intermediateStops,
    dateTime = dateTime ?: "$departureDate, $departureTime",
    departureTime = departureTime,
    departureDate = departureDate,
    status = status,
    filledSeats = filledSeats,
    totalSeats = totalSeats,
    pricePerSeat = pricePerSeat,
    vehicleName = vehicleName,
    driverName = driverName,
    driverAvatar = driverAvatar,
    driverRating = driverRating,
    routeLocations = routeLocations.map { it.toDomain() },
    destinationPrices = destinationPrices,
    passengersList = passengersList.map { it.toDomain() },
    isDriverVerified = isDriverVerified,
    departureDistanceKm = departureDistanceKm,
    arrivalDistanceKm = arrivalDistanceKm,
    durationMinutes = durationMinutes
)

fun PublishedRideModel.toDto(): RideDto = RideDto(
    id = id,
    origin = origin,
    destination = destination,
    intermediateStops = intermediateStops,
    dateTime = dateTime,
    departureTime = departureTime,
    departureDate = departureDate,
    status = status,
    filledSeats = filledSeats,
    totalSeats = totalSeats,
    pricePerSeat = pricePerSeat,
    vehicleName = vehicleName,
    driverName = driverName,
    driverAvatar = driverAvatar,
    driverRating = driverRating,
    routeLocations = routeLocations.map { it.toDto() },
    destinationPrices = destinationPrices,
    passengersList = passengersList.map { it.toDto() },
    isDriverVerified = isDriverVerified,
    departureDistanceKm = departureDistanceKm,
    arrivalDistanceKm = arrivalDistanceKm,
    durationMinutes = durationMinutes
)

// Mappings: RideDto -> SearchRideItem
fun RideDto.toSearchRideItem(): SearchRideItem = SearchRideItem(
    id = id,
    departureTime = departureTime,
    departureLocation = origin,
    viaStops = intermediateStops.joinToString(", ").ifBlank { "Direct" },
    duration = "${durationMinutes / 60}h ${durationMinutes % 60}m",
    arrivalTime = "Arrival",
    arrivalLocation = destination,
    price = pricePerSeat,
    driverName = driverName,
    driverRating = driverRating,
    driverAvatar = driverAvatar,
    seatsLeft = (totalSeats - filledSeats).coerceAtLeast(0),
    vehicleName = vehicleName,
    vehicleModel = vehicleModel ?: vehicleName,
    vehiclePlate = vehiclePlate ?: "DL 01 AB 1234",
    routeLocations = routeLocations.map { it.toDomain() },
    isDriverVerified = isDriverVerified,
    departureDistanceKm = departureDistanceKm,
    arrivalDistanceKm = arrivalDistanceKm,
    durationMinutes = durationMinutes
)

// Mappings: RideOffer -> PublishRideRequestDto
fun RideOffer.toPublishRequestDto(): PublishRideRequestDto = PublishRideRequestDto(
    id = id,
    driverId = driverId,
    origin = origin,
    destination = destination,
    departureTime = departureTime,
    pricePerSeat = pricePerSeat,
    availableSeats = availableSeats,
    vehicleId = vehicleId,
    luggageAllowed = luggageAllowed,
    acAvailable = acAvailable,
    maxTwoBackSeat = maxTwoBackSeat,
    smokingAllowed = smokingAllowed,
    petsAllowed = petsAllowed,
    notes = notes,
    stops = stops,
    originLatitude = originLatitude,
    originLongitude = originLongitude,
    destinationLatitude = destinationLatitude,
    destinationLongitude = destinationLongitude
)
