package com.juko.app.core.data

import com.juko.app.core.location.PlaceLocation
import com.juko.app.core.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Central state manager for rides, bookings, requests, and history.
 * Provides unified reactive state and business logic across all screens.
 */
object RideStateManager {

    private val _publishedRides = MutableStateFlow<List<PublishedRideModel>>(emptyList())
    val publishedRides: StateFlow<List<PublishedRideModel>> = _publishedRides.asStateFlow()

    private val _cancelledRideIds = MutableStateFlow<Set<String>>(emptySet())
    val cancelledRideIds: StateFlow<Set<String>> = _cancelledRideIds.asStateFlow()

    private val _customerBookings = MutableStateFlow<List<CustomerBookingModel>>(emptyList())
    val customerBookings: StateFlow<List<CustomerBookingModel>> = _customerBookings.asStateFlow()

    private val _bookingRequests = MutableStateFlow<List<BookingRequestModel>>(emptyList())
    val bookingRequests: StateFlow<List<BookingRequestModel>> = _bookingRequests.asStateFlow()

    private val _rideHistory = MutableStateFlow<List<HistoryRideModel>>(emptyList())
    val rideHistory: StateFlow<List<HistoryRideModel>> = _rideHistory.asStateFlow()

    // Active sub-tab in MyRidesScreen (0: PUBLISH, 1: REQUEST/BOOKING, 2: HISTORY)
    private val _selectedRidesTab = MutableStateFlow(0)
    val selectedRidesTab: StateFlow<Int> = _selectedRidesTab.asStateFlow()

    private val _acceptedBookingIds = MutableStateFlow<Set<String>>(emptySet())
    val acceptedBookingIds: StateFlow<Set<String>> = _acceptedBookingIds.asStateFlow()

    private val _rejectedBookingIds = MutableStateFlow<Set<String>>(emptySet())
    val rejectedBookingIds: StateFlow<Set<String>> = _rejectedBookingIds.asStateFlow()

    fun selectRidesTab(tabIndex: Int) {
        _selectedRidesTab.value = tabIndex
    }

    /**
     * Completely clears in-memory rides, bookings, requests, and history.
     * Called upon user logout to prevent session cross-contamination and data leakage.
     */
    fun reset() {
        _publishedRides.value = emptyList()
        _cancelledRideIds.value = emptySet()
        _customerBookings.value = emptyList()
        _bookingRequests.value = emptyList()
        _rideHistory.value = emptyList()
        _acceptedBookingIds.value = emptySet()
        _rejectedBookingIds.value = emptySet()
        _selectedRidesTab.value = 0
    }

    /**
     * Search active published rides matching origin/stop and destination.
     * Supports boarding at intermediate stops along the route.
     */
    fun searchRides(origin: String, destination: String): List<SearchRideItem> {
        val queryOrigin = origin.trim().lowercase()
        val queryDestination = destination.trim().lowercase()

        val allActive = _publishedRides.value.filter { it.status.equals("Active", ignoreCase = true) }

        if (queryOrigin.isBlank() && queryDestination.isBlank()) {
            return allActive.map { it.toSearchRideItem(0) }
        }

        val results = mutableListOf<SearchRideItem>()

        for (ride in allActive) {
            val route = ride.routeLocations
            if (route.isEmpty()) continue

            // Find matching destination index (must be at or after boarding stop)
            val destIndex = if (queryDestination.isNotBlank()) {
                route.indexOfLast { it.name.lowercase().contains(queryDestination) }
            } else {
                route.lastIndex
            }

            if (destIndex == -1) continue // Destination not found on this route

            // Find matching origin/boarding stop index (must be strictly before destination)
            val originIndex = if (queryOrigin.isNotBlank()) {
                route.indexOfFirst { it.name.lowercase().contains(queryOrigin) }
            } else {
                0
            }

            if (originIndex != -1 && originIndex < destIndex) {
                // Valid forward segment!
                results.add(ride.toSearchRideItem(originIndex))
            }
        }

        return results
    }

