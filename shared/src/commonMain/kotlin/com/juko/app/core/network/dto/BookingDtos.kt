package com.juko.app.core.network.dto

import com.juko.app.core.config.AppConfig
import com.juko.app.core.model.CustomerBookingModel
import com.juko.app.core.model.PassengerEntry
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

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
 * Request payload for PUT /v1/rides/customer/bookings/{id}/update/
 * Customer cancels a booking by sending booking_status = 4 (CANCELLED).
 */
@Serializable
data class CustomerUpdateBookingInputDto(
    @SerialName("booking_status") val bookingStatus: Int = 4,
    @SerialName("reason") val reason: String? = null
)

/**
 * Request payload for PUT /v1/rides/driver/bookings/{id}/update/
 * Driver updates a booking: 2 = CONFIRMED, 3 = REJECTED, 4 = CANCELLED.
 */
@Serializable
data class DriverUpdateBookingInputDto(
    @SerialName("booking_status") val bookingStatus: Int,
    @SerialName("reason") val reason: String? = null
)

/**
 * Detailed booking payload returned by backend for Create / Update.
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

// --- Retrieve Booking Response Models (GET /v1/rides/bookings/{id}/retrieve) ---

@Serializable
data class BookingDriverDto(
    @SerialName("id") val id: Int = 0,
    @SerialName("name") val name: String = "",
    @SerialName("email") val email: String? = null,
    @SerialName("phone_number") val phoneNumber: String? = null,
    @SerialName("profile_image") val profileImage: String? = null
)

@Serializable
data class BookingVehicleDto(
    @SerialName("id") val id: Int = 0,
    @SerialName("uuid") val uuid: String? = null,
    @SerialName("plate_number") val plateNumber: String? = null,
    @SerialName("seats_capacity") val seatsCapacity: Int? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("model") val model: String? = null,
    @SerialName("has_roof_rack") val hasRoofRack: Boolean? = null,
    @SerialName("driver") val driver: JsonElement? = null
)

@Serializable
data class BookingRideDetailDto(
    @SerialName("id") val id: Int = 0,
    @SerialName("driver") val driver: JsonElement? = null,
    @SerialName("driver_id") val driverId: JsonElement? = null,
    @SerialName("vehicle") val vehicle: BookingVehicleDto? = null,
    @SerialName("source") val source: String = "",
    @SerialName("destination") val destination: String = "",
    @SerialName("start_time") val startTime: String? = null,
    @SerialName("end_time") val endTime: String? = null,
    @Serializable(with = LenientStringSerializer::class)
    @SerialName("price_per_seat") val pricePerSeat: String? = null,
    @SerialName("available_seats") val availableSeats: Int? = null,
    @SerialName("allow_full_vehicle") val allowFullVehicle: Boolean? = null,
    @Serializable(with = LenientStringSerializer::class)
    @SerialName("whole_car_price") val wholeCarPrice: String? = null,
    @SerialName("auto_accept_booking") val autoAcceptBooking: Boolean? = null,
    @SerialName("status") val status: Int? = null,
    @SerialName("front_seat_is_available") val frontSeatIsAvailable: Boolean? = null,
    @SerialName("source_point") val sourcePoint: BookingPointDto? = null,
    @SerialName("destination_point") val destinationPoint: BookingPointDto? = null,
    @SerialName("additional_data") val additionalData: JsonElement? = null
)

/**
 * Output data model for GET /v1/rides/bookings/{id}/retrieve
 */
@Serializable
data class RetrieveBookingDetailOutputDto(
    @SerialName("id") val id: Int = 0,
    @SerialName("source_point") val sourcePoint: BookingPointDto? = null,
    @SerialName("destination_point") val destinationPoint: BookingPointDto? = null,
    @SerialName("ride") val ride: BookingRideDetailDto? = null,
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
    @SerialName("customer") val customer: JsonElement? = null
)

/**
 * Top-level response wrapper for GET /v1/rides/bookings/{id}/retrieve
 */
@Serializable
data class RetrieveBookingApiResponseDto(
    @SerialName("data") val data: RetrieveBookingDetailOutputDto? = null,
    @SerialName("errors") val errors: JsonElement? = null
)

/**
 * Top-level response wrapper for GET /v1/rides/bookings/list/
 */
@Serializable
data class ListCustomerBookingsApiResponseDto(
    @SerialName("data") val data: List<RetrieveBookingDetailOutputDto> = emptyList(),
    @SerialName("errors") val errors: JsonElement? = null,
    @SerialName("next_page") val nextPage: JsonElement? = null,
    @SerialName("previous_page") val previousPage: JsonElement? = null,
    @SerialName("total") val total: Int? = null
)

