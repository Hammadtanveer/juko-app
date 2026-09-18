package com.juko.app.core.network.dto

import com.juko.app.core.model.PassengerEntry
import com.juko.app.core.model.PublishedRideModel
import com.juko.app.core.model.RouteLocation
import com.juko.app.core.model.SearchRideItem
import com.juko.app.feature.postride.domain.model.RideOffer
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive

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

/**
 * Lenient deserializer that reads either raw numbers or strings into a String.
 * Prevents schema mismatch crashes if the backend returns numeric values for string fields.
 */
object LenientStringSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LenientString", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: String) {
        encoder.encodeString(value)
    }

    override fun deserialize(decoder: Decoder): String {
        return if (decoder is JsonDecoder) {
            val element = decoder.decodeJsonElement()
            if (element is JsonPrimitive) {
                element.content
            } else {
                element.toString()
            }
        } else {
            decoder.decodeString()
        }
    }
}

/**
 * Request DTO for POST /v1/rides/search/ (Swagger PostGIS match)
 */
@Serializable
data class SearchRidesApiRequestDto(
    @SerialName("pickup_latitude") val pickupLatitude: String,
    @SerialName("pickup_longitude") val pickupLongitude: String,
    @SerialName("destination_latitude") val destinationLatitude: String,
    @SerialName("destination_longitude") val destinationLongitude: String,
    @SerialName("seats") val seats: Int = 1,
    @SerialName("date") val date: String,
    @SerialName("time") val time: String,
    @SerialName("sort") val sort: String = "earliest_departure"
)

/**
 * Response envelope DTO for POST /v1/rides/search/
 */
@Serializable
data class SearchRidesApiResponseDto(
    @SerialName("data") val data: List<SearchRideItemResponseDto> = emptyList()
)

@Serializable
data class SearchRideDriverDto(
    @Serializable(with = LenientStringSerializer::class)
    @SerialName("id") val id: String? = "0",
    @SerialName("name") val name: String? = null,
    @SerialName("email") val email: String? = null,
    @SerialName("phone_number") val phoneNumber: String? = null,
    @SerialName("profile_image") val profileImage: String? = null
)

@Serializable
data class SearchRideStopDto(
    @Serializable(with = LenientStringSerializer::class)
    @SerialName("id") val id: String? = "0",
    @SerialName("source_point") val sourcePoint: String? = null,
    @SerialName("uuid") val uuid: String? = null,
    @SerialName("location") val location: String? = null
)

@Serializable
data class SearchRideItemResponseDto(
    @Serializable(with = LenientStringSerializer::class)
    @SerialName("id") val id: String = "0",
    @SerialName("driver") val driver: SearchRideDriverDto? = null,
    @SerialName("vehicle") val vehicle: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("source") val source: String = "",
    @SerialName("destination") val destination: String = "",
    @SerialName("start_time") val startTime: String? = null,
    @SerialName("end_time") val endTime: String? = null,
    @Serializable(with = LenientStringSerializer::class)
    @SerialName("price_per_seat") val pricePerSeat: String? = null,
    @SerialName("available_seats") val availableSeats: Int = 1,
    @SerialName("allow_full_vehicle") val allowFullVehicle: Boolean = false,
    @Serializable(with = LenientStringSerializer::class)
    @SerialName("whole_car_price") val wholeCarPrice: String? = null,
    @SerialName("source_point") val sourcePoint: String? = null,
    @SerialName("destination_point") val destinationPoint: String? = null,
    @Serializable(with = LenientStringSerializer::class)
    @SerialName("average_rating") val averageRating: String? = "0.0",
    @SerialName("stops") val stops: List<SearchRideStopDto> = emptyList()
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
    originLatitude = originLatitude?.let { kotlin.math.round(it * 10_000_000.0) / 10_000_000.0 },
    originLongitude = originLongitude?.let { kotlin.math.round(it * 10_000_000.0) / 10_000_000.0 },
    destinationLatitude = destinationLatitude?.let { kotlin.math.round(it * 10_000_000.0) / 10_000_000.0 },
    destinationLongitude = destinationLongitude?.let { kotlin.math.round(it * 10_000_000.0) / 10_000_000.0 }
)

