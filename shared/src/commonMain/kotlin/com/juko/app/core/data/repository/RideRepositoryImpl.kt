package com.juko.app.core.data.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.RideStateManager
import com.juko.app.core.domain.repository.RideRepository
import com.juko.app.core.location.PlaceLocation
import com.juko.app.core.model.PublishedRideModel
import com.juko.app.core.network.dto.PublishRideRequestDto
import com.juko.app.core.network.dto.RideDto
import com.juko.app.core.network.dto.toPublishedRideModel
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.flow.StateFlow

/**
 * Repository implementation for managing driver's published rides.
 * Connects to Ktor HTTP endpoints with real-time RideStateManager local caching.
 */
class RideRepositoryImpl(
    private val httpClient: HttpClient,
    private val appConfig: AppConfig = AppConfig
) : RideRepository {

    override val publishedRides: StateFlow<List<PublishedRideModel>> = RideStateManager.publishedRides

    override suspend fun getPublishedRides(): List<PublishedRideModel> {
        return try {
            val response = httpClient.get("${appConfig.baseUrl}/api/v1/rides")
            val dtos: List<RideDto> = response.body()
            dtos.map { it.toPublishedRideModel() }
        } catch (e: Exception) {
            RideStateManager.publishedRides.value
        }
    }

    override suspend fun getRideById(rideId: String): PublishedRideModel? {
        return try {
            val response = httpClient.get("${appConfig.baseUrl}/api/v1/rides/$rideId")
            val dto: RideDto = response.body()
            dto.toPublishedRideModel()
        } catch (e: Exception) {
            RideStateManager.publishedRides.value.find { it.id == rideId }
        }
    }

    override suspend fun publishRide(
        origin: String,
        destination: String,
        stops: List<String>,
        departureDate: String,
        departureTime: String,
        totalSeats: Int,
        pricePerSeat: Int,
        destinationPrices: Map<String, Int>,
        vehicleName: String,
        isDraft: Boolean,
        originLocation: PlaceLocation?,
        destinationLocation: PlaceLocation?,
        pickupLocations: List<PlaceLocation>
    ): PublishedRideModel {
        val localRide = RideStateManager.publishRide(
            origin = origin,
            destination = destination,
            stops = stops,
            departureDate = departureDate,
            departureTime = departureTime,
            totalSeats = totalSeats,
            pricePerSeat = pricePerSeat,
            destinationPrices = destinationPrices,
            vehicleName = vehicleName,
            isDraft = isDraft,
            originLocation = originLocation,
            destinationLocation = destinationLocation,
            pickupLocations = pickupLocations
        )

        try {
            val requestDto = PublishRideRequestDto(
                id = localRide.id,
                driverId = "dr_001",
                origin = origin,
                destination = destination,
                departureTime = 0L,
                pricePerSeat = pricePerSeat,
                availableSeats = totalSeats,
                vehicleId = vehicleName,
                stops = stops,
                originLatitude = originLocation?.latitude,
                originLongitude = originLocation?.longitude,
                destinationLatitude = destinationLocation?.latitude,
                destinationLongitude = destinationLocation?.longitude
            )
            httpClient.post("${appConfig.baseUrl}/api/v1/rides") {
                contentType(ContentType.Application.Json)
                setBody(requestDto)
            }
        } catch (_: Exception) {
            // Local state preserved
        }

        return localRide
    }

    override suspend fun updatePublishedRide(
        rideId: String,
        origin: String?,
        destination: String?,
        intermediateStops: List<String>?,
        departureDate: String?,
        departureTime: String?,
        totalSeats: Int?,
        pricePerSeat: Int?,
        destinationPrices: Map<String, Int>?
    ): Boolean {
        val updated = RideStateManager.updatePublishedRide(
            rideId, origin, destination, intermediateStops,
            departureDate, departureTime, totalSeats, pricePerSeat, destinationPrices
        )

        try {
            httpClient.put("${appConfig.baseUrl}/api/v1/rides/$rideId") {
                contentType(ContentType.Application.Json)
            }
        } catch (_: Exception) {}

        return updated
    }

    override suspend fun deletePublishedRide(rideId: String): Boolean {
        val deleted = RideStateManager.deletePublishedRide(rideId)
        try {
            httpClient.delete("${appConfig.baseUrl}/api/v1/rides/$rideId")
        } catch (_: Exception) {}
        return deleted
    }
}