// --- Driver Ride Bookings Response Models (GET /v1/rides/{id}/driver/bookings/) ---

@Serializable
data class BookingCustomerDto(
    @SerialName("id") val id: Int = 0,
    @SerialName("name") val name: String = "",
    @SerialName("email") val email: String? = null,
    @SerialName("phone_number") val phoneNumber: String? = null,
    @SerialName("profile_image") val profileImage: String? = null
)

@Serializable
data class DriverRideBookingItemDto(
    @SerialName("id") val id: Int = 0,
    @SerialName("source_point") val sourcePoint: BookingPointDto? = null,
    @SerialName("destination_point") val destinationPoint: BookingPointDto? = null,
    @SerialName("customer") val customer: JsonElement? = null,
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
    @SerialName("ride") val ride: Int? = null
)

@Serializable
data class DriverRideBookingsApiResponseDto(
    @SerialName("data") val data: List<DriverRideBookingItemDto> = emptyList(),
    @SerialName("errors") val errors: JsonElement? = null,
    @SerialName("next_page") val nextPage: JsonElement? = null,
    @SerialName("previous_page") val previousPage: JsonElement? = null,
    @SerialName("total") val total: Int? = null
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
    driverNameFallback: String = "Driver",
    driverAvatarFallback: String? = null,
    vehicleNameFallback: String = "Car",
    driverIdFallback: Int = 0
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
        status = bookingStatus.toBookingStatusString(),
        driverId = driverIdFallback
    )
}

fun RetrieveBookingDetailOutputDto.toDomain(
    existingBooking: CustomerBookingModel? = null
): CustomerBookingModel {
    val fareInt = totalAmount?.toDoubleOrNull()?.toInt()
        ?: totalAmount?.toIntOrNull()
        ?: existingBooking?.totalFare
        ?: 0
    val pin = if (uuid.isNotBlank()) uuid.takeLast(4).uppercase() else (existingBooking?.boardingPin?.ifBlank { null } ?: "")
    val departureDisplay = formatIsoDisplayTime(ride?.startTime)
    val departureDateDisplay = formatIsoDisplayDate(ride?.startTime)
    val vehicleDisplayName = listOfNotNull(ride?.vehicle?.name, ride?.vehicle?.model, ride?.vehicle?.plateNumber)
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(" • ")
        .ifBlank { existingBooking?.vehicleName?.ifBlank { null } ?: "Car" }

    val parsedDriverObj = when (val d = ride?.driver) {
        is JsonObject -> d
        else -> null
    }

    val resolvedDriverName = (parsedDriverObj?.get("name") as? JsonPrimitive)?.content?.ifBlank { null }
        ?: (parsedDriverObj?.get("full_name") as? JsonPrimitive)?.content?.ifBlank { null }
        ?: existingBooking?.driverName?.ifBlank { null }
        ?: "Driver"

    val rawAvatar = (parsedDriverObj?.get("profile_image") as? JsonPrimitive)?.content
        ?: (parsedDriverObj?.get("avatar") as? JsonPrimitive)?.content
        ?: existingBooking?.driverAvatar

    val resolvedDriverAvatar = when {
        rawAvatar.isNullOrBlank() -> null
        rawAvatar.startsWith("http://") || rawAvatar.startsWith("https://") -> rawAvatar
        else -> "${AppConfig.baseUrl.trimEnd('/')}/${rawAvatar.trimStart('/')}"
    }

    val resolvedDriverId = when (val d = ride?.driver) {
        is JsonObject -> {
            val userObj = d["user"] as? JsonObject
            (userObj?.get("id") as? JsonPrimitive)?.intOrNull
                ?: (userObj?.get("id") as? JsonPrimitive)?.content?.toIntOrNull()
                ?: (d["id"] as? JsonPrimitive)?.intOrNull
                ?: (d["id"] as? JsonPrimitive)?.content?.toIntOrNull()
                ?: (d["user_id"] as? JsonPrimitive)?.intOrNull
                ?: (d["user_id"] as? JsonPrimitive)?.content?.toIntOrNull()
                ?: existingBooking?.driverId
                ?: 0
        }
        is JsonPrimitive -> d.intOrNull ?: d.content.toIntOrNull() ?: existingBooking?.driverId ?: 0
        else -> (ride?.driverId as? JsonPrimitive)?.intOrNull
            ?: (ride?.driverId as? JsonPrimitive)?.content?.toIntOrNull()
            ?: existingBooking?.driverId
            ?: 0
    }

    return CustomerBookingModel(
        id = id.toString(),
        rideId = (ride?.id ?: existingBooking?.rideId?.toIntOrNull() ?: 0).toString(),
        origin = source.ifBlank { ride?.source ?: existingBooking?.origin ?: "Pickup" },
        boardingStop = source.ifBlank { ride?.source ?: existingBooking?.boardingStop ?: "Pickup" },
        destination = destination.ifBlank { ride?.destination ?: existingBooking?.destination ?: "Destination" },
        departureDate = departureDateDisplay.ifBlank { existingBooking?.departureDate ?: "Today" },
        departureTime = departureDisplay.ifBlank { existingBooking?.departureTime ?: "08:00 AM" },
        driverName = resolvedDriverName,
        driverAvatar = resolvedDriverAvatar,
        vehicleName = vehicleDisplayName,
        seatsBooked = seatsBooked,
        totalFare = fareInt,
        boardingPin = pin,
        status = bookingStatus.toBookingStatusString(),
        driverId = resolvedDriverId
    )
}

