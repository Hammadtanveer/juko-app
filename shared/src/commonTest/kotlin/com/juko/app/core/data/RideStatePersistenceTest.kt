package com.juko.app.core.data

import com.juko.app.core.model.*
import com.juko.app.core.storage.RideStateStorage
import kotlin.test.*

class RideStatePersistenceTest {

    private class InMemoryRideStateStorage(var storedState: String? = null) : RideStateStorage {
        var clearCallCount = 0
        var saveCallCount = 0

        override fun saveState(rawJson: String) {
            saveCallCount++
            storedState = rawJson
        }

        override fun loadState(): String? = storedState

        override fun clear() {
            clearCallCount++
            storedState = null
        }
    }

    private lateinit var mockStorage: InMemoryRideStateStorage

    @BeforeTest
    fun setUp() {
        mockStorage = InMemoryRideStateStorage()
        RideStateManager.isSyncPersistenceForTesting = true
        RideStateManager.initStorage(mockStorage, forceRestore = false)
        RideStateManager.reset()
        AuthStateManager.setLoggedIn(true, userId = 101)
    }

    @AfterTest
    fun tearDown() {
        RideStateManager.reset()
        AuthStateManager.setLoggedIn(false)
    }

    @Test
    fun testEmptyStorageInitializesSafeDefaults() {
        mockStorage.storedState = null
        RideStateManager.restoreFromStorage(force = true)

        assertTrue(RideStateManager.publishedRides.value.isEmpty())
        assertTrue(RideStateManager.customerBookings.value.isEmpty())
        assertTrue(RideStateManager.rideHistory.value.isEmpty())
        assertEquals(0, RideStateManager.selectedRidesTab.value)
    }

    @Test
    fun testStateRestorationAfterProcessDeathOrRecreation() {
        // 1. Arrange: populate state simulating active user activity
        val publishedRide = PublishedRideModel(
            id = "ride_101",
            origin = "Connaught Place",
            destination = "Cyber Hub",
            dateTime = "Today, 09:00 AM",
            pricePerSeat = 350,
            totalSeats = 4,
            filledSeats = 1
        )
        val customerBooking = CustomerBookingModel(
            id = "bk_505",
            rideId = "ride_101",
            origin = "Connaught Place",
            boardingStop = "Connaught Place",
            destination = "Cyber Hub",
            departureDate = "Today",
            departureTime = "09:00 AM",
            driverName = "John Doe",
            driverAvatar = null,
            vehicleName = "Sedan",
            seatsBooked = 1,
            totalFare = 350,
            status = "Confirmed"
        )
        val historyRide = HistoryRideModel(
            id = "hist_909",
            origin = "Noida",
            destination = "Delhi",
            dateTime = "Yesterday, 10:00 AM",
            price = 250,
            status = "Completed"
        )

        RideStateManager.setPublishedRides(listOf(publishedRide))
        RideStateManager.setCustomerBookings(listOf(customerBooking))
        RideStateManager.selectRidesTab(1) // Tab 1: BOOKINGS

        val savedPayload = mockStorage.storedState
        assertNotNull(savedPayload)
        assertTrue(savedPayload.contains("ride_101"))
        assertTrue(savedPayload.contains("bk_505"))

        // 2. Act: Simulate process death (memory wiped, persistent disk cache retains savedPayload)
        RideStateManager.reset()
        assertEquals(0, RideStateManager.publishedRides.value.size)
        mockStorage.storedState = savedPayload

        // Restore from storage (like app relaunch after process death)
        RideStateManager.restoreFromStorage(force = true)

        // 3. Assert: Verify all critical ride and tab state is fully restored
        assertEquals(1, RideStateManager.publishedRides.value.size)
        assertEquals("ride_101", RideStateManager.publishedRides.value.first().id)
        assertEquals(1, RideStateManager.customerBookings.value.size)
        assertEquals("bk_505", RideStateManager.customerBookings.value.first().id)
        assertEquals(1, RideStateManager.selectedRidesTab.value)
    }

    @Test
    fun testCorruptedStorageHandledGracefullyWithoutCrashing() {
        // Arrange: Corrupt malformed JSON in storage
        mockStorage.storedState = "{ corrupted_invalid_json: true, unexpected_token"

        // Act: Attempt restore
        RideStateManager.restoreFromStorage(force = true)

        // Assert: Safe fallback to default state and storage cleared to prevent repeated failures
        assertTrue(RideStateManager.publishedRides.value.isEmpty())
        assertTrue(RideStateManager.customerBookings.value.isEmpty())
        assertEquals(0, RideStateManager.selectedRidesTab.value)
        assertNull(mockStorage.storedState)
    }

    @Test
    fun testLogoutClearsBothMemoryAndPersistentStorage() {
        // Arrange
        RideStateManager.publishRide(
            origin = "Origin Station",
            destination = "Destination Hub",
            stops = emptyList()
        )
        assertNotNull(mockStorage.storedState)
        assertEquals(1, RideStateManager.publishedRides.value.size)

        // Act: Logout / reset
        RideStateManager.reset()

        // Assert
        assertTrue(RideStateManager.publishedRides.value.isEmpty())
        assertNull(mockStorage.storedState)
    }

    @Test
    fun testGuestCannotAccessCachedUserRides() {
        // 1. Arrange: User 101 saves ride state
        AuthStateManager.setLoggedIn(true, userId = 101)
        RideStateManager.publishRide(
            origin = "Home",
            destination = "Office",
            stops = emptyList()
        )
        val savedPayload = mockStorage.storedState
        assertNotNull(savedPayload)

        // 2. Act: Guest (logged out) opens app
        AuthStateManager.setLoggedIn(false)
        mockStorage.storedState = savedPayload

        RideStateManager.restoreFromStorage(force = true)

        // 3. Assert: Guest must NOT see user 101's private rides
        assertTrue(RideStateManager.publishedRides.value.isEmpty())
    }

