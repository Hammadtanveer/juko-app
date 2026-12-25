package com.juko.app.core.data.repository



import com.juko.app.core.config.AppConfig

import com.juko.app.core.data.RideStateManager

import com.juko.app.core.data.TokenManager

import com.juko.app.core.domain.repository.BookingRepository

import com.juko.app.core.location.DefaultPlacesAutocompleteService

import com.juko.app.core.location.PlacesAutocompleteService


import com.juko.app.core.model.CustomerBookingModel

import com.juko.app.core.model.HistoryRideModel

import com.juko.app.core.network.createJson

import com.juko.app.core.network.dto.BookingSeatItemDto

import com.juko.app.core.network.dto.CreateBookingApiResponseDto

import com.juko.app.core.network.dto.CreateBookingInputDto

import com.juko.app.core.network.dto.CreateRatingRequestDto


import com.juko.app.core.network.dto.CustomerUpdateBookingInputDto

import com.juko.app.core.network.dto.DriverRideBookingsApiResponseDto

import com.juko.app.core.network.dto.DriverUpdateBookingInputDto

import com.juko.app.core.network.dto.ListCustomerBookingsApiResponseDto

import com.juko.app.core.network.dto.ListRatingResponseDto

import com.juko.app.core.network.dto.RetrieveBookingApiResponseDto

import com.juko.app.core.network.dto.toCustomerBookingModel

import com.juko.app.core.network.dto.toDomain

import com.juko.app.core.network.dto.toPassengerEntry

import com.juko.app.core.network.dto.toUserReviewItem

import com.juko.app.feature.sidebar.presentation.UserReviewItem

import io.ktor.client.request.parameter

import com.juko.app.feature.profile.domain.DriverProfileManager

import kotlinx.datetime.Clock

import io.ktor.client.HttpClient

import io.ktor.client.call.body

import io.ktor.client.request.get

import io.ktor.client.request.header

import io.ktor.client.request.patch

import io.ktor.client.request.post

import io.ktor.client.request.put

import io.ktor.client.request.setBody

import io.ktor.client.statement.bodyAsText

import io.ktor.http.ContentType

import io.ktor.http.contentType

import io.ktor.http.isSuccess

import kotlinx.coroutines.flow.StateFlow

import kotlinx.serialization.json.JsonArray

import kotlinx.serialization.json.JsonObject

import kotlinx.serialization.json.JsonPrimitive

import kotlinx.serialization.json.buildJsonObject

import kotlinx.serialization.json.put

import com.juko.app.core.util.JukoLogger

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import com.juko.app.core.data.AuthStateManager



/**

 * Repository implementation for managing passenger bookings, driver requests, and ride reviews.

 * Connects to Ktor HTTP endpoints with automatic RideStateManager synchronization.

 */

