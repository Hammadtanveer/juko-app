package com.juko.app.core.domain.repository

import com.juko.app.core.model.SearchRideItem
import kotlinx.coroutines.flow.Flow

/**
 * Domain repository for searching and discovering rides.
 */
interface SearchRepository {
    /**
     * Search rides with reactive Flow updates.
     */
    fun searchRides(origin: String, destination: String): Flow<List<SearchRideItem>>

    /**
     * Search rides directly.
     */
    suspend fun searchRidesSync(origin: String, destination: String): List<SearchRideItem>
}