    @Test
    fun testUserIdMismatchClearsStaleUserData() {
        // 1. Arrange: User 101 saves ride state
        AuthStateManager.setLoggedIn(true, userId = 101)
        RideStateManager.publishRide(
            origin = "Secret Office",
            destination = "Home",
            stops = emptyList()
        )
        val savedPayload = mockStorage.storedState
        assertNotNull(savedPayload)

        // 2. Act: User 202 is now logged in, process restores
        AuthStateManager.setLoggedIn(true, userId = 202)
        RideStateManager.reset()
        mockStorage.storedState = savedPayload

        RideStateManager.restoreFromStorage(force = true)

        // 3. Assert: User 101's data must NOT be loaded for User 202!
        assertTrue(RideStateManager.publishedRides.value.isEmpty())
        assertNull(mockStorage.storedState)
    }

    @Test
    fun testNetworkSyncedDataNeverOverwrittenByStaleDiskCache() {
        // 1. Arrange: Disk cache has old ride
        AuthStateManager.setLoggedIn(true, userId = 101)
        mockStorage.storedState = """{"publishedRides":[{"id":"old_ride","origin":"Old","destination":"Stale","dateTime":"Yesterday","departureTime":"08:00 AM","departureDate":"Yesterday","status":"Active","filledSeats":0,"totalSeats":4,"pricePerSeat":100,"vehicleName":"Car","driverName":"Driver","driverAvatar":null,"driverRating":5.0,"routeLocations":[],"destinationPrices":{},"passengersList":[],"isDriverVerified":true,"departureDistanceKm":0.5,"arrivalDistanceKm":0.5,"durationMinutes":120,"frontSeatIsAvailable":true,"frontSeatPrice":0,"autoAcceptBooking":false,"driverId":101}],"customerBookings":[],"bookingRequests":[],"rideHistory":[],"selectedRidesTab":0,"cancelledRideIds":[],"acceptedBookingIds":[],"rejectedBookingIds":[],"userId":101}"""

        // 2. Act: Network returns empty list (user has deleted all rides on server)
        RideStateManager.setPublishedRides(emptyList())
        assertTrue(RideStateManager.hasSyncedFromNetwork)
        assertTrue(RideStateManager.publishedRides.value.isEmpty())

        // 3. Act: restoreFromStorage called (e.g. Activity recreation on rotation)
        RideStateManager.restoreFromStorage(force = false)

        // 4. Assert: In-memory state remains empty, NOT overwritten by old disk cache!
        assertTrue(RideStateManager.publishedRides.value.isEmpty())
    }

    @Test
    fun testTabSelectionPersistsAcrossRecreation() {
        RideStateManager.selectRidesTab(2) // History tab
        val savedPayload = mockStorage.storedState
        assertNotNull(savedPayload)
        assertTrue(savedPayload.contains("\"selectedRidesTab\":2"))

        // Simulate app recreation
        RideStateManager.selectRidesTab(0)
        mockStorage.storedState = savedPayload
        RideStateManager.restoreFromStorage(force = true)

        assertEquals(2, RideStateManager.selectedRidesTab.value)
    }

    @Test
    fun testCompletedRidesMoveToHistoryWithoutDuplicates() {
        val completedRide = PublishedRideModel(
            id = "501",
            origin = "Delhi",
            destination = "Jaipur",
            dateTime = "10 Oct, 08:00 AM",
            status = "Completed",
            totalSeats = 4,
            pricePerSeat = 500
        )
        RideStateManager.setPublishedRides(listOf(completedRide))
        RideStateManager.setPublishedRides(listOf(completedRide))

        assertTrue(RideStateManager.publishedRides.value.isEmpty())
        assertEquals(1, RideStateManager.rideHistory.value.count { it.id == "hist_ride_501" })
        assertEquals("Completed", RideStateManager.rideHistory.value.first { it.id == "hist_ride_501" }.status)
    }

    @Test
    fun testColdStartLoginRestoresCachedRidesAfterUnauthenticatedRestoreSkip() {
        AuthStateManager.setLoggedIn(false)
        mockStorage.storedState = """{"publishedRides":[{"id":"cached_101","origin":"Delhi","destination":"Agra","dateTime":"Tomorrow","departureTime":"09:00 AM","departureDate":"Tomorrow","status":"Active","filledSeats":0,"totalSeats":3,"pricePerSeat":400,"vehicleName":"Car","driverName":"Driver","driverAvatar":null,"driverRating":5.0,"routeLocations":[],"destinationPrices":{},"passengersList":[],"isDriverVerified":true,"departureDistanceKm":0.5,"arrivalDistanceKm":0.5,"durationMinutes":120,"frontSeatIsAvailable":false,"frontSeatPrice":0,"autoAcceptBooking":false,"driverId":101}],"customerBookings":[],"bookingRequests":[],"rideHistory":[],"selectedRidesTab":0,"cancelledRideIds":[],"acceptedBookingIds":[],"rejectedBookingIds":[],"userId":101}"""

        // Cold-start restore runs while logged out and skips restoring private user data
        RideStateManager.restoreFromStorage(force = false)
        assertTrue(RideStateManager.publishedRides.value.isEmpty())

        // Once AuthStateManager flips loggedIn=true, cached rides restore immediately
        AuthStateManager.setLoggedIn(true, userId = 101)
        assertEquals(1, RideStateManager.publishedRides.value.size)
        assertEquals("cached_101", RideStateManager.publishedRides.value.first().id)
    }
}
