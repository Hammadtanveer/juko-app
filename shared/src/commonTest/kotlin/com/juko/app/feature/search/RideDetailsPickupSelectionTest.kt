package com.juko.app.feature.search

import com.juko.app.core.model.RouteLocation
import com.juko.app.feature.search.presentation.RideDetailsScreen
import kotlin.test.Test
import kotlin.test.assertEquals

class RideDetailsPickupSelectionTest {

    private val route = listOf(
        RouteLocation(id = "0", name = "Seohara", order = 0, isSource = true),
        RouteLocation(id = "1", name = "Noorpur", order = 1),
        RouteLocation(id = "2", name = "Delhi", order = 2, isDestination = true)
    )

    @Test
    fun selectsExactIntermediateStop() {
        assertEquals(1, RideDetailsScreen.resolvePickupStopIndex(route, "Noorpur"))
    }

    @Test
    fun selectsPartialQueryMatch() {
        assertEquals(1, RideDetailsScreen.resolvePickupStopIndex(route, "Noor"))
    }

    @Test
    fun selectsCityPartFromFullPlaceName() {
        assertEquals(1, RideDetailsScreen.resolvePickupStopIndex(route, "Noorpur, Bijnor, Uttar Pradesh"))
    }

    @Test
    fun neverSelectsDestinationAsPickup() {
        assertEquals(0, RideDetailsScreen.resolvePickupStopIndex(route, "Delhi"))
    }

    @Test
    fun blankQueryUsesFallbackIndex() {
        assertEquals(1, RideDetailsScreen.resolvePickupStopIndex(route, "", fallbackIndex = 1))
    }
}
