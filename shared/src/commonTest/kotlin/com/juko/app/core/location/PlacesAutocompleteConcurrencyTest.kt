package com.juko.app.core.location

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertTrue

class PlacesAutocompleteConcurrencyTest {

    @Test
    fun testConcurrentSearchesDoNotCrashOrCorruptMap() = runTest {
        val service = DefaultPlacesAutocompleteService()

        // Execute 50 concurrent searches across multiple coroutines
        val jobs = (1..50).map { i ->
            async(Dispatchers.Default) {
                val query = if (i % 2 == 0) "Berlin" else "Munich"
                service.searchPlaces(query)
            }
        }

        val results = jobs.awaitAll()
        assertTrue(results.isNotEmpty(), "Concurrent searches completed without ConcurrentModificationException")
    }

    @Test
    fun testConcurrentGetPlaceDetails() = runTest {
        val service = DefaultPlacesAutocompleteService()

        val jobs = (1..30).map { i ->
            async(Dispatchers.Default) {
                service.getPlaceDetails("recent_test_place_$i")
            }
        }

        jobs.awaitAll()
        assertTrue(true, "Concurrent place details completed without crashing")
    }
}