    /**
     * Book seats on a ride.
     * Decrements available seats, creates confirmed booking, adds passenger to driver's list,
     * and locks ride editing if filledSeats > 0.
     */
    fun bookRide(
        rideId: String,
        pickupStopIndex: Int,
        seats: Int,
        isFrontSeat: Boolean = false,
        isWindowSeat: Boolean = false,
        passengerName: String = "Passenger",
        driverName: String? = null,
        driverAvatar: String? = null,
        vehicleName: String? = null,
        departureDate: String? = null,
        departureTime: String? = null
    ): Result<CustomerBookingModel> {
        val ride = _publishedRides.value.find { it.id == rideId }
        val routeLocations = ride?.routeLocations ?: emptyList()
        val availableSeats = if (ride != null) ride.totalSeats - ride.filledSeats else 4

        if (seats > availableSeats) {
            return Result.failure(IllegalStateException("Not enough seats available ($availableSeats left)"))
        }

        val boardingLoc = routeLocations.getOrNull(pickupStopIndex)?.name
            ?: ride?.origin
            ?: "Pickup Stop"

        val destLoc = routeLocations.lastOrNull()?.name
            ?: ride?.destination
            ?: "Destination"

        val baseFullPrice = ride?.pricePerSeat ?: 450
        val pricePerSeat = RouteHelper.calculateRidePrice(routeLocations, pickupStopIndex, baseFullPrice, ride?.destinationPrices ?: emptyMap())
        val frontSeatFee = ride?.frontSeatPrice ?: 0
        val extraCost = if (isFrontSeat) frontSeatFee else 0
        val totalFare = (pricePerSeat * seats) + extraCost

        val newBookingId = "bk_${(1000..9999).random()}"

        val resolvedDriverName = driverName?.ifBlank { null }
            ?: ride?.driverName?.ifBlank { null }
            ?: "Driver"
        val resolvedDriverAvatar = driverAvatar ?: ride?.driverAvatar
        val resolvedVehicleName = vehicleName?.ifBlank { null }
            ?: ride?.vehicleName?.ifBlank { null }
            ?: "Car"
        val resolvedDepartureDate = departureDate?.ifBlank { null }
            ?: ride?.departureDate?.ifBlank { null }
            ?: "Today"
        val resolvedDepartureTime = departureTime?.ifBlank { null }
            ?: routeLocations.getOrNull(pickupStopIndex)?.estimatedTime.takeIf { !it.isNullOrBlank() }
            ?: ride?.departureTime
            ?: "08:00 AM"

        val booking = CustomerBookingModel(
            id = newBookingId,
            rideId = rideId,
            origin = ride?.origin ?: boardingLoc,
            boardingStop = boardingLoc,
            destination = destLoc,
            departureDate = resolvedDepartureDate,
            departureTime = resolvedDepartureTime,
            driverName = resolvedDriverName,
            driverAvatar = resolvedDriverAvatar,
            vehicleName = resolvedVehicleName,
            seatsBooked = seats,
            totalFare = totalFare,
            status = "Confirmed",
            driverId = ride?.driverId ?: 0
        )

        // Update driver's published ride
        if (ride != null) {
            _publishedRides.update { list ->
                list.map { pub ->
                    if (pub.id == rideId) {
                        val newPassengers = pub.passengersList + PassengerEntry(
                            id = "p_${(1000..9999).random()}",
                            name = passengerName,
                            boardingStop = boardingLoc,
                            seats = seats,
                            totalFare = totalFare
                        )
                        pub.copy(
                            filledSeats = (pub.filledSeats + seats).coerceAtMost(pub.totalSeats),
                            passengersList = newPassengers,
                            frontSeatIsAvailable = if (isFrontSeat) false else pub.frontSeatIsAvailable
                        )
                    } else pub
                }
            }
        }

        // Add to customer bookings
        _customerBookings.update { listOf(booking) + it }

        return Result.success(booking)
    }

