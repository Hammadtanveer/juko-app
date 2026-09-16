package com.juko.app.core.data.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.RideStateManager
import com.juko.app.core.domain.repository.SearchRepository
import com.juko.app.core.model.SearchRideItem
import com.juko.app.core.network.dto.RideDto
import com.juko.app.core.network.dto.toSearchRideItem
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Repository implementation for ride searching.
 * Connects to Ktor HTTP client with offline-first local fallback.
 */
class SearchRepositoryImpl(
    private val httpClient: HttpClient,
    private val appConfig: AppConfig = AppConfig
) : SearchRepository {

    override fun searchRides(origin: String, destination: String): Flow<List<SearchRideItem>> = flow {
        emit(searchRidesSync(origin, destination))
    }

    override suspend fun searchRidesSync(origin: String, destination: String): List<SearchRideItem> {
        return try {
            val response = httpClient.get("${appConfig.baseUrl}/api/v1/rides/search") {
                parameter("from", origin)
                parameter("to", destination)
            }
            val rideDtos: List<RideDto> = response.body()
            if (rideDtos.isNotEmpty()) {
                rideDtos.map { it.toSearchRideItem() }
            } else {
                RideStateManager.searchRides(origin, destination)
            }
        } catch (e: Exception) {
            // Local / offline fallback
            RideStateManager.searchRides(origin, destination)
        }
    }
}