fun formatIsoDisplayTime(isoString: String?): String {
    if (isoString.isNullOrBlank()) return ""
    return try {
        val instant = Instant.parse(isoString)
        val local = instant.toLocalDateTime(TimeZone.currentSystemDefault())
        val hour12 = if (local.hour == 0) 12 else if (local.hour > 12) local.hour - 12 else local.hour
        val amPm = if (local.hour >= 12) "PM" else "AM"
        val min = local.minute.toString().padStart(2, '0')
        "$hour12:$min $amPm"
    } catch (e: Exception) {
        try {
            val clean = isoString.trim()
            val timePart = when {
                clean.contains(" ") -> clean.substringAfterLast(" ")
                clean.contains("T") -> clean.substringAfter("T").substringBefore("Z").substringBefore("+")
                else -> clean
            }
            val parts = timePart.split(":")
            val rawH = parts[0].toIntOrNull() ?: 8
            val rawM = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val hour12 = if (rawH == 0) 12 else if (rawH > 12) rawH - 12 else rawH
            val amPm = if (rawH >= 12) "PM" else "AM"
            "$hour12:${rawM.toString().padStart(2, '0')} $amPm"
        } catch (e2: Exception) {
            isoString.take(8)
        }
    }
}

fun calculateIsoDurationMinutes(startIso: String?, endIso: String?): Int {
    if (startIso.isNullOrBlank() || endIso.isNullOrBlank()) return 120
    return try {
        val startInstant = Instant.parse(startIso)
        val endInstant = Instant.parse(endIso)
        val diffMs = endInstant.toEpochMilliseconds() - startInstant.toEpochMilliseconds()
        (diffMs / (1000 * 60)).toInt().coerceAtLeast(10)
    } catch (e: Exception) {
        120
    }
}

// Mappings: SearchRideItemResponseDto -> SearchRideItem
fun SearchRideItemResponseDto.toSearchRideItem(): SearchRideItem {
    val departureDisplay = formatIsoDisplayTime(startTime)
    val arrivalDisplay = formatIsoDisplayTime(endTime)
    val priceInt = pricePerSeat?.toDoubleOrNull()?.toInt()
        ?: pricePerSeat?.toIntOrNull()
        ?: 0
    val rating = averageRating?.toDoubleOrNull() ?: 4.8
    val stopNames = stops.mapNotNull { it.location?.ifBlank { null } ?: it.sourcePoint?.ifBlank { null } }
    val durMinutes = calculateIsoDurationMinutes(startTime, endTime)
    val durationStr = if (durMinutes > 0) {
        val hrs = durMinutes / 60
        val mins = durMinutes % 60
        if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
    } else {
        "2h"
    }

    val sourceName = source.ifBlank { sourcePoint ?: "Pickup" }
    val destName = destination.ifBlank { destinationPoint ?: "Destination" }

    val routeLocs = buildList {
        add(RouteLocation(id = "start", name = sourceName, order = 0, isSource = true))
        stopNames.forEachIndexed { index, stop ->
            add(RouteLocation(id = "stop_$index", name = stop, order = index + 1))
        }
        add(RouteLocation(id = "dest", name = destName, order = stopNames.size + 1, isDestination = true))
    }

    return SearchRideItem(
        id = id,
        departureTime = departureDisplay.ifBlank { "08:00 AM" },
        departureLocation = sourceName,
        viaStops = if (stopNames.isNotEmpty()) stopNames.joinToString(", ") else "Direct",
        duration = durationStr,
        arrivalTime = arrivalDisplay.ifBlank { "10:00 AM" },
        arrivalLocation = destination,
        price = priceInt,
        driverName = driver?.name?.ifBlank { "Driver" } ?: "Driver",
        driverRating = rating,
        driverAvatar = driver?.profileImage,
        seatsLeft = availableSeats,
        vehicleName = "Car",
        vehicleModel = "Car",
        vehiclePlate = "",
        routeLocations = routeLocs,
        isDriverVerified = true,
        departureDistanceKm = 0.5,
        arrivalDistanceKm = 0.5,
        durationMinutes = durMinutes
    )
}