    /**
     * Publish a new ride from the driver's Post Ride flow.
     */
    fun publishRide(
        origin: String,
        destination: String,
        stops: List<String>,
        departureDate: String = "Today",
        departureTime: String = "08:00 AM",
        totalSeats: Int = 4,
        pricePerSeat: Int = 450,
        destinationPrices: Map<String, Int> = emptyMap(),
        vehicleName: String = "Car",
        isDraft: Boolean = false,
        originLocation: PlaceLocation? = null,
        destinationLocation: PlaceLocation? = null,
        pickupLocations: List<PlaceLocation> = emptyList(),
        frontSeatPrice: Int = 0
    ): PublishedRideModel {
        val newId = "ride_${(1000..9999).random()}"
        val cleanStops = stops.filter { it.isNotBlank() }

        // Build route locations with coordinates and exact stop prices
        val routeLocations = mutableListOf<RouteLocation>()
        val originPrice = destinationPrices[origin] ?: pricePerSeat
        routeLocations.add(
            RouteLocation(
                id = "loc_${newId}_0",
                name = origin.ifBlank { "Origin" },
                order = 0,
                isSource = true,
                pricePerSeat = originPrice,
                priceFromPrevious = originPrice,
                estimatedTime = departureTime,
                latitude = originLocation?.latitude,
                longitude = originLocation?.longitude
            )
        )
        cleanStops.forEachIndexed { index, stopName ->
            val pickupLoc = pickupLocations.getOrNull(index)
            val stopPrice = destinationPrices[stopName] ?: pricePerSeat
            routeLocations.add(
                RouteLocation(
                    id = "loc_${newId}_${index + 1}",
                    name = stopName,
                    order = index + 1,
                    pricePerSeat = stopPrice,
                    priceFromPrevious = stopPrice,
                    estimatedTime = calculateEstTime(departureTime, index + 1),
                    latitude = pickupLoc?.latitude,
                    longitude = pickupLoc?.longitude
                )
            )
        }
        routeLocations.add(
            RouteLocation(
                id = "loc_${newId}_${cleanStops.size + 1}",
                name = destination.ifBlank { "Destination" },
                order = cleanStops.size + 1,
                isDestination = true,
                estimatedTime = calculateEstTime(departureTime, cleanStops.size + 1),
                latitude = destinationLocation?.latitude,
                longitude = destinationLocation?.longitude
            )
        )

        val newRide = PublishedRideModel(
            id = newId,
            origin = origin.ifBlank { "Origin" },
            destination = destination.ifBlank { "Destination" },
            intermediateStops = cleanStops,
            dateTime = "$departureDate, $departureTime",
            departureTime = departureTime,
            departureDate = departureDate,
            status = if (isDraft) "Draft" else "Active",
            filledSeats = 0, // Starts at 0, so editing is allowed!
            totalSeats = totalSeats,
            pricePerSeat = pricePerSeat,
            vehicleName = vehicleName,
            driverName = com.juko.app.feature.profile.domain.DriverProfileManager.fullName.ifBlank { "You" },
            driverAvatar = com.juko.app.feature.profile.domain.DriverProfileManager.profileImage,
            driverRating = 5.0,
            routeLocations = routeLocations,
            destinationPrices = destinationPrices,
            passengersList = emptyList(),
            frontSeatPrice = frontSeatPrice
        )

        _publishedRides.update { listOf(newRide) + it }
        return newRide
    }

    /**
     * Inserts or replaces a published ride model in the reactive StateFlow.
     */
    fun addOrUpdatePublishedRide(ride: PublishedRideModel) {
        _publishedRides.update { list ->
            val existingIndex = list.indexOfFirst { it.id == ride.id }
            if (existingIndex >= 0) {
                list.toMutableList().apply { set(existingIndex, ride) }
            } else {
                listOf(ride) + list
            }
        }
    }

