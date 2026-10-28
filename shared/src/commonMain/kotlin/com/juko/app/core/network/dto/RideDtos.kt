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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

@Serializable
data class RouteLocationDto(
    @SerialName("id") val id: String,
    @SerialName("name") val name: String,
    @SerialName("order") val order: Int,
    @SerialName("is_source") val isSource: Boolean = false,
    @SerialName("is_destination") val isDestination: Boolean = false,
    @SerialName("estimated_time") val estimatedTime: String = "",
    @SerialName("price_from_previous") val priceFromPrevious: Int = 0,
    @SerialName("price_per_seat") val pricePerSeat: Int? = null,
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
    @SerialName("front_seat_price") val frontSeatPrice: Int = 0,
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
 * Lenient deserializer for booleans that can handle true/false, "true"/"false", 1/0, "1"/"0".
 */
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
object LenientBooleanSerializer : KSerializer<Boolean?> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LenientBoolean", PrimitiveKind.BOOLEAN)

    override fun serialize(encoder: Encoder, value: Boolean?) {
        if (value != null) {
            encoder.encodeBoolean(value)
        } else {
            encoder.encodeNull()
        }
    }

    override fun deserialize(decoder: Decoder): Boolean? {
        return if (decoder is JsonDecoder) {
            val element = decoder.decodeJsonElement()
            when (element) {
                is JsonNull -> null
                is JsonPrimitive -> {
                    element.booleanOrNull
                        ?: element.content.toBooleanStrictOrNull()
                        ?: when (element.content.trim().lowercase()) {
                            "1", "true", "yes", "t" -> true
                            "0", "false", "no", "f" -> false
                            else -> null
                        }
                }
                else -> null
            }
        } else {
            try {
                decoder.decodeBoolean()
            } catch (_: Exception) {
                null
            }
        }
    }
}

