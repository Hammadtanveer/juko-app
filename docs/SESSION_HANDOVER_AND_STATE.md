# Juko Project - Session Handover & State Documentation

**Generated Date:** 2026-10-18  
**Active Branch:** `feature/front-seat-availability-and-ui-fixes`  
**Latest Git Commit:** `df465b2`  
**Test Suite Status:** 29/29 tasks passed (`./gradlew :shared:testAndroidHostTest`)

---

## 1. Project Overview & Architecture
* **App Type:** Kotlin Multiplatform (KMP) Ride Sharing Application (Android & iOS targeting with Jetpack Compose Multiplatform).
* **Architecture:** Clean Architecture with MVI/MVVM:
  * Domain interfaces: `SearchRepository`, `RideRepository`, `BookingRepository`.
  * Data implementations: `SearchRepositoryImpl`, `RideRepositoryImpl`, `BookingRepositoryImpl`.
  * Dependency Injection: Koin (`repositoryModule`, `networkModule`).
  * State Management: Reactive `StateFlow` streams exposed by repositories and `RideStateManager`.

---

## 2. Critical Architecture Rules & Constraints (DO NOT VIOLATE)

### Rule 1: 100% Strict Backend API Pricing Hierarchy
* **NEVER calculate fares using client-side proportional math, division, or distance multiplication.**
* Pricing resolution hierarchy:
  1. If boarding at an intermediate stop: Use `stops.price_per_seat` returned by the backend API.
  2. If boarding at origin: Use `price_per_seat` returned by the backend API.
  3. If front seat is selected and available: Add `front_seat_price` (from `seat_options` with `seat_type = 1`).
  4. Full vehicle booking: Strictly use backend `whole_car_price`.

### Rule 2: Front Seat Availability Authority
* The backend field `front_seat_is_available` is **strictly authoritative**.
* **NEVER** override `frontSeatIsAvailable = true` just because `frontSeatPrice > 0` or because `seat_options` exists.
* Once a passenger books the front seat, the backend returns `front_seat_is_available: false`. Both `SearchRepositoryImpl`, `RideRepositoryImpl`, and UI screens must preserve `false` to disable the front seat toggle.

### Rule 3: Zero Silent Fallbacks on Backend Failures
* In `BookingRepositoryImpl.kt`, booking creations (`/v1/rides/bookings/create/`) must **NEVER** silently fall back to `RideStateManager.bookRide(...)` on exceptions/errors.
* If the backend returns an error or fails, strictly return `Result.failure(e)` so the UI honestly shows the error message instead of false "Booking Confirmed" dialogs.

### Rule 4: Multi-Seat Front Seat Splitting
* Front passenger seat in vehicles has a maximum capacity of **1**.
* When a user books multiple seats (e.g., 2 seats) with front seat selected:
  * Booking request 1: `seats_booked = 1`, `seat_type = 1` (Front seat with addon price).
  * Booking request 2: `seats_booked = (seats - 1)`, `seat_type = 2` (Normal seats, no addon price).
  * *Note:* `seat_type = 0` is invalid in Django backend choices. Normal seats must use `seat_type = 2`.

### Rule 5: GPS Coordinate Preservation
* `source_point` and `destination_point` latitude/longitude coordinates received from the backend must be mapped and sent in booking payloads without falling back to New Delhi mock coordinates (28.6139, 77.2090).

### Rule 6: MyRidesScreen Tabs
* **Tab 0: PUBLISH** (Rides published by the user as a driver)
* **Tab 1: BOOKING** (Rides booked by the user as a passenger via `GET /v1/rides/bookings/list/`)
* **Tab 2: HISTORY** (Completed/cancelled rides)
* When a booking completes, the app automatically selects Tab 1 (`bookingRepository.selectRidesTab(1)`) and refreshes `getCustomerBookings()`.

### Rule 7: Booking Type & Front Seat Retry Guarding
* For individual seat bookings, `booking_type` must strictly be `1` (`SEAT`). `booking_type = 2` (`WHOLE_CAR`) is reserved strictly for full vehicle bookings.
* In `BookingRepositoryImpl.kt`, retry logic for `seat_type` must **NEVER** fall back to `seat_type = 1` (Front Seat) when `isFrontSeatAvailable == false` or for subsequent normal seats in split multi-seat bookings.

### Rule 8: Dynamic Seat Count & Availability Sync
* In `RideDetailsScreen.kt`, available seat counts must not remain frozen to the initial search card value (`ride.seatsLeft`).
* `currentAvailableSeats` is dynamically updated when `getRideById()` completes, automatically bounding the seat stepper, disabling the booking button ("Sold Out") if capacity reaches 0, and preventing passengers from booking more seats than remaining.

---

## 3. Key Backend Endpoints

| Operation | Method | Endpoint | Key Fields / Purpose |
|---|---|---|---|
| **Search Rides** | `POST` | `/v1/rides/search/` | Body: `source_latitude`, `source_longitude`, `destination_latitude`, `destination_longitude`, `date` |
| **Retrieve Ride** | `GET` | `/v1/rides/{id}/retrieve/` | Returns single ride details, stops, driver, vehicle, `front_seat_is_available`, `seat_options` |
| **Create Booking** | `POST` | `/v1/rides/bookings/create/` | `ride`, `seats_booked`, `booking_type`, `seat_type`, `source`, `destination`, coordinates |
| **Passenger Bookings** | `GET` | `/v1/rides/bookings/list/` | Fetches active bookings for passenger view |
| **Driver Bookings** | `GET` | `/v1/rides/{id}/driver/bookings/` | Fetches passenger list for driver view |
| **Customer Booking Update** | `PUT` | `/v1/rides/customer/bookings/{id}/update/` | Cancel booking (`booking_status = 4`) |
| **Driver Booking Update** | `PUT` | `/v1/rides/driver/bookings/{id}/update/` | Accept booking (`booking_status = 2`) |

---

## 4. Key Modified Files & Locations

* `shared/src/commonMain/kotlin/com/juko/app/core/data/repository/BookingRepositoryImpl.kt`:
  * API creation, error propagation, multi-seat request splitting, real sync.
* `shared/src/commonMain/kotlin/com/juko/app/core/data/repository/SearchRepositoryImpl.kt`:
  * Search parsing, strict API pricing, preserve `front_seat_is_available`.
* `shared/src/commonMain/kotlin/com/juko/app/core/data/repository/RideRepositoryImpl.kt`:
  * Single ride retrieve, preserve `front_seat_is_available`.
* `shared/src/commonMain/kotlin/com/juko/app/feature/search/presentation/RideDetailsScreen.kt`:
  * Route coordinates passing, direct booking action, "View Bookings" dialog navigation.
* `shared/src/commonMain/kotlin/com/juko/app/feature/rides/presentation/MyRidesScreen.kt`:
  * 3 tabs (Publish, Booking, History), background sync for badges and lists.
* `shared/src/commonMain/kotlin/com/juko/app/core/network/dto/RideDtos.kt` & `BookingDtos.kt`:
  * Serialization models, lenient serializers for price strings/floats.

---

## 5. Recent Git Commits
* `df465b2`: fix(booking): eliminate silent fake local booking fallback, sync customer bookings and preserve front seat availability
* `d0b9f1c`: fix(search): strictly respect front_seat_is_available and prevent positive price override when booked
* `ab1189e`: fix(booking): retain backend route coordinates, enhance error parsing, and enforce strict API pricing
* `bf37134`: refactor: remove client-side proportional math calculation and strictly rely on backend API prices
* `dbaed23`: fix: preserve and calculate exact stop prices configured by driver across search and details