    /**
     * Sets or overwrites the entire list of published rides (e.g. from backend GET /v1/rides/list/).
     */
    fun setPublishedRides(rides: List<PublishedRideModel>) {
        val cancelledIds = _cancelledRideIds.value
        val currentMap = _publishedRides.value.associateBy { it.id }
        val active = rides.filter { it.status != "Cancelled" && it.id !in cancelledIds }.map { newRide ->
            val existing = currentMap[newRide.id]
            if (existing != null && newRide.passengersList.isEmpty() && existing.passengersList.isNotEmpty()) {
                newRide.copy(
                    passengersList = existing.passengersList,
                    filledSeats = if (newRide.filledSeats == 0 && existing.filledSeats > 0) existing.filledSeats else newRide.filledSeats
                )
            } else {
                newRide
            }
        }
        val cancelled = rides.filter { it.status == "Cancelled" || it.id in cancelledIds }
        _publishedRides.value = active
        if (cancelled.isNotEmpty()) {
            val histList = cancelled.map { r ->
                HistoryRideModel(
                    id = "hist_ride_${r.id}",
                    origin = r.origin,
                    destination = r.destination,
                    dateTime = r.dateTime,
                    price = r.pricePerSeat,
                    status = "Cancelled",
                    userRole = "DRIVER"
                )
            }
            _rideHistory.update { current ->
                val newIds = histList.map { it.id }.toSet()
                val legacyIds = cancelled.map { "hist_${it.id}" }.toSet()
                val remaining = current.filterNot { item ->
                    item.id in newIds || item.id in legacyIds ||
                    histList.any { nh -> nh.origin == item.origin && nh.destination == item.destination && nh.dateTime == item.dateTime && item.status == "Cancelled" }
                }
                histList + remaining
            }
        }
    }

    /**
     * Sets or overwrites the entire list of customer bookings.
     */
    fun setCustomerBookings(bookings: List<CustomerBookingModel>) {
        _customerBookings.value = bookings
    }

    /**
     * Retrieve a customer booking by ID.
     */
    fun getBookingById(bookingId: String): CustomerBookingModel? {
        return _customerBookings.value.find { it.id == bookingId }
    }

    /**
     * Add or update a confirmed customer booking in state.
     */
    fun addCustomerBooking(booking: CustomerBookingModel) {
        _customerBookings.update { list ->
            listOf(booking) + list.filter { it.id != booking.id }
        }
    }

    /**
     * Update passenger list and filled seats on a driver's published ride.
     */
    fun updateRidePassengers(rideId: String, passengers: List<PassengerEntry>) {
        val acceptedIds = _acceptedBookingIds.value
        val rejectedIds = _rejectedBookingIds.value

        // 1. Resolve individual status against locally tracked accepted/rejected IDs
        val resolved = passengers.map { p ->
            val pIds = p.id.split(",").map { it.trim() }.toSet()
            when {
                p.id in acceptedIds || pIds.any { it in acceptedIds } -> p.copy(status = "Confirmed", bookingStatus = 2)
                p.id in rejectedIds || pIds.any { it in rejectedIds } -> p.copy(status = "Rejected", bookingStatus = 3)
                else -> p
            }
        }

        // 2. Consolidate bookings from the same passenger on this ride into a single entry
        val groupedList = resolved.groupBy {
            val keyCustomer = if (it.customerId > 0) "cid_${it.customerId}" else if (it.phone.isNotBlank()) "ph_${it.phone}" else "name_${it.name}"
            "$keyCustomer|${it.boardingStop}|${it.destination}|${it.bookingStatus}"
        }.values.map { group ->
            if (group.size == 1) {
                group.first()
            } else {
                val first = group.first()
                val mergedId = group.joinToString(",") { it.id }
                val totalSeats = group.sumOf { it.seats }
                val totalFare = group.sumOf { it.totalFare }
                first.copy(
                    id = mergedId,
                    seats = totalSeats,
                    totalFare = totalFare
                )
            }
        }

        _publishedRides.update { list ->
            list.map { pub ->
                if (pub.id == rideId) {
                    val finalPassengers = if (pub.autoAcceptBooking) {
                        groupedList.map { p ->
                            if (p.bookingStatus == 1) p.copy(status = "Confirmed", bookingStatus = 2) else p
                        }
                    } else groupedList

                    val activeBookedSeats = finalPassengers.filter { it.bookingStatus == 1 || it.bookingStatus == 2 }.sumOf { it.seats }
                    val filled = if (activeBookedSeats > 0) activeBookedSeats.coerceAtMost(pub.totalSeats) else pub.filledSeats
                    pub.copy(passengersList = finalPassengers, filledSeats = filled)
                } else pub
            }
        }
    }

