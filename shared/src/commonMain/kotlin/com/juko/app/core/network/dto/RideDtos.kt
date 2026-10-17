package com.juko.app.core.network.dto

import com.juko.app.core.model.PassengerEntry
import com.juko.app.core.model.PublishedRideModel
import com.juko.app.core.model.RouteLocation
import com.juko.app.core.model.SearchRideItem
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
    @SerialName("avatar") val avatar: String? = null,
    @SerialName("customer_id") val customerId: Int = 0,
    @SerialName("ride_id") val rideId: Int = 0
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
    @SerialName("vehicle_name") val vehicleName: String = "Car",
    @SerialName("vehicle_model") val vehicleModel: String? = null,
    @SerialName("vehicle_plate") val vehiclePlate: String? = null,
    @SerialName("driver_name") val driverName: String = "Driver",
    @SerialName("driver_avatar") val driverAvatar: String? = null,
    @SerialName("driver_rating") val driverRating: Double = 4.8,
    @SerialName("is_driver_verified") val isDriverVerified: Boolean = true,
    @SerialName("route_locations") val routeLocations: List<RouteLocationDto> = emptyList(),
    @SerialName("destination_prices") val destinationPrices: Map<String, Int> = emptyMap(),
    @SerialName("passengers") val passengersList: List<PassengerEntryDto> = emptyList(),
    @SerialName("departure_distance_km") val departureDistanceKm: Double = 0.5,
    @SerialName("arrival_distance_km") val arrivalDistanceKm: Double = 0.5,
    @SerialName("duration_minutes") val durationMinutes: Int = 120,
    @SerialName("front_seat_is_available") val frontSeatIsAvailable: Boolean = true,
    @SerialName("front_seat_price") val frontSeatPrice: Int = 50,
    @SerialName("auto_accept_booking") val autoAcceptBooking: Boolean = false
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
    @SerialName("stops") val stops: List<SearchRideStopDto> = emptyList(),
    @SerialName("seat_options") val seatOptions: List<RideSeatOptionResponseDto> = emptyList(),
    @SerialName("front_seat_is_available") val frontSeatIsAvailable: Boolean? = null,
    @SerialName("is_front_seat_available") val isFrontSeatAvailable: Boolean? = null
) {
    val frontSeatAvailableResolved: Boolean
        get() = frontSeatIsAvailable
            ?: isFrontSeatAvailable
            ?: if (seatOptions.isNotEmpty()) seatOptions.any { it.seatType == 1 } else true
}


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
    avatar = avatar,
    customerId = customerId,
    rideId = rideId
)

fun PassengerEntry.toDto(): PassengerEntryDto = PassengerEntryDto(
    id = id,
    name = name,
    boardingStop = boardingStop,
    seats = seats,
    totalFare = totalFare,
    phone = phone,
    avatar = avatar,
    customerId = customerId,
    rideId = rideId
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
    durationMinutes = durationMinutes,
    frontSeatIsAvailable = frontSeatIsAvailable,
    frontSeatPrice = frontSeatPrice,
    autoAcceptBooking = autoAcceptBooking,
    driverId = driverId?.toIntOrNull() ?: 0
)

fun PublishedRideModel.toDto(): RideDto = RideDto(
    id = id,
    driverId = if (driverId > 0) driverId.toString() else null,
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
    durationMinutes = durationMinutes,
    frontSeatIsAvailable = frontSeatIsAvailable,
    frontSeatPrice = frontSeatPrice,
    autoAcceptBooking = autoAcceptBooking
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
    durationMinutes = durationMinutes,
    frontSeatIsAvailable = frontSeatIsAvailable,
    frontSeatPrice = frontSeatPrice,
    driverId = driverId?.toIntOrNull() ?: 0
)

private val MONTH_NAMES = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

fun formatIsoDisplayDate(isoString: String?): String {
    if (isoString.isNullOrBlank()) return ""
    if (!isoString.contains("T") && !isoString.contains("-")) return isoString
    return try {
        val instant = Instant.parse(isoString)
        val local = instant.toLocalDateTime(TimeZone.currentSystemDefault())
        val monthStr = MONTH_NAMES.getOrNull(local.monthNumber - 1) ?: local.monthNumber.toString()
        "${local.dayOfMonth} $monthStr"
    } catch (_: Exception) {
        try {
            val datePart = isoString.trim().substringBefore("T").substringBefore(" ")
            val parts = datePart.split("-")
            if (parts.size >= 3) {
                val d = parts[2].toIntOrNull() ?: 1
                val m = parts[1].toIntOrNull() ?: 1
                val mStr = MONTH_NAMES.getOrNull(m - 1) ?: m.toString()
                "$d $mStr"
            } else {
                isoString
            }
        } catch (_: Exception) {
            isoString
        }
    }
}