fun DriverRideBookingItemDto.toCustomerBookingModel(rideIdFallback: String = ""): CustomerBookingModel {
    val fareInt = totalAmount?.toDoubleOrNull()?.toInt()
        ?: totalAmount?.toIntOrNull()
        ?: 0
    val pin = if (uuid.isNotBlank()) uuid.takeLast(4).uppercase() else ""
    return CustomerBookingModel(
        id = id.toString(),
        rideId = (ride?.toString()) ?: rideIdFallback,
        origin = source,
        boardingStop = source,
        destination = destination,
        departureDate = "Today",
        departureTime = "08:00 AM",
        driverName = "You",
        driverAvatar = null,
        vehicleName = "Car",
        seatsBooked = seatsBooked,
        totalFare = fareInt,
        boardingPin = pin,
        status = bookingStatus.toBookingStatusString()
    )
}

fun DriverRideBookingItemDto.toPassengerEntry(): PassengerEntry {
    val fareInt = totalAmount?.toDoubleOrNull()?.toInt()
        ?: totalAmount?.toIntOrNull()
        ?: 0
    val custObj = when (val c = customer) {
        is JsonObject -> c
        else -> null
    }
    val custName = (custObj?.get("name") as? JsonPrimitive)?.content?.ifBlank { null }
        ?: (custObj?.get("full_name") as? JsonPrimitive)?.content?.ifBlank { null }
        ?: "Passenger"
    val custPhone = (custObj?.get("phone_number") as? JsonPrimitive)?.content?.ifBlank { null }
        ?: (custObj?.get("phone") as? JsonPrimitive)?.content?.ifBlank { null }
        ?: (custObj?.get("email") as? JsonPrimitive)?.content
        ?: ""
    val rawAvatar = (custObj?.get("profile_image") as? JsonPrimitive)?.content
        ?: (custObj?.get("avatar") as? JsonPrimitive)?.content
    val resolvedAvatar = when {
        rawAvatar.isNullOrBlank() -> null
        rawAvatar.startsWith("http://") || rawAvatar.startsWith("https://") -> rawAvatar
        else -> "${AppConfig.baseUrl.trimEnd('/')}/${rawAvatar.trimStart('/')}"
    }
    val custId = when (val c = customer) {
        is JsonObject -> {
            val userObj = c["user"] as? JsonObject
            (userObj?.get("id") as? JsonPrimitive)?.intOrNull
                ?: (userObj?.get("id") as? JsonPrimitive)?.content?.toIntOrNull()
                ?: (c["id"] as? JsonPrimitive)?.intOrNull
                ?: (c["id"] as? JsonPrimitive)?.content?.toIntOrNull()
                ?: (c["customer_id"] as? JsonPrimitive)?.intOrNull
                ?: (c["customer_id"] as? JsonPrimitive)?.content?.toIntOrNull()
                ?: 0
        }
        is JsonPrimitive -> c.intOrNull ?: c.content.toIntOrNull() ?: 0
        else -> 0
    }
    return PassengerEntry(
        id = id.toString(),
        name = custName,
        boardingStop = source.ifBlank { "Pickup Stop" },
        seats = seatsBooked,
        totalFare = fareInt,
        phone = custPhone,
        avatar = resolvedAvatar,
        status = bookingStatus.toBookingStatusString(),
        bookingStatus = bookingStatus ?: 1,
        destination = destination,
        customerId = custId,
        rideId = ride ?: 0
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
    @SerialName("status") val status: String = "Confirmed",
    @SerialName("driver_id") val driverId: Int = 0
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
    status = status,
    driverId = driverId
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
    status = status,
    driverId = driverId
)