/**
 * Lenient deserializer for integers that can handle numbers, numeric strings, or nulls.
 */
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
object LenientIntOrNullSerializer : KSerializer<Int?> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LenientIntOrNull", PrimitiveKind.INT)

    override fun serialize(encoder: Encoder, value: Int?) {
        if (value != null) {
            encoder.encodeInt(value)
        } else {
            encoder.encodeNull()
        }
    }

    override fun deserialize(decoder: Decoder): Int? {
        return if (decoder is JsonDecoder) {
            val element = decoder.decodeJsonElement()
            when (element) {
                is JsonNull -> null
                is JsonPrimitive -> {
                    element.intOrNull
                        ?: element.content.toDoubleOrNull()?.toInt()
                        ?: element.content.toIntOrNull()
                }
                else -> null
            }
        } else {
            try {
                decoder.decodeInt()
            } catch (_: Exception) {
                null
            }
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
    @SerialName("source_point") val sourcePoint: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("uuid") val uuid: String? = null,
    @SerialName("location") val location: String? = null,
    @Serializable(with = LenientIntOrNullSerializer::class)
    @SerialName("price_per_seat") val pricePerSeat: Int? = null,
    @Serializable(with = LenientIntOrNullSerializer::class)
    @SerialName("price") val price: Int? = null,
    @SerialName("sequence") val sequence: Int? = null,
    @SerialName("estimated_pickup_time") val estimatedPickupTime: String? = null,
    @SerialName("latitude") val latitude: String? = null,
    @SerialName("longitude") val longitude: String? = null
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
    @SerialName("source_point") val sourcePoint: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("destination_point") val destinationPoint: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("pickup_latitude") val pickupLatitude: String? = null,
    @SerialName("pickup_longitude") val pickupLongitude: String? = null,
    @SerialName("destination_latitude") val destinationLatitude: String? = null,
    @SerialName("destination_longitude") val destinationLongitude: String? = null,
    @Serializable(with = LenientStringSerializer::class)
    @SerialName("average_rating") val averageRating: String? = "0.0",
    @SerialName("stops") val stops: List<SearchRideStopDto> = emptyList(),
    @SerialName("seat_options") val seatOptions: List<RideSeatOptionResponseDto> = emptyList(),
    @Serializable(with = LenientBooleanSerializer::class)
    @SerialName("front_seat_is_available") val frontSeatIsAvailable: Boolean? = null,
    @Serializable(with = LenientBooleanSerializer::class)
    @SerialName("is_front_seat_available") val isFrontSeatAvailable: Boolean? = null,
    @Serializable(with = LenientIntOrNullSerializer::class)
    @SerialName("front_seat_price") val frontSeatPrice: Int? = null,
    @SerialName("additional_data") val additionalData: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("ride") val ride: kotlinx.serialization.json.JsonObject? = null
) {
    val frontSeatPriceResolved: Int
        get() {
            val nestedRide = ride
            val nestedAdditional = (nestedRide?.get("additional_data") as? JsonObject)
            val fromSeatOptions = seatOptions.firstOrNull { it.seatType == 2 || it.seatType == 1 }
                ?.additionalPrice?.toDoubleOrNull()?.toInt()
            val fromNestedSeatOptions = (nestedRide?.get("seat_options") as? JsonArray)?.mapNotNull { it as? JsonObject }
                ?.firstOrNull { 
                    val st = (it["seat_type"] as? JsonPrimitive)?.content?.toIntOrNull()
                    st == 2 || st == 1
                }
                ?.get("additional_price")?.let { (it as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt() }
            val fromAdditional = (additionalData as? JsonObject)?.let { addObj ->
                (addObj["front_seat_price"] as? JsonPrimitive)?.intOrNull
                    ?: (addObj["front_seat_price"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
                    ?: (addObj["front_seat_price"] as? JsonPrimitive)?.content?.toIntOrNull()
            }
            val fromNestedAdditional = nestedAdditional?.let { addObj ->
                (addObj["front_seat_price"] as? JsonPrimitive)?.intOrNull
                    ?: (addObj["front_seat_price"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
                    ?: (addObj["front_seat_price"] as? JsonPrimitive)?.content?.toIntOrNull()
            }
            val fromNestedPrice = (nestedRide?.get("front_seat_price") as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
                ?: (nestedRide?.get("front_seat_price") as? JsonPrimitive)?.content?.toIntOrNull()

            return fromSeatOptions
                ?: fromNestedSeatOptions
                ?: frontSeatPrice
                ?: fromNestedPrice
                ?: fromAdditional
                ?: fromNestedAdditional
                ?: 0
        }

    val frontSeatAvailableResolved: Boolean
        get() {
            val nestedRide = ride
            val nestedAdditional = (nestedRide?.get("additional_data") as? JsonObject)
            fun parseBool(elem: JsonElement?): Boolean? {
                val prim = elem as? JsonPrimitive ?: return null
                prim.booleanOrNull?.let { return it }
                return when (prim.content.trim().lowercase()) {
                    "true", "1", "yes", "t" -> true
                    "false", "0", "no", "f" -> false
                    else -> null
                }
            }

            val direct = frontSeatIsAvailable
                ?: isFrontSeatAvailable
                ?: parseBool(nestedRide?.get("front_seat_is_available"))
                ?: parseBool(nestedRide?.get("is_front_seat_available"))
                ?: parseBool((additionalData as? JsonObject)?.get("front_seat_is_available"))
                ?: parseBool((additionalData as? JsonObject)?.get("is_front_seat_available"))
                ?: parseBool(nestedAdditional?.get("front_seat_is_available"))
                ?: parseBool(nestedAdditional?.get("is_front_seat_available"))

            if (direct != null) return direct

            val hasFrontSeatOption = seatOptions.any { it.seatType == 2 || it.seatType == 1 } ||
                ((nestedRide?.get("seat_options") as? JsonArray)?.any { opt ->
                    val st = (opt as? JsonObject)?.get("seat_type")?.let { (it as? JsonPrimitive)?.content?.toIntOrNull() }
                    st == 2 || st == 1
                } == true)

            return if (hasFrontSeatOption) true
            else if (frontSeatPriceResolved > 0) true
            else false
        }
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
    pricePerSeat = pricePerSeat,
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
    pricePerSeat = pricePerSeat,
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
    vehiclePlate = vehiclePlate ?: "",
    routeLocations = routeLocations.map { it.toDomain() },
    isDriverVerified = isDriverVerified,
    departureDistanceKm = departureDistanceKm,
    arrivalDistanceKm = arrivalDistanceKm,
    durationMinutes = durationMinutes,
    frontSeatIsAvailable = frontSeatIsAvailable,
    frontSeatPrice = frontSeatPrice,
    driverId = driverId?.toIntOrNull() ?: 0,
    destinationPrices = destinationPrices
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

fun parseCoordinatesFromJsonElement(element: JsonElement?): Pair<Double, Double>? {
    if (element == null || element is JsonNull) return null
    if (element is JsonObject) {
        val lat = (element["latitude"] as? JsonPrimitive)?.doubleOrNull
            ?: (element["latitude"] as? JsonPrimitive)?.content?.toDoubleOrNull()
            ?: (element["lat"] as? JsonPrimitive)?.doubleOrNull
            ?: (element["lat"] as? JsonPrimitive)?.content?.toDoubleOrNull()
        val lng = (element["longitude"] as? JsonPrimitive)?.doubleOrNull
            ?: (element["longitude"] as? JsonPrimitive)?.content?.toDoubleOrNull()
            ?: (element["lng"] as? JsonPrimitive)?.doubleOrNull
            ?: (element["lng"] as? JsonPrimitive)?.content?.toDoubleOrNull()
            ?: (element["long"] as? JsonPrimitive)?.doubleOrNull
            ?: (element["long"] as? JsonPrimitive)?.content?.toDoubleOrNull()
        if (lat != null && lng != null) {
            return Pair(lat, lng)
        }
    } else if (element is JsonPrimitive && element.isString) {
        val str = element.content.trim()
        if (str.contains(",")) {
            val parts = str.split(",")
            if (parts.size == 2) {
                val lat = parts[0].trim().toDoubleOrNull()
                val lng = parts[1].trim().toDoubleOrNull()
                if (lat != null && lng != null) {
                    return Pair(lat, lng)
                }
            }
        }
    }
    return null
}

// Mappings: SearchRideItemResponseDto -> SearchRideItem
fun SearchRideItemResponseDto.toSearchRideItem(): SearchRideItem {
    val effectiveId = (ride?.get("id") as? JsonPrimitive)?.content
        ?: (ride?.get("ride_id") as? JsonPrimitive)?.content
        ?: id
    val effectiveStartTime = startTime ?: (ride?.get("start_time") as? JsonPrimitive)?.content
    val effectiveEndTime = endTime ?: (ride?.get("end_time") as? JsonPrimitive)?.content
    val effectivePricePerSeat = pricePerSeat ?: (ride?.get("price_per_seat") as? JsonPrimitive)?.content
    val departureDisplay = formatIsoDisplayTime(effectiveStartTime)
    val arrivalDisplay = formatIsoDisplayTime(effectiveEndTime)
    val priceInt = effectivePricePerSeat?.toDoubleOrNull()?.toInt()
        ?: effectivePricePerSeat?.toIntOrNull()
        ?: 0
    val rating = averageRating?.toDoubleOrNull() ?: 5.0
    val effectiveStops = if (stops.isNotEmpty()) stops else {
        (ride?.get("stops") as? JsonArray)?.mapNotNull { stopElem ->
            (stopElem as? JsonObject)?.let { stopObj ->
                val sLoc = (stopObj["location"] as? JsonPrimitive)?.content
                    ?: (stopObj["name"] as? JsonPrimitive)?.content
                    ?: (stopObj["source_point"] as? JsonPrimitive)?.content
                val sPrice = (stopObj["price_per_seat"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
                    ?: (stopObj["price_per_seat"] as? JsonPrimitive)?.content?.toIntOrNull()
                    ?: (stopObj["price"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
                    ?: (stopObj["price"] as? JsonPrimitive)?.content?.toIntOrNull()
                val sTime = (stopObj["estimated_pickup_time"] as? JsonPrimitive)?.content
                SearchRideStopDto(
                    location = sLoc,
                    sourcePoint = stopObj["source_point"],
                    pricePerSeat = sPrice,
                    estimatedPickupTime = sTime
                )
            }
        } ?: emptyList()
    }
    val stopNames = effectiveStops.mapNotNull { it.location?.ifBlank { null } ?: (it.sourcePoint as? JsonPrimitive)?.content?.ifBlank { null } }
    val durMinutes = calculateIsoDurationMinutes(effectiveStartTime, effectiveEndTime)
    val durationStr = if (durMinutes > 0) {
        val hrs = durMinutes / 60
        val mins = durMinutes % 60
        if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
    } else {
        "2h"
    }

    val parsedVehicleName = when (val v = vehicle ?: ride?.get("vehicle")) {
        is kotlinx.serialization.json.JsonObject -> (v["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: (v["model"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: "Car"
        is kotlinx.serialization.json.JsonPrimitive -> if (v.isString && v.content.isNotBlank()) v.content else "Car"
        else -> "Car"
    }

    val parsedVehicleModel = when (val v = vehicle ?: ride?.get("vehicle")) {
        is kotlinx.serialization.json.JsonObject -> (v["model"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: (v["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: parsedVehicleName
        is kotlinx.serialization.json.JsonPrimitive -> if (v.isString && v.content.isNotBlank()) v.content else parsedVehicleName
        else -> parsedVehicleName
    }

    val parsedVehiclePlate = when (val v = vehicle ?: ride?.get("vehicle")) {
        is kotlinx.serialization.json.JsonObject -> (v["plate_number"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: (v["plate"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
            ?: ""
        else -> ""
    }

    val sourceName = source.ifBlank {
        (ride?.get("source") as? JsonPrimitive)?.content
            ?: (ride?.get("origin") as? JsonPrimitive)?.content
            ?: (sourcePoint as? JsonPrimitive)?.content
            ?: "Pickup"
    }
    val destName = destination.ifBlank {
        (ride?.get("destination") as? JsonPrimitive)?.content
            ?: (ride?.get("to") as? JsonPrimitive)?.content
            ?: (destinationPoint as? JsonPrimitive)?.content
            ?: "Destination"
    }

    val destPricesMap = buildMap {
        put(sourceName, priceInt)
        effectiveStops.forEach { s ->
            val loc = s.location ?: (s.sourcePoint as? JsonPrimitive)?.content
            if (!loc.isNullOrBlank()) {
                val p = s.pricePerSeat ?: s.price ?: priceInt
                put(loc, p)
            }
        }
    }

    val parsedSourceCoords = parseCoordinatesFromJsonElement(sourcePoint ?: ride?.get("source_point"))
        ?: if (pickupLatitude != null && pickupLongitude != null) Pair(pickupLatitude.toDoubleOrNull() ?: 0.0, pickupLongitude.toDoubleOrNull() ?: 0.0) else null
    val parsedDestCoords = parseCoordinatesFromJsonElement(destinationPoint ?: ride?.get("destination_point"))
        ?: if (destinationLatitude != null && destinationLongitude != null) Pair(destinationLatitude.toDoubleOrNull() ?: 0.0, destinationLongitude.toDoubleOrNull() ?: 0.0) else null

    val routeLocs = buildList {
        add(
            RouteLocation(
                id = "start",
                name = sourceName,
                order = 0,
                isSource = true,
                pricePerSeat = priceInt,
                priceFromPrevious = priceInt,
                estimatedTime = departureDisplay,
                latitude = parsedSourceCoords?.first,
                longitude = parsedSourceCoords?.second
            )
        )
        effectiveStops.forEachIndexed { index, stopDto ->
            val loc = stopDto.location ?: (stopDto.sourcePoint as? JsonPrimitive)?.content ?: "Stop ${index + 1}"
            val p = stopDto.pricePerSeat ?: stopDto.price ?: priceInt
            val estTime = formatIsoDisplayTime(stopDto.estimatedPickupTime)
            val stopCoords = parseCoordinatesFromJsonElement(stopDto.sourcePoint)
                ?: if (stopDto.latitude != null && stopDto.longitude != null) {
                    val lat = stopDto.latitude.toDoubleOrNull()
                    val lng = stopDto.longitude.toDoubleOrNull()
                    if (lat != null && lng != null) Pair(lat, lng) else null
                } else null
            add(
                RouteLocation(
                    id = "stop_$index",
                    name = loc,
                    order = index + 1,
                    pricePerSeat = p,
                    priceFromPrevious = p,
                    estimatedTime = estTime,
                    latitude = stopCoords?.first,
                    longitude = stopCoords?.second
                )
            )
        }
        add(
            RouteLocation(
                id = "dest",
                name = destName,
                order = effectiveStops.size + 1,
                isDestination = true,
                estimatedTime = arrivalDisplay,
                latitude = parsedDestCoords?.first,
                longitude = parsedDestCoords?.second
            )
        )
    }

    val effectiveSeats = (ride?.get("available_seats") as? JsonPrimitive)?.content?.toIntOrNull()
        ?: (ride?.get("seats") as? JsonPrimitive)?.content?.toIntOrNull()
        ?: availableSeats

    return SearchRideItem(
        id = effectiveId,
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
        frontSeatPrice = frontSeatPriceResolved,
        driverId = driver?.id?.toIntOrNull() ?: 0,
        destinationPrices = destPricesMap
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
    @SerialName("has_roof_rack") val hasRoofRack: Boolean = false,
    @SerialName("front_seat_is_available") val frontSeatIsAvailable: Boolean = true,
    @SerialName("is_front_seat_available") val isFrontSeatAvailable: Boolean = true,
    @SerialName("front_seat_price") val frontSeatPrice: Int? = null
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
    @Serializable(with = LenientIntOrNullSerializer::class)
    @SerialName("price_per_seat") val pricePerSeat: Int? = null,
    @SerialName("latitude") val latitude: String? = null,
    @SerialName("longitude") val longitude: String? = null,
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
    @SerialName("pickup_latitude") val pickupLatitude: String? = null,
    @SerialName("pickup_longitude") val pickupLongitude: String? = null,
    @SerialName("destination_latitude") val destinationLatitude: String? = null,
    @SerialName("destination_longitude") val destinationLongitude: String? = null,
    @SerialName("additional_data") val additionalData: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("total_offer_seats") val totalOfferSeats: Int? = null,
    @SerialName("seats_booked") val seatsBooked: Int? = null,
    @SerialName("passenger_count") val passengerCount: Int? = null,
    @SerialName("status") val status: Int? = null,
    @SerialName("seat_options") val seatOptions: List<RideSeatOptionResponseDto> = emptyList(),
    @SerialName("stops") val stops: List<RideStopResponseDto> = emptyList(),
    @Serializable(with = LenientBooleanSerializer::class)
    @SerialName("front_seat_is_available") val frontSeatIsAvailable: Boolean? = null,
    @Serializable(with = LenientBooleanSerializer::class)
    @SerialName("is_front_seat_available") val isFrontSeatAvailable: Boolean? = null,
    @Serializable(with = LenientIntOrNullSerializer::class)
    @SerialName("front_seat_price") val frontSeatPrice: Int? = null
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

    val destPricesMap = buildMap {
        put(source, priceInt)
        stops.forEach { stop ->
            val loc = stop.location
            if (!loc.isNullOrBlank()) {
                put(loc, stop.pricePerSeat ?: priceInt)
            }
        }
    }

    val parsedSourceCoords = parseCoordinatesFromJsonElement(sourcePoint)
        ?: if (pickupLatitude != null && pickupLongitude != null) Pair(pickupLatitude.toDoubleOrNull() ?: 0.0, pickupLongitude.toDoubleOrNull() ?: 0.0) else null
    val parsedDestCoords = parseCoordinatesFromJsonElement(destinationPoint)
        ?: if (destinationLatitude != null && destinationLongitude != null) Pair(destinationLatitude.toDoubleOrNull() ?: 0.0, destinationLongitude.toDoubleOrNull() ?: 0.0) else null

    val routeLocs = buildList {
        add(
            RouteLocation(
                id = "start",
                name = source,
                order = 0,
                isSource = true,
                pricePerSeat = priceInt,
                priceFromPrevious = priceInt,
                estimatedTime = departureDisplay,
                latitude = parsedSourceCoords?.first,
                longitude = parsedSourceCoords?.second
            )
        )
        stops.forEachIndexed { index, stopDto ->
            val stopName = stopDto.location?.ifBlank { null } ?: "Stop ${index + 1}"
            val stopFare = stopDto.pricePerSeat ?: priceInt
            val stopTime = formatIsoDisplayTime(stopDto.estimatedPickupTime)
            val stopCoords = parseCoordinatesFromJsonElement(stopDto.sourcePoint)
                ?: if (stopDto.latitude != null && stopDto.longitude != null) {
                    val lat = stopDto.latitude.toDoubleOrNull()
                    val lng = stopDto.longitude.toDoubleOrNull()
                    if (lat != null && lng != null) Pair(lat, lng) else null
                } else null
            add(
                RouteLocation(
                    id = "stop_$index",
                    name = stopName,
                    order = index + 1,
                    pricePerSeat = stopFare,
                    priceFromPrevious = stopFare,
                    estimatedTime = stopTime,
                    latitude = stopCoords?.first,
                    longitude = stopCoords?.second
                )
            )
        }
        add(
            RouteLocation(
                id = "dest",
                name = destination,
                order = stops.size + 1,
                isDestination = true,
                estimatedTime = formatIsoDisplayTime(endTime),
                latitude = parsedDestCoords?.first,
                longitude = parsedDestCoords?.second
            )
        )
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
        is kotlinx.serialization.json.JsonObject -> {
            val userObj = d["user"] as? kotlinx.serialization.json.JsonObject
            (userObj?.get("id") as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                ?: (d["id"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                ?: (d["user_id"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                ?: 0
        }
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

    val parsedAdditionalData = additionalData as? JsonObject
    val fromSeatOptionsPrice = seatOptions.firstOrNull { it.seatType == 2 || it.seatType == 1 }
        ?.additionalPrice?.toDoubleOrNull()?.toInt()
    val fromAdditionalPrice = parsedAdditionalData?.let { addObj ->
        (addObj["front_seat_price"] as? JsonPrimitive)?.intOrNull
            ?: (addObj["front_seat_price"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
            ?: (addObj["front_seat_price"] as? JsonPrimitive)?.content?.toIntOrNull()
    }
    val resolvedFrontSeatPrice = fromSeatOptionsPrice
        ?: frontSeatPrice
        ?: fromAdditionalPrice
        ?: 0

    val fromAdditionalAvail = parsedAdditionalData?.let { addObj ->
        (addObj["front_seat_is_available"] as? JsonPrimitive)?.booleanOrNull
            ?: (addObj["front_seat_is_available"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull()
            ?: (addObj["is_front_seat_available"] as? JsonPrimitive)?.booleanOrNull
            ?: (addObj["is_front_seat_available"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull()
    }
    val resolvedFrontSeatAvailable = frontSeatIsAvailable
        ?: isFrontSeatAvailable
        ?: fromAdditionalAvail
        ?: if (seatOptions.isNotEmpty()) seatOptions.any { it.seatType == 2 || it.seatType == 1 }
           else if (resolvedFrontSeatPrice > 0) true
           else false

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
        destinationPrices = destPricesMap,
        passengersList = emptyList(),
        isDriverVerified = true,
        departureDistanceKm = 0.5,
        arrivalDistanceKm = 0.5,
        durationMinutes = durMinutes,
        frontSeatIsAvailable = resolvedFrontSeatAvailable,
        frontSeatPrice = resolvedFrontSeatPrice,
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

