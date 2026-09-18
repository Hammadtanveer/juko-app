package com.juko.app.core.data

import com.juko.app.core.location.PlaceSuggestion
import com.juko.app.core.model.RecentSearch
import com.juko.app.core.storage.RecentSearchStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.Clock

/**
 * Global reactive manager for Recent Searches stored in local device memory/storage.
 */
object RecentSearchesManager {

    private val storage = RecentSearchStorage()

    private val defaultSearches = emptyList<RecentSearch>()

    private val _recentSearches = MutableStateFlow<List<RecentSearch>>(emptyList())
    val recentSearches: StateFlow<List<RecentSearch>> = _recentSearches.asStateFlow()

    init {
        loadInitialSearches()
    }

    fun loadInitialSearches() {
        val loaded = storage.loadSearches()
        if (loaded != null) {
            _recentSearches.value = loaded
        } else {
            // First launch: initialize with the default searches and save to storage
            _recentSearches.value = defaultSearches
            storage.saveSearches(defaultSearches)
        }
    }

    /**
     * Records a new search or moves an existing search to the top of recent searches.
     */
    fun addSearch(
        from: String,
        to: String,
        passengers: Int = 1,
        date: String = "Today",
        originLatitude: Double? = null,
        originLongitude: Double? = null,
        destLatitude: Double? = null,
        destLongitude: Double? = null
    ) {
        val cleanFrom = from.trim()
        val cleanTo = to.trim()
        if (cleanFrom.isBlank() || cleanTo.isBlank()) return

        val now = Clock.System.now().toEpochMilliseconds()
        val newSearch = RecentSearch(
            from = cleanFrom,
            to = cleanTo,
            passengers = passengers.coerceIn(1, 6),
            date = date.ifBlank { "Today" },
            timestamp = now,
            originLatitude = originLatitude,
            originLongitude = originLongitude,
            destLatitude = destLatitude,
            destLongitude = destLongitude
        )

        // Remove any existing entry for the same route (case-insensitive)
        val filtered = _recentSearches.value.filterNot {
            it.from.equals(cleanFrom, ignoreCase = true) &&
            it.to.equals(cleanTo, ignoreCase = true)
        }

        // Prepend the new search and keep up to 10 most recent
        val updatedList = (listOf(newSearch) + filtered).take(10)
        _recentSearches.value = updatedList
        storage.saveSearches(updatedList)
    }

    /**
     * Removes an individual search from recent searches.
     */
    fun removeSearch(search: RecentSearch) {
        val updated = _recentSearches.value.filterNot {
            it.from.equals(search.from, ignoreCase = true) &&
            it.to.equals(search.to, ignoreCase = true)
        }
        _recentSearches.value = updated
        storage.saveSearches(updated)
    }

    /**
     * Clears all recent searches from local memory and storage.
     */
    fun clearAll() {
        _recentSearches.value = emptyList()
        storage.clearSearches()
    }

    /**
     * Searches local recent searches for exact or prefix matching place and returns its saved coordinates.
     * Saves Google Places API calls completely for previously searched cities.
     */
    fun findMatchingPlace(query: String): Pair<String, Pair<Double, Double>>? {
        val trimmed = query.trim()
        if (trimmed.length < 2) return null

        // 1. Exact match
        for (s in _recentSearches.value) {
            if (s.from.equals(trimmed, ignoreCase = true) && s.originLatitude != null && s.originLongitude != null) {
                return s.from to (s.originLatitude to s.originLongitude)
            }
            if (s.to.equals(trimmed, ignoreCase = true) && s.destLatitude != null && s.destLongitude != null) {
                return s.to to (s.destLatitude to s.destLongitude)
            }
        }

        // 2. Prefix match
        for (s in _recentSearches.value) {
            if (s.from.startsWith(trimmed, ignoreCase = true) && s.originLatitude != null && s.originLongitude != null) {
                return s.from to (s.originLatitude to s.originLongitude)
            }
            if (s.to.startsWith(trimmed, ignoreCase = true) && s.destLatitude != null && s.destLongitude != null) {
                return s.to to (s.destLatitude to s.destLongitude)
            }
        }

        // 3. Substring match
        for (s in _recentSearches.value) {
            if (s.from.contains(trimmed, ignoreCase = true) && s.originLatitude != null && s.originLongitude != null) {
                return s.from to (s.originLatitude to s.originLongitude)
            }
            if (s.to.contains(trimmed, ignoreCase = true) && s.destLatitude != null && s.destLongitude != null) {
                return s.to to (s.destLatitude to s.destLongitude)
            }
        }

        return null
    }

    /**
     * Returns matching PlaceSuggestions directly from recent searches without calling Google Places API.
     */
    fun findRecentSuggestions(query: String): List<PlaceSuggestion> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()

        val results = mutableListOf<PlaceSuggestion>()
        val seenNames = mutableSetOf<String>()

        for (s in _recentSearches.value) {
            if (s.from.contains(trimmed, ignoreCase = true) && seenNames.add(s.from.lowercase())) {
                results.add(
                    PlaceSuggestion(
                        placeId = "recent_${s.from.lowercase().replace(" ", "_")}",
                        primaryText = s.from,
                        secondaryText = "Recent Search",
                        latitude = s.originLatitude,
                        longitude = s.originLongitude
                    )
                )
            }
            if (s.to.contains(trimmed, ignoreCase = true) && seenNames.add(s.to.lowercase())) {
                results.add(
                    PlaceSuggestion(
                        placeId = "recent_${s.to.lowercase().replace(" ", "_")}",
                        primaryText = s.to,
                        secondaryText = "Recent Search",
                        latitude = s.destLatitude,
                        longitude = s.destLongitude
                    )
                )
            }
        }
        return results
    }
}