    /**
     * Cancel an active passenger booking.
     */
    fun cancelBooking(bookingId: String): Boolean {
        val booking = _customerBookings.value.find { it.id == bookingId } ?: return false

        _customerBookings.update { list -> list.filter { it.id != bookingId } }

        // Restore seats on driver's published ride
        if (booking.rideId.isNotBlank()) {
            _publishedRides.update { list ->
                list.map { pub ->
                    if (pub.id == booking.rideId) {
                        pub.copy(
                            filledSeats = (pub.filledSeats - booking.seatsBooked).coerceAtLeast(0),
                            passengersList = pub.passengersList.filterNot { p ->
                                val pDigits = p.id.filter { it.isDigit() }
                                val bDigits = bookingId.filter { it.isDigit() }
                                p.id == bookingId || p.id == booking.id ||
                                (pDigits.isNotBlank() && bDigits.isNotBlank() && pDigits == bDigits)
                            }
                        )
                    } else pub
                }
            }
        }

        // Add cancelled record to history
        val histId = "hist_booking_$bookingId"
        val hist = HistoryRideModel(
            id = histId,
            origin = booking.boardingStop,
            destination = booking.destination,
            dateTime = "${booking.departureDate}, ${booking.departureTime}",
            price = booking.totalFare,
            status = "Cancelled",
            userRole = "PASSENGER"
        )
        _rideHistory.update { current ->
            listOf(hist) + current.filterNot { it.id == histId }
        }

        return true
    }

    /**
     * Update an existing published ride.
     */
    fun updatePublishedRide(
        rideId: String,
        origin: String? = null,
        destination: String? = null,
        intermediateStops: List<String>? = null,
        departureDate: String? = null,
        departureTime: String? = null,
        totalSeats: Int? = null,
        pricePerSeat: Int? = null,
        destinationPrices: Map<String, Int>? = null
    ): Boolean {
        var updated = false
        _publishedRides.update { list ->
            list.map { ride ->
                if (ride.id == rideId) {
                    updated = true
                    val newOrigin = origin ?: ride.origin
                    val newDest = destination ?: ride.destination
                    val newDate = departureDate ?: ride.departureDate
                    val newTime = departureTime ?: ride.departureTime
                    val newPrice = pricePerSeat ?: ride.pricePerSeat
                    val newSeats = totalSeats ?: ride.totalSeats
                    val newStops = intermediateStops ?: ride.intermediateStops
                    val newDestPrices = destinationPrices ?: ride.destinationPrices

                    val routeLocations = mutableListOf<RouteLocation>()
                    val originPrice = newDestPrices[newOrigin] ?: newPrice
                    routeLocations.add(
                        RouteLocation(
                            id = "loc_${rideId}_0",
                            name = newOrigin,
                            order = 0,
                            isSource = true,
                            pricePerSeat = originPrice,
                            priceFromPrevious = originPrice,
                            estimatedTime = newTime
                        )
                    )
                    newStops.forEachIndexed { index, stopName ->
                        val stopPrice = newDestPrices[stopName] ?: newPrice
                        routeLocations.add(
                            RouteLocation(
                                id = "loc_${rideId}_${index + 1}",
                                name = stopName,
                                order = index + 1,
                                pricePerSeat = stopPrice,
                                priceFromPrevious = stopPrice,
                                estimatedTime = calculateEstTime(newTime, index + 1)
                            )
                        )
                    }
                    routeLocations.add(
                        RouteLocation(
                            id = "loc_${rideId}_${newStops.size + 1}",
                            name = newDest,
                            order = newStops.size + 1,
                            isDestination = true,
                            estimatedTime = calculateEstTime(newTime, newStops.size + 1)
                        )
                    )

                    ride.copy(
                        origin = newOrigin,
                        destination = newDest,
                        intermediateStops = newStops,
                        departureDate = newDate,
                        departureTime = newTime,
                        dateTime = "$newDate, $newTime",
                        pricePerSeat = newPrice,
                        totalSeats = newSeats,
                        routeLocations = routeLocations,
                        destinationPrices = newDestPrices
                    )
                } else ride
            }
        }
        return updated
    }