fun formatIsoDisplayDateTime(isoString: String?): String {
    if (isoString.isNullOrBlank()) return ""
    if (!isoString.contains("T") && (isoString.contains(",") || !isoString.contains("-"))) {
        return isoString
    }
    val date = formatIsoDisplayDate(isoString)
    val time = formatIsoDisplayTime(isoString)
    return when {
        date.isNotBlank() && time.isNotBlank() -> "$date, $time"
        date.isNotBlank() -> date
        time.isNotBlank() -> time
        else -> isoString
    }
}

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
    val rating = averageRating?.toDoubleOrNull() ?: 5.0
    val stopNames = stops.mapNotNull { it.location?.ifBlank { null } ?: it.sourcePoint?.ifBlank { null } }
    val durMinutes = calculateIsoDurationMinutes(startTime, endTime)
    val durationStr = if (durMinutes > 0) {
        val hrs = durMinutes / 60
        val mins = durMinutes % 60
        if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
    } else {
        "2h"
    }

    val parsedVehicleName = when (val v = vehicle) {
        is kotlinx.serialization.json.JsonObject -> (v["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: (v["model"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: "Car"
        is kotlinx.serialization.json.JsonPrimitive -> if (v.isString && v.content.isNotBlank()) v.content else "Car"
        else -> "Car"
    }

    val parsedVehicleModel = when (val v = vehicle) {
        is kotlinx.serialization.json.JsonObject -> (v["model"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: (v["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: parsedVehicleName
        is kotlinx.serialization.json.JsonPrimitive -> if (v.isString && v.content.isNotBlank()) v.content else parsedVehicleName
        else -> parsedVehicleName
    }

    val parsedVehiclePlate = when (val v = vehicle) {
        is kotlinx.serialization.json.JsonObject -> (v["plate_number"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: (v["plate"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: ""
        else -> ""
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
        vehicleName = parsedVehicleName,
        vehicleModel = parsedVehicleModel,
        vehiclePlate = parsedVehiclePlate,
        routeLocations = routeLocs,
        isDriverVerified = true,
        departureDistanceKm = 0.5,
        arrivalDistanceKm = 0.5,
        durationMinutes = durMinutes,
        frontSeatIsAvailable = frontSeatAvailableResolved,
        frontSeatPrice = seatOptions.firstOrNull { it.seatType == 1 }
            ?.additionalPrice?.toDoubleOrNull()?.toInt()
            ?: 50,
        driverId = driver?.id?.toIntOrNull() ?: 0
    )
}

// -------------------------------------------------------------
// POST /v1/rides/create/ Request & Response DTOs (Swagger spec)
// -------------------------------------------------------------

@Serializable
data class CreateRideSeatOptionInputDto(
    @SerialName("seat_type") val seatType: Int,
    @SerialName("additional_price") val additionalPrice: String
)

@Serializable
data class CreateRideStopInputDto(
    @SerialName("location") val location: String,
    @SerialName("latitude") val latitude: String,
    @SerialName("longitude") val longitude: String,
    @SerialName("sequence") val sequence: Int,
    @SerialName("estimated_pickup_time") val estimatedPickupTime: String? = null,
    @SerialName("price_per_seat") val pricePerSeat: Int
)

@Serializable
data class CreateRideDetailInputDto(
    @SerialName("source") val source: String,
    @SerialName("destination") val destination: String,
    @SerialName("start_time") val startTime: String,
    @SerialName("end_time") val endTime: String,
    @SerialName("total_offer_seats") val totalOfferSeats: Int,
    @SerialName("price_per_seat") val pricePerSeat: String,
    @SerialName("allow_full_vehicle") val allowFullVehicle: Boolean = false,
    @SerialName("whole_car_price") val wholeCarPrice: String? = null,
    @SerialName("auto_accept_booking") val autoAcceptBooking: Boolean = false,
    @SerialName("pickup_latitude") val pickupLatitude: String,
    @SerialName("pickup_longitude") val pickupLongitude: String,
    @SerialName("destination_latitude") val destinationLatitude: String,
    @SerialName("destination_longitude") val destinationLongitude: String,
    @SerialName("seat_options") val seatOptions: List<CreateRideSeatOptionInputDto> = emptyList(),
    @SerialName("stops") val stops: List<CreateRideStopInputDto> = emptyList(),
    @SerialName("has_roof_rack") val hasRoofRack: Boolean = false
)

@Serializable
data class RideSeatOptionResponseDto(
    @SerialName("id") val id: Int? = null,
    @SerialName("uuid") val uuid: String? = null,
    @SerialName("seat_type") val seatType: Int? = null,
    @Serializable(with = LenientStringSerializer::class)
    @SerialName("additional_price") val additionalPrice: String? = null,
    @SerialName("ride") val ride: Int? = null
)

@Serializable
data class RideStopResponseDto(
    @SerialName("id") val id: Int? = null,
    @SerialName("source_point") val sourcePoint: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("uuid") val uuid: String? = null,
    @SerialName("location") val location: String? = null,
    @SerialName("sequence") val sequence: Int? = null,
    @SerialName("estimated_pickup_time") val estimatedPickupTime: String? = null,
    @SerialName("price_per_seat") val pricePerSeat: Int? = null,
    @SerialName("ride") val ride: Int? = null
)

@Serializable
data class CreateRideDetailOutputDto(
    @SerialName("id") val id: Int = 0,
    @SerialName("driver") val driver: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("vehicle") val vehicle: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("source") val source: String = "",
    @SerialName("destination") val destination: String = "",
    @SerialName("start_time") val startTime: String? = null,
    @SerialName("end_time") val endTime: String? = null,
    @Serializable(with = LenientStringSerializer::class)
    @SerialName("price_per_seat") val pricePerSeat: String? = null,
    @SerialName("available_seats") val availableSeats: Int = 0,
    @SerialName("allow_full_vehicle") val allowFullVehicle: Boolean = false,
    @Serializable(with = LenientStringSerializer::class)
    @SerialName("whole_car_price") val wholeCarPrice: String? = null,
    @SerialName("auto_accept_booking") val autoAcceptBooking: Boolean = false,
    @SerialName("source_point") val sourcePoint: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("destination_point") val destinationPoint: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("additional_data") val additionalData: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("total_offer_seats") val totalOfferSeats: Int? = null,
    @SerialName("seats_booked") val seatsBooked: Int? = null,
    @SerialName("passenger_count") val passengerCount: Int? = null,
    @SerialName("status") val status: Int? = null,
    @SerialName("seat_options") val seatOptions: List<RideSeatOptionResponseDto> = emptyList(),
    @SerialName("stops") val stops: List<RideStopResponseDto> = emptyList(),
    @SerialName("front_seat_is_available") val frontSeatIsAvailable: Boolean? = null,
    @SerialName("is_front_seat_available") val isFrontSeatAvailable: Boolean? = null
)

@Serializable
data class CreateRideApiResponseDto(
    @SerialName("data") val data: CreateRideDetailOutputDto? = null,
    @SerialName("errors") val errors: kotlinx.serialization.json.JsonElement? = null
)

@Serializable
data class RideListApiResponseDto(
    @SerialName("data") val data: List<CreateRideDetailOutputDto> = emptyList(),
    @SerialName("errors") val errors: kotlinx.serialization.json.JsonElement? = null
)

fun CreateRideDetailOutputDto.toPublishedRideModel(
    vehicleNameFallback: String = "Car",
    driverNameFallback: String = "Driver"
): PublishedRideModel {
    val departureDisplay = formatIsoDisplayTime(startTime)
    val dateDisplay = formatIsoDisplayDate(startTime)
    val dateTimeDisplay = formatIsoDisplayDateTime(startTime)
    val durMinutes = calculateIsoDurationMinutes(startTime, endTime)
    val priceInt = pricePerSeat?.toDoubleOrNull()?.toInt()
        ?: pricePerSeat?.toIntOrNull()
        ?: 0
    val stopNames = stops.mapNotNull { it.location?.ifBlank { null } }

    val routeLocs = buildList {
        add(RouteLocation(id = "start", name = source, order = 0, isSource = true))
        stopNames.forEachIndexed { index, stop ->
            add(RouteLocation(id = "stop_$index", name = stop, order = index + 1))
        }
        add(RouteLocation(id = "dest", name = destination, order = stopNames.size + 1, isDestination = true))
    }

    val computedFromSeats = if (totalOfferSeats != null && totalOfferSeats > availableSeats) {
        totalOfferSeats - availableSeats
    } else 0
    val bookedSeats = if (seatsBooked != null && seatsBooked > 0) seatsBooked else computedFromSeats
    val totalSeatsCalculated = totalOfferSeats ?: (availableSeats + bookedSeats)
    val rideStatus = when (status) {
        5 -> "Cancelled"
        else -> "Active"
    }

    val parsedDriverName = when (val d = driver) {
        is kotlinx.serialization.json.JsonObject -> (d["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: (d["driver_name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: (d["full_name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: driverNameFallback
        is kotlinx.serialization.json.JsonPrimitive -> if (d.isString && d.content.isNotBlank()) d.content else driverNameFallback
        else -> driverNameFallback
    }

    val parsedDriverAvatar = when (val d = driver) {
        is kotlinx.serialization.json.JsonObject -> (d["profile_image"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: (d["avatar"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
        else -> null
    }

    val parsedDriverId = when (val d = driver) {
        is kotlinx.serialization.json.JsonObject -> (d["id"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 0
        is kotlinx.serialization.json.JsonPrimitive -> d.content.toIntOrNull() ?: 0
        else -> 0
    }

    val parsedVehicleName = when (val v = vehicle) {
        is kotlinx.serialization.json.JsonObject -> (v["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: (v["model"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: (v["plate_number"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: vehicleNameFallback
        is kotlinx.serialization.json.JsonPrimitive -> if (v.isString && v.content.isNotBlank()) v.content else vehicleNameFallback
        else -> vehicleNameFallback
    }

    return PublishedRideModel(
        id = id.toString(),
        origin = source,
        destination = destination,
        intermediateStops = stopNames,
        dateTime = if (dateTimeDisplay.isNotBlank()) dateTimeDisplay else (startTime ?: ""),
        departureTime = departureDisplay.ifBlank { "08:00 AM" },
        departureDate = if (dateDisplay.isNotBlank()) dateDisplay else "Today",
        status = rideStatus,
        filledSeats = bookedSeats,
        totalSeats = if (totalSeatsCalculated > 0) totalSeatsCalculated else availableSeats,
        pricePerSeat = priceInt,
        vehicleName = parsedVehicleName,
        driverName = parsedDriverName,
        driverAvatar = parsedDriverAvatar,
        driverRating = 5.0,
        routeLocations = routeLocs,
        destinationPrices = stops.associate { (it.location ?: "") to (it.pricePerSeat ?: priceInt) },
        passengersList = emptyList(),
        isDriverVerified = true,
        departureDistanceKm = 0.5,
        arrivalDistanceKm = 0.5,
        durationMinutes = durMinutes,
        frontSeatIsAvailable = frontSeatIsAvailable ?: isFrontSeatAvailable ?: if (seatOptions.isNotEmpty()) seatOptions.any { it.seatType == 1 } else true,
        frontSeatPrice = seatOptions.firstOrNull { it.seatType == 1 }
            ?.additionalPrice?.toDoubleOrNull()?.toInt()
            ?: 50,
        autoAcceptBooking = autoAcceptBooking,
        driverId = parsedDriverId
    )
}

// -------------------------------------------------------------
// PUT /v1/rides/{id}/update/ Request & Response DTOs
// -------------------------------------------------------------

/**
 * Request payload for PUT /v1/rides/{id}/update/ when updating status only (e.g. cancellation with status=5).
 * The backend enforces: "You cannot update ride details and status together."
 */
@Serializable
data class UpdateRideStatusInputDto(
    @SerialName("status") val status: Int
)

/**
 * Request payload for PUT /v1/rides/{id}/update/ when updating ride details.
 * Note: Status is omitted here because backend rejects updating details and status together.
 */
@Serializable
data class UpdateRideDetailInputDto(
    @SerialName("source") val source: String,
    @SerialName("destination") val destination: String,
    @SerialName("start_time") val startTime: String,
    @SerialName("end_time") val endTime: String,
    @SerialName("total_offer_seats") val totalOfferSeats: Int,
    @SerialName("price_per_seat") val pricePerSeat: String,
    @SerialName("allow_full_vehicle") val allowFullVehicle: Boolean = false,
    @SerialName("whole_car_price") val wholeCarPrice: String? = null,
    @SerialName("auto_accept_booking") val autoAcceptBooking: Boolean = false,
    @SerialName("pickup_latitude") val pickupLatitude: String,
    @SerialName("pickup_longitude") val pickupLongitude: String,
    @SerialName("destination_latitude") val destinationLatitude: String,
    @SerialName("destination_longitude") val destinationLongitude: String,
    @SerialName("seat_options") val seatOptions: List<CreateRideSeatOptionInputDto> = emptyList(),
    @SerialName("stops") val stops: List<CreateRideStopInputDto> = emptyList()
)