class BookingRepositoryImpl(

    private val httpClient: HttpClient,

    private val appConfig: AppConfig = AppConfig,

    private val tokenManager: TokenManager? = null,

    private val placesService: PlacesAutocompleteService = DefaultPlacesAutocompleteService()

) : BookingRepository {



    private val json = createJson()
    private val bookingCreateMutex = Mutex()
    // Keep the original operation identity after an ambiguous response. Never change its payload.
    private val pendingBookingKeys = mutableMapOf<Triple<String, Int?, CreateBookingInputDto>, String>()



    override val customerBookings: StateFlow<List<CustomerBookingModel>> = RideStateManager.customerBookings
    override val rideHistory: StateFlow<List<HistoryRideModel>> = RideStateManager.rideHistory

    override val selectedRidesTab: StateFlow<Int> = RideStateManager.selectedRidesTab



    override fun selectRidesTab(tabIndex: Int) {

        RideStateManager.selectRidesTab(tabIndex)

    }



    override suspend fun getCustomerBookings(bookingStatus: List<Int>?): List<CustomerBookingModel> {

        return try {

            val urlBuilder = StringBuilder("${appConfig.baseUrl}/v1/rides/bookings/customer/list/")

            if (!bookingStatus.isNullOrEmpty()) {

                val queryParams = bookingStatus.joinToString("&") { "booking_status=$it" }

                urlBuilder.append("?$queryParams")

            }

            val requestUrl = urlBuilder.toString()

            JukoLogger.d("BookingAPI", "--> GET $requestUrl")

            val response = httpClient.get(requestUrl) {

                header("Product", "ride_sharing")

                header("X-Product", "ride_sharing")

                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")

            }

            val responseText = response.bodyAsText()

            JukoLogger.response("BookingAPI", response.status.value, responseText)



            if (response.status.isSuccess()) {

                val apiResponse = json.decodeFromString<ListCustomerBookingsApiResponseDto>(responseText)

                val domainList = apiResponse.data.map { dto ->

                    val existing = RideStateManager.getBookingById(dto.id.toString())

                    dto.toDomain(existingBooking = existing)

                }

                RideStateManager.setCustomerBookings(domainList)

                domainList

            } else {

                RideStateManager.customerBookings.value

            }

        } catch (e: Exception) {

            JukoLogger.e("BookingAPI", "getCustomerBookings error: ${e.message}")

            RideStateManager.customerBookings.value

        }

    }



    override suspend fun getBookingById(bookingId: String): CustomerBookingModel? {

        val normalizedId = bookingId.trim().removePrefix("booking_").removePrefix("bk_")

        val numericId = normalizedId.toIntOrNull()?.takeIf { it > 0 }

        if (numericId == null) {

            return RideStateManager.getBookingById(normalizedId) ?: RideStateManager.getBookingById(bookingId)

        }

        return try {

            JukoLogger.d("BookingAPI", "--> GET ${appConfig.baseUrl}/v1/rides/bookings/$numericId/retrieve/")

            val response = httpClient.get("${appConfig.baseUrl}/v1/rides/bookings/$numericId/retrieve/") {

                header("Product", "ride_sharing")

                header("X-Product", "ride_sharing")

                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")

            }

            val responseText = response.bodyAsText()

            JukoLogger.response("BookingAPI", response.status.value, responseText)



            if (response.status.isSuccess()) {

                val existing = RideStateManager.getBookingById(normalizedId) ?: RideStateManager.getBookingById(bookingId)

                val apiResponse = json.decodeFromString<RetrieveBookingApiResponseDto>(responseText)

                val bookingData = apiResponse.data

                if (bookingData != null) {

                    val domainBooking = bookingData.toDomain(existingBooking = existing)

                    RideStateManager.addCustomerBooking(domainBooking)

                    domainBooking

                } else {

                    existing

                }

            } else {

                RideStateManager.getBookingById(bookingId)

            }

        } catch (e: Exception) {

            JukoLogger.e("BookingAPI", "getBookingById error: ${e.message}")

            RideStateManager.getBookingById(bookingId)

        }

    }



    override suspend fun getDriverRideBookings(rideId: String, bookingStatus: List<Int>?): List<CustomerBookingModel> {

        val numericId = rideId.toIntOrNull() ?: rideId.filter { it.isDigit() }.toIntOrNull()

        if (numericId == null) {

            val pub = RideStateManager.publishedRides.value.find { it.id == rideId }

            return pub?.passengersList?.map { p ->

                CustomerBookingModel(

                    id = p.id,

                    rideId = rideId,

                    origin = pub.origin,

                    boardingStop = p.boardingStop,

                    destination = pub.destination,

                    departureDate = pub.departureDate,

                    departureTime = pub.departureTime,

                    driverName = "You",

                    driverAvatar = null,

                    vehicleName = pub.vehicleName,

                    seatsBooked = p.seats,

                    totalFare = p.totalFare,

                    status = p.status.ifBlank { "Unknown" }

                )

            } ?: emptyList()

        }



        return try {

            val urlBuilder = StringBuilder("${appConfig.baseUrl}/v1/rides/$numericId/driver/bookings/")

            if (!bookingStatus.isNullOrEmpty()) {

                val queryParams = bookingStatus.joinToString("&") { "booking_status=$it" }

                urlBuilder.append("?$queryParams")

            }

            val requestUrl = urlBuilder.toString()

            JukoLogger.d("BookingAPI", "--> GET $requestUrl")

            val response = httpClient.get(requestUrl) {

                header("Product", "ride_sharing")

                header("X-Product", "ride_sharing")

                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")

            }

            val responseText = response.bodyAsText()

            JukoLogger.response("BookingAPI", response.status.value, responseText)



            if (response.status.isSuccess()) {

                val apiResponse = json.decodeFromString<DriverRideBookingsApiResponseDto>(responseText)

                val bookingDtos = apiResponse.data

                val domainBookings = bookingDtos.map { it.toCustomerBookingModel(rideId) }

                val passengerEntries = bookingDtos.map { it.toPassengerEntry() }



                RideStateManager.updateRidePassengers(rideId, passengerEntries)



                // If autoAcceptBooking is enabled on this ride, automatically send accept requests to backend

                val publishedRide = RideStateManager.publishedRides.value.find { it.id == rideId }

                val acceptedIds = mutableSetOf<String>()

                if (publishedRide?.autoAcceptBooking == true) {

                    val pending = passengerEntries.filter { it.bookingStatus == 1 }

                    pending.forEach { p ->

                        try {

                            if (acceptRequest(p.id)) {

                                acceptedIds.addAll(p.id.split(",").map { it.trim() }.filter { it.isNotBlank() })

                            }

                        } catch (e: CancellationException) {

                            throw e

                        } catch (e: Exception) {

                            JukoLogger.e("BookingAPI", "Auto acceptRequest error for ${p.id}: ${e.message}")

                        }

                    }

                }



                if (acceptedIds.isEmpty()) {

                    domainBookings

                } else {

                    domainBookings.map { booking ->

                        if (booking.id in acceptedIds) booking.copy(status = "Confirmed") else booking

                    }

                }

            } else {

                val errorMsg = extractErrorMessage(response.status.value, responseText)

                JukoLogger.e("BookingAPI", "getDriverRideBookings failed (${response.status.value}): $errorMsg")

                emptyList()

            }

        } catch (e: Exception) {

            JukoLogger.e("BookingAPI", "getDriverRideBookings error: ${e.message}")

            emptyList()

        }

    }



    override suspend fun bookRide(

        rideId: String,

        pickupStopIndex: Int,

        seats: Int,

        isFrontSeat: Boolean,

        isWindowSeat: Boolean,

        passengerName: String,

        source: String?,

        destination: String?,

        pickupLatitude: Double?,

        pickupLongitude: Double?,

        destinationLatitude: Double?,

        destinationLongitude: Double?,

        bookingType: Int,

        driverName: String?,

        driverAvatar: String?,

        vehicleName: String?,

        departureDate: String?,

        departureTime: String?,

        driverId: Int,

        isFrontSeatAvailable: Boolean,

        isWholeCar: Boolean,

        rideStopId: Int?

    ): Result<CustomerBookingModel> {

        val numericRideId = rideId.toIntOrNull() ?: rideId.filter { it.isDigit() }.toIntOrNull() ?: 0



        // 1. Resolve source and destination locations

        val publishedRide = RideStateManager.publishedRides.value.find { it.id == rideId }

        val finalSource = source?.ifBlank { null }

            ?: publishedRide?.routeLocations?.getOrNull(pickupStopIndex)?.name

            ?: publishedRide?.origin

            ?: "Pickup"



        val finalDestination = destination?.ifBlank { null }

            ?: publishedRide?.routeLocations?.lastOrNull()?.name

            ?: publishedRide?.destination

            ?: "Destination"



        val resolvedDriverName = driverName?.ifBlank { null }

            ?: publishedRide?.driverName?.ifBlank { null }

            ?: "Driver"

        val resolvedDriverAvatar = driverAvatar ?: publishedRide?.driverAvatar

        val resolvedVehicleName = vehicleName?.ifBlank { null }

            ?: publishedRide?.vehicleName?.ifBlank { null }

            ?: "Car"

        val resolvedDepartureDate = departureDate?.ifBlank { null }

            ?: publishedRide?.departureDate?.ifBlank { null }

            ?: "Today"

        val resolvedDepartureTime = departureTime?.ifBlank { null }

            ?: publishedRide?.departureTime?.ifBlank { null }

            ?: "08:00 AM"

        val resolvedDriverId = if (driverId > 0) driverId else (publishedRide?.driverId ?: 0)



        // 2. Resolve coordinates (with places autocomplete fallback if coordinates not provided)

        val resolvedPickupCoords = if (pickupLatitude == null || pickupLongitude == null) {

            placesService.resolveCoordinatesForPlace(finalSource)

        } else {

            Pair(pickupLatitude, pickupLongitude)

        }

        val safePickupLat = resolvedPickupCoords?.first

            ?: publishedRide?.routeLocations?.firstOrNull { it.name.equals(finalSource, ignoreCase = true) }?.latitude

            ?: publishedRide?.routeLocations?.firstOrNull { it.isSource }?.latitude

        val safePickupLng = resolvedPickupCoords?.second

            ?: publishedRide?.routeLocations?.firstOrNull { it.name.equals(finalSource, ignoreCase = true) }?.longitude

            ?: publishedRide?.routeLocations?.firstOrNull { it.isSource }?.longitude



        if (safePickupLat == null || safePickupLng == null) {

            return Result.failure(IllegalArgumentException("We couldn't find your pickup location. Please select it again. (Unable to resolve valid geographic coordinates for pickup location: $finalSource)"))

        }



        val resolvedDestCoords = if (destinationLatitude == null || destinationLongitude == null) {

            placesService.resolveCoordinatesForPlace(finalDestination)

        } else {

            Pair(destinationLatitude, destinationLongitude)

        }

        val safeDestLat = resolvedDestCoords?.first

            ?: publishedRide?.routeLocations?.firstOrNull { it.name.equals(finalDestination, ignoreCase = true) }?.latitude

            ?: publishedRide?.routeLocations?.firstOrNull { it.isDestination }?.latitude

        val safeDestLng = resolvedDestCoords?.second

            ?: publishedRide?.routeLocations?.firstOrNull { it.name.equals(finalDestination, ignoreCase = true) }?.longitude

            ?: publishedRide?.routeLocations?.firstOrNull { it.isDestination }?.longitude



        if (safeDestLat == null || safeDestLng == null) {

            return Result.failure(IllegalArgumentException("We couldn't find your destination. Please select it again. (Unable to resolve valid geographic coordinates for destination location: $finalDestination)"))

        }



        // 3. For individual seat bookings, booking_type must strictly be 1 (SEAT).

        // booking_type = 2 (WHOLE_CAR) is reserved exclusively for explicit full vehicle bookings.

        val safeBookingType = if (isWholeCar) 2 else if (bookingType == 2) 1 else bookingType



        // 3. Resolve seat type: 2 for Front seat, 1 for Normal seat (always Normal for whole-car)

        val seatType = when {

            isWholeCar -> 1

            isFrontSeat -> 2 // 2: Front seat per backend Enum

            else -> 1 // 1: Normal seat per backend Enum

        }



        val seatItems = when {
            safeBookingType == 2 -> emptyList()
            isFrontSeat && seats > 1 -> listOf(
                BookingSeatItemDto(seatType = 2, count = 1),
                BookingSeatItemDto(seatType = 1, count = seats - 1)
            )
            else -> listOf(BookingSeatItemDto(seatType = seatType, count = seats))
        }

        val resolvedRideStopId = if (safeBookingType == 2 || isWholeCar || pickupStopIndex <= 0) {
            null
        } else {
            rideStopId?.takeIf { it > 0 }
                ?: publishedRide?.routeLocations?.getOrNull(pickupStopIndex)
                    ?.takeIf { !it.isSource && !it.isDestination }
                    ?.backendStopId
                    ?.takeIf { it > 0 }
        }

        val inputDto = CreateBookingInputDto(

            ride = numericRideId,

            bookingType = safeBookingType,

            seats = seatItems,

            source = finalSource,

            destination = finalDestination,

            pickupLatitude = formatCoordinate(safePickupLat),

            pickupLongitude = formatCoordinate(safePickupLng),

            destinationLatitude = formatCoordinate(safeDestLat),

            destinationLongitude = formatCoordinate(safeDestLng),

            rideStop = resolvedRideStopId

        )



        if (isFrontSeat && (!isFrontSeatAvailable || publishedRide?.frontSeatIsAvailable == false)) {
            return Result.failure(IllegalArgumentException("The front seat is no longer available. Please choose another seat."))
        }



        if (!bookingCreateMutex.tryLock()) {
            return Result.failure(IllegalStateException("A booking request is already in progress."))
        }
        return try {

            val result = executeCreateBookingApi(

                inputDto = inputDto,

                finalSource = finalSource,

                finalDestination = finalDestination,

                resolvedDepartureDate = resolvedDepartureDate,

                resolvedDepartureTime = resolvedDepartureTime,

                resolvedDriverName = resolvedDriverName,

                resolvedDriverAvatar = resolvedDriverAvatar,

                resolvedVehicleName = resolvedVehicleName,

                resolvedDriverId = resolvedDriverId

            )



            if (result.isSuccess) {

                val domainBooking = result.getOrThrow()

                RideStateManager.addCustomerBooking(domainBooking)



                // Update local published ride seat count if present

                if (publishedRide != null) {

                    RideStateManager.bookRide(

                        rideId = rideId,

                        pickupStopIndex = pickupStopIndex,

                        seats = seats,

                        isFrontSeat = isFrontSeat,

                        isWindowSeat = isWindowSeat,

                        passengerName = passengerName,

                        driverName = resolvedDriverName,

                        driverAvatar = resolvedDriverAvatar,

                        vehicleName = resolvedVehicleName,

                        departureDate = resolvedDepartureDate,

                        departureTime = resolvedDepartureTime

                    )

                }



                Result.success(domainBooking)

            } else {

                result

            }

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {

            JukoLogger.e("BookingAPI", "Create booking error: ${e.message}")

            Result.failure(e)

        } finally {
            bookingCreateMutex.unlock()
        }

    }



    override suspend fun cancelBooking(bookingId: String, reason: String?): Boolean {

        val numericId = bookingId.toIntOrNull() ?: bookingId.filter { it.isDigit() }.toIntOrNull()

        if (numericId == null) {

            return RideStateManager.cancelBooking(bookingId)

        }



        return try {

            val inputDto = CustomerUpdateBookingInputDto(

                bookingStatus = 4, // 4: CANCELLED

                reason = reason

            )

            JukoLogger.d("BookingAPI", "--> PUT ${appConfig.baseUrl}/v1/rides/customer/bookings/$numericId/update/")

            val response = httpClient.put("${appConfig.baseUrl}/v1/rides/customer/bookings/$numericId/update/") {

                contentType(ContentType.Application.Json)

                header("Product", "ride_sharing")

                header("X-Product", "ride_sharing")

                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")

                setBody(inputDto)

            }

            val responseText = response.bodyAsText()

            JukoLogger.response("BookingAPI", response.status.value, responseText)



            if (response.status.isSuccess()) {

                val apiResponse = json.decodeFromString<CreateBookingApiResponseDto>(responseText)

                val bookingData = apiResponse.data

                if (bookingData != null) {

                    val domainBooking = bookingData.toDomain()

                    RideStateManager.addCustomerBooking(domainBooking)

                }

                RideStateManager.cancelBooking(bookingId)

                true

            } else {

                val errorMsg = extractErrorMessage(response.status.value, responseText)

                JukoLogger.e("BookingAPI", "cancelBooking failed (${response.status.value}): $errorMsg")

                false

            }

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            JukoLogger.e("BookingAPI", "cancelBooking error: ${e.message}")

            false

        }

    }



    override suspend fun acceptRequest(requestId: String): Boolean {

        val ids = requestId.split(",").map { it.trim() }.filter { it.isNotBlank() }

        if (ids.isEmpty()) return false



        var allSuccess = true

        for (singleId in ids) {

            val numericId = singleId.toIntOrNull() ?: singleId.filter { it.isDigit() }.toIntOrNull()

            if (numericId == null) continue



            try {

                val payload = buildJsonObject {

                    put("booking_status", 2) // 2: CONFIRMED

                    put("status", 2)

                }

                val primaryUrl = "${appConfig.baseUrl}/v1/rides/driver/bookings/$numericId/update/"

                JukoLogger.d("BookingAPI", "--> PUT $primaryUrl payload=$payload")

                var response = httpClient.put(primaryUrl) {

                    contentType(ContentType.Application.Json)

                    header("Product", "ride_sharing")

                    header("X-Product", "ride_sharing")

                    header("X-Tunnel-Skip-Anti-Phishing-Page", "1")

                    setBody(payload)

                }

                var responseText = response.bodyAsText()

                JukoLogger.response("BookingAPI", response.status.value, responseText)



                if (!response.status.isSuccess() && response.status.value == 405) {

                    JukoLogger.d("BookingAPI", "--> PATCH $primaryUrl payload=$payload")

                    response = httpClient.patch(primaryUrl) {

                        contentType(ContentType.Application.Json)

                        header("Product", "ride_sharing")

                        header("X-Product", "ride_sharing")

                        header("X-Tunnel-Skip-Anti-Phishing-Page", "1")

                        setBody(payload)

                    }

                    responseText = response.bodyAsText()

                    JukoLogger.response("BookingAPI", response.status.value, responseText)

                }



                if (response.status.isSuccess()) {

                    RideStateManager.acceptRequest(singleId)

                } else {

                    val errorMsg = extractErrorMessage(response.status.value, responseText)

                    JukoLogger.e("BookingAPI", "acceptRequest failed for $numericId (${response.status.value}): $errorMsg")

                    allSuccess = false

                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                JukoLogger.e("BookingAPI", "acceptRequest error for $numericId: ${e.message}")

                allSuccess = false

            }

        }

        return allSuccess

    }



    override suspend fun rejectRequest(requestId: String, reason: String?): Boolean {

        val ids = requestId.split(",").map { it.trim() }.filter { it.isNotBlank() }

        if (ids.isEmpty()) return false



        var allSuccess = true

        for (singleId in ids) {

            val numericId = singleId.toIntOrNull() ?: singleId.filter { it.isDigit() }.toIntOrNull()

            if (numericId == null) continue



            try {

                val payload = buildJsonObject {

                    put("booking_status", 3) // 3: REJECTED

                    put("status", 3)

                    if (!reason.isNullOrBlank()) {

                        put("reason", reason)

                    }

                }

                val primaryUrl = "${appConfig.baseUrl}/v1/rides/driver/bookings/$numericId/update/"

                JukoLogger.d("BookingAPI", "--> PUT $primaryUrl payload=$payload")

                var response = httpClient.put(primaryUrl) {

                    contentType(ContentType.Application.Json)

                    header("Product", "ride_sharing")

                    header("X-Product", "ride_sharing")

                    header("X-Tunnel-Skip-Anti-Phishing-Page", "1")

                    setBody(payload)

                }

                var responseText = response.bodyAsText()

                JukoLogger.response("BookingAPI", response.status.value, responseText)



                if (!response.status.isSuccess() && response.status.value == 405) {

                    JukoLogger.d("BookingAPI", "--> PATCH $primaryUrl payload=$payload")

                    response = httpClient.patch(primaryUrl) {

                        contentType(ContentType.Application.Json)

                        header("Product", "ride_sharing")

                        header("X-Product", "ride_sharing")

                        header("X-Tunnel-Skip-Anti-Phishing-Page", "1")

                        setBody(payload)

                    }

                    responseText = response.bodyAsText()

                    JukoLogger.response("BookingAPI", response.status.value, responseText)

                }



                if (response.status.isSuccess()) {

                    RideStateManager.rejectRequest(singleId)

                } else {

                    val errorMsg = extractErrorMessage(response.status.value, responseText)

                    JukoLogger.e("BookingAPI", "rejectRequest failed for $numericId (${response.status.value}): $errorMsg")

                    allSuccess = false

                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                JukoLogger.e("BookingAPI", "rejectRequest error for $numericId: ${e.message}")

                allSuccess = false

            }

        }

        return allSuccess

    }



    override suspend fun submitReview(

        rideId: String,

        rating: Int,

        comment: String,

        ratingToId: Int?

    ): Boolean {

        val numericId = rideId.toIntOrNull() ?: rideId.filter { it.isDigit() }.toIntOrNull() ?: 0
        val resolvedRatingToId = ratingToId ?: 0
        if (numericId <= 0 || resolvedRatingToId <= 0) {
            JukoLogger.w("FeedbackAPI", "submitReview aborted: invalid rideId='$rideId' or ratingToId=$resolvedRatingToId")
            return false
        }

        try {

            val formattedRating = "$rating.0"



            val requestDto = CreateRatingRequestDto(

                rideId = numericId,

                ratingToId = resolvedRatingToId,

                rating = formattedRating,

                comment = comment.takeIf { it.isNotBlank() }

            )

            val url = "${appConfig.baseUrl}/v1/feedbacks/ratings/create/"

            JukoLogger.d("FeedbackAPI", "--> POST $url")

            JukoLogger.d("FeedbackAPI", "--> Body: $requestDto")



            val response = httpClient.post(url) {

                contentType(ContentType.Application.Json)

                header("Product", "ride_sharing")

                header("X-Product", "ride_sharing")

                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")

                setBody(requestDto)

            }

            JukoLogger.response("FeedbackAPI", response.status.value, response.bodyAsText())

            if (response.status.isSuccess()) {

                RideStateManager.submitReview(rideId, rating, comment)

                return true

            }

        } catch (e: Exception) {

            JukoLogger.e("FeedbackAPI", "submitReview error: ${e.message}")

        }

        return false

    }



    override suspend fun getRatings(

        page: Int,

        pageSize: Int,

        rideId: Int?,

        ratingToId: Int?

    ): List<UserReviewItem> {

        return try {

            val url = "${appConfig.baseUrl}/v1/feedbacks/ratings/list/"

            JukoLogger.d("FeedbackAPI", "--> GET $url (page=$page, pageSize=$pageSize, rideId=$rideId, ratingToId=$ratingToId)")



            val response = httpClient.get(url) {

                contentType(ContentType.Application.Json)

                header("Product", "ride_sharing")

                header("X-Product", "ride_sharing")

                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")

                parameter("page", page)

                parameter("page_size", pageSize)

                rideId?.let { parameter("ride_id", it) }

                ratingToId?.let { parameter("rating_to_id", it) }

            }



            val responseText = response.bodyAsText()

            JukoLogger.response("FeedbackAPI", response.status.value, responseText)



            if (response.status.isSuccess()) {

                val listResponse = json.decodeFromString<ListRatingResponseDto>(responseText)

                listResponse.data?.map { it.toUserReviewItem() } ?: emptyList()

            } else {

                JukoLogger.e("FeedbackAPI", "getRatings failed with HTTP ${response.status.value}")

                emptyList()

            }

        } catch (e: Exception) {

            JukoLogger.e("FeedbackAPI", "getRatings error: ${e.message}")

            emptyList()

        }

    }



    private suspend fun executeCreateBookingApi(

        inputDto: CreateBookingInputDto,

        finalSource: String,

        finalDestination: String,

        resolvedDepartureDate: String,

        resolvedDepartureTime: String,

        resolvedDriverName: String,

        resolvedDriverAvatar: String?,

        resolvedVehicleName: String,

        resolvedDriverId: Int

    ): Result<CustomerBookingModel> {

        val operation = Triple(appConfig.baseUrl, AuthStateManager.currentUserId.value, inputDto)
        if (pendingBookingKeys.keys.any {
                it.first == operation.first && it.second == operation.second &&
                    it.third.ride == inputDto.ride && it.third != inputDto
            }) {
            return Result.failure(IllegalStateException(
                "A previous booking for this ride has an unknown outcome. Check My Rides before changing the selection."
            ))
        }
        val idempotencyKey = pendingBookingKeys.getOrPut(operation) {
            "book_${Clock.System.now().toEpochMilliseconds()}_${kotlin.random.Random.nextLong().toString(16)}"
        }

        return try {

            JukoLogger.d("BookingAPI", "--> POST ${appConfig.baseUrl}/v1/rides/bookings/create/ (bookingType=${inputDto.bookingType}, seats=${inputDto.seats})")

            val response = httpClient.post("${appConfig.baseUrl}/v1/rides/bookings/create/") {

                contentType(ContentType.Application.Json)

                header("Product", "ride_sharing")

                header("X-Product", "ride_sharing")

                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")

                header("X-Idempotency-Key", idempotencyKey)

                setBody(inputDto)

            }

            val responseText = response.bodyAsText()

            JukoLogger.response("BookingAPI", response.status.value, responseText)



            if (response.status.isSuccess()) {

                val apiResponse = json.decodeFromString<CreateBookingApiResponseDto>(responseText)

                val bookingData = apiResponse.data ?: throw IllegalStateException("Empty booking data received from server")

                val domainBooking = bookingData.toDomain(

                    rideOriginFallback = finalSource,

                    rideDestFallback = finalDestination,

                    departureDateFallback = resolvedDepartureDate,

                    departureTimeFallback = resolvedDepartureTime,

                    driverNameFallback = resolvedDriverName,

                    driverAvatarFallback = resolvedDriverAvatar,

                    vehicleNameFallback = resolvedVehicleName,

                    driverIdFallback = resolvedDriverId

                )

                pendingBookingKeys.remove(operation)
                Result.success(domainBooking)

            } else {

                // Clear only explicit rejection outcomes; retain the key for ambiguous failures.
                if (response.status.value in listOf(400, 401, 403, 404, 405, 422)) {
                    pendingBookingKeys.remove(operation)
                }
                val errorMsg = extractErrorMessage(response.status.value, responseText)

                JukoLogger.e("BookingAPI", "Create booking failed (${response.status.value}): $errorMsg")

                Result.failure(Exception(errorMsg))

            }

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {

            JukoLogger.e("BookingAPI", "Create booking error: ${e.message}")

            Result.failure(e)

        }

    }



    private fun formatCoordinate(value: Double): String {

        val rounded = ((value * 1000000.0).toLong()) / 1000000.0

        return rounded.toString()

    }



    internal fun extractErrorMessage(statusCode: Int, responseBody: String): String {

        return try {

            val jsonElement = json.parseToJsonElement(responseBody)

            if (jsonElement is JsonObject) {

                val errors = jsonElement["errors"]

                if (errors is JsonObject) {

                    val messages = mutableListOf<String>()

                    errors.forEach { (field, errVal) ->

                        when (errVal) {

                            is JsonArray -> {

                                val errList = errVal.mapNotNull { (it as? JsonPrimitive)?.content }

                                messages.add("$field: ${errList.joinToString(", ")}")

                            }

                            is JsonPrimitive -> messages.add("$field: ${errVal.content}")

                            else -> messages.add("$field: $errVal")

                        }

                    }

                    if (messages.isNotEmpty()) return messages.joinToString("\n")

                } else if (errors is JsonPrimitive && errors.content.isNotBlank()) {

                    return errors.content

                } else if (errors is JsonArray) {

                    val errList = errors.mapNotNull { (it as? JsonPrimitive)?.content }

                    if (errList.isNotEmpty()) return errList.joinToString(", ")

                }

                val nonField = jsonElement["non_field_errors"]

                if (nonField is JsonArray) {

                    val errList = nonField.mapNotNull { (it as? JsonPrimitive)?.content }

                    if (errList.isNotEmpty()) return errList.joinToString(", ")

                } else if (nonField is JsonPrimitive && nonField.content.isNotBlank()) {

                    return nonField.content

                }

                val detail = (jsonElement["detail"] as? JsonPrimitive)?.content

                if (!detail.isNullOrBlank()) return detail

                val message = (jsonElement["message"] as? JsonPrimitive)?.content

                if (!message.isNullOrBlank()) return message

            }

            "Request failed with status $statusCode"

        } catch (_: Exception) {

            "Request failed with status $statusCode"

        }

    }

}