    /**
     * Delete or cancel a published ride.
     */
    fun deletePublishedRide(rideId: String): Boolean {
        _cancelledRideIds.update { it + rideId }
        val ride = _publishedRides.value.find { it.id == rideId }
        _publishedRides.update { list -> list.filter { it.id != rideId } }

        if (ride != null) {
            val histId = "hist_ride_$rideId"
            val hist = HistoryRideModel(
                id = histId,
                origin = ride.origin,
                destination = ride.destination,
                dateTime = ride.dateTime,
                price = ride.pricePerSeat,
                status = "Cancelled",
                userRole = "DRIVER"
            )
            _rideHistory.update { current ->
                listOf(hist) + current.filterNot { item ->
                    item.id == histId || item.id == "hist_$rideId" ||
                    (item.origin == ride.origin && item.destination == ride.destination && item.dateTime == ride.dateTime && item.status == "Cancelled")
                }
            }
        }

        return true
    }

    /**
     * Accept incoming passenger booking request (supports single or composite comma-separated IDs).
     */
    fun acceptRequest(requestId: String): Boolean {
        val ids = requestId.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
        _bookingRequests.update { list -> list.filter { it.id !in ids && it.id != requestId } }
        _acceptedBookingIds.update { it + ids + requestId }
        _rejectedBookingIds.update { it - ids - requestId }

        // Update matching passenger entry in publishedRides if present
        _publishedRides.update { list ->
            list.map { pub ->
                val updatedPassengers = pub.passengersList.map { p ->
                    val pIds = p.id.split(",").map { it.trim() }.toSet()
                    if (p.id == requestId || pIds.any { it in ids }) {
                        p.copy(status = "Confirmed", bookingStatus = 2)
                    } else p
                }
                val activeBookedSeats = updatedPassengers.filter { it.bookingStatus == 1 || it.bookingStatus == 2 }.sumOf { it.seats }
                val filled = if (activeBookedSeats > 0) activeBookedSeats.coerceAtMost(pub.totalSeats) else pub.filledSeats
                pub.copy(
                    passengersList = updatedPassengers,
                    filledSeats = filled
                )
            }
        }
        return true
    }

    /**
     * Reject incoming passenger booking request (supports single or composite comma-separated IDs).
     */
    fun rejectRequest(requestId: String): Boolean {
        val ids = requestId.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
        _bookingRequests.update { list -> list.filter { it.id !in ids && it.id != requestId } }
        _rejectedBookingIds.update { it + ids + requestId }
        _acceptedBookingIds.update { it - ids - requestId }

        // Update matching passenger entry in publishedRides if present
        _publishedRides.update { list ->
            list.map { pub ->
                val updatedPassengers = pub.passengersList.map { p ->
                    val pIds = p.id.split(",").map { it.trim() }.toSet()
                    if (p.id == requestId || pIds.any { it in ids }) {
                        p.copy(status = "Rejected", bookingStatus = 3)
                    } else p
                }
                val activeBookedSeats = updatedPassengers.filter { it.bookingStatus == 1 || it.bookingStatus == 2 }.sumOf { it.seats }
                val filled = if (activeBookedSeats > 0) activeBookedSeats.coerceAtMost(pub.totalSeats) else pub.filledSeats
                pub.copy(
                    passengersList = updatedPassengers,
                    filledSeats = filled
                )
            }
        }
        return true
    }

    /**
     * Submit review for a completed ride.
     */
    fun submitReview(rideId: String, rating: Int, comment: String): Boolean {
        _rideHistory.update { list ->
            list.map { hist ->
                if (hist.id == rideId) {
                    hist.copy(isReviewed = true, userSubmittedRating = rating, reviewComment = comment)
                } else hist
            }
        }
        return true
    }

    private fun calculateEstTime(baseTime: String, offsetHours: Int): String {
        val parts = baseTime.split(" ")
        val timeParts = parts.firstOrNull()?.split(":")
        val amPm = parts.getOrNull(1) ?: "AM"
        val hour = (timeParts?.firstOrNull()?.toIntOrNull() ?: 8) + offsetHours
        val minute = timeParts?.getOrNull(1) ?: "00"
        val normalizedHour = if (hour > 12) hour - 12 else hour
        val newAmPm = if (hour >= 12 && amPm == "AM") "PM" else amPm
        return "${normalizedHour.toString().padStart(2, '0')}:$minute $newAmPm"
    }

    private fun PublishedRideModel.toSearchRideItem(selectedStopIndex: Int): SearchRideItem {
        val route = this.routeLocations
        val startLoc = route.getOrNull(selectedStopIndex) ?: route.firstOrNull()
        val endLoc = route.lastOrNull()

        val viaList = route.drop(selectedStopIndex + 1).dropLast(1).map { it.name }
        val viaStops = if (viaList.isNotEmpty()) viaList.joinToString(", ") else "Direct Route"

        val effectivePrice = RouteHelper.calculateRidePrice(route, selectedStopIndex, this.pricePerSeat, this.destinationPrices)
        val durationMins = (route.size - selectedStopIndex).coerceAtLeast(1) * 75
        val durationStr = "${durationMins / 60}h ${if (durationMins % 60 == 0) "00m" else "${durationMins % 60}m"}"
        val seatsRemaining = (this.totalSeats - this.filledSeats).coerceAtLeast(0)

        return SearchRideItem(
            id = this.id,
            departureTime = startLoc?.estimatedTime.takeIf { !it.isNullOrBlank() } ?: this.departureTime,
            departureLocation = startLoc?.name ?: this.origin,
            viaStops = viaStops,
            duration = durationStr,
            arrivalTime = endLoc?.estimatedTime.takeIf { !it.isNullOrBlank() } ?: "12:30 PM",
            arrivalLocation = endLoc?.name ?: this.destination,
            price = effectivePrice,
            driverName = this.driverName,
            driverRating = this.driverRating,
            driverAvatar = this.driverAvatar,
            seatsLeft = seatsRemaining,
            vehicleName = this.vehicleName,
            routeLocations = this.routeLocations,
            initialSelectedStopIndex = selectedStopIndex,
            isDriverVerified = this.isDriverVerified,
            departureDistanceKm = if (selectedStopIndex == 0) 0.4 else 1.2,
            arrivalDistanceKm = 0.5,
            durationMinutes = durationMins,
            frontSeatIsAvailable = this.frontSeatIsAvailable,
            frontSeatPrice = this.frontSeatPrice,
            driverId = this.driverId,
            destinationPrices = this.destinationPrices
        )
    }
}
