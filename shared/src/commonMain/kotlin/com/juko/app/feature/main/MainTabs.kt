package com.juko.app.feature.main

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import cafe.adriel.voyager.navigator.CurrentScreen
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.tab.Tab
import cafe.adriel.voyager.navigator.tab.TabOptions
import com.juko.app.feature.home.presentation.HomeScreen
import com.juko.app.feature.postride.presentation.PostRideRouteScreen

internal object SearchTab : Tab {
    override val options: TabOptions
        @Composable
        get() {
            val icon = rememberVectorPainter(Icons.Outlined.Search)
            return remember {
                TabOptions(
                    index = 0u,
                    title = "Search",
                    icon = icon
                )
            }
        }

    @Composable
    override fun Content() {
        val isLoggedIn by com.juko.app.core.data.AuthStateManager.isLoggedIn.collectAsState()
        Navigator(HomeScreen()) { navigator ->
            LaunchedEffect(isLoggedIn) {
                if (!isLoggedIn && navigator.canPop) {
                    navigator.popUntilRoot()
                }
            }
            CurrentScreen()
        }
    }
}

internal object PublishTab : Tab {
    override val options: TabOptions
        @Composable
        get() {
            val icon = rememberVectorPainter(Icons.Outlined.AddCircle)
            return remember {
                TabOptions(
                    index = 1u,
                    title = "Publish",
                    icon = icon
                )
            }
        }

    @Composable
    override fun Content() {
        Navigator(PostRideRouteScreen())
    }
}

internal object YourRidesTab : Tab {
    override val options: TabOptions
        @Composable
        get() {
            val icon = rememberVectorPainter(Icons.Outlined.DirectionsCar)
            return remember {
                TabOptions(
                    index = 2u,
                    title = "Your Rides",
                    icon = icon
                )
            }
        }

    @Composable
    override fun Content() {
        val isLoggedIn by com.juko.app.core.data.AuthStateManager.isLoggedIn.collectAsState()
        val bookingRepository = org.koin.compose.koinInject<com.juko.app.core.domain.repository.BookingRepository>()
        val pendingRoute by com.juko.app.core.navigation.NotificationRouter.pendingRoute.collectAsState()
        Navigator(com.juko.app.feature.rides.presentation.MyRidesScreen()) { navigator ->
            LaunchedEffect(isLoggedIn) {
                if (!isLoggedIn && navigator.canPop) {
                    navigator.popUntilRoot()
                }
            }
            LaunchedEffect(pendingRoute, isLoggedIn, navigator.lastItem) {
                if (!isLoggedIn) return@LaunchedEffect
                when (val route = pendingRoute) {
                    is com.juko.app.core.navigation.NotificationRoute.Booking -> {
                        bookingRepository.selectRidesTab(1)
                        if (route.bookingId.isNotBlank()) {
                            val current = navigator.lastItem as? com.juko.app.feature.rides.presentation.BookedRideDetailScreen
                            if (current?.bookingId != route.bookingId) {
                                if (navigator.canPop) navigator.popUntilRoot()
                                navigator.push(
                                    com.juko.app.feature.rides.presentation.BookedRideDetailScreen(
                                        bookingId = route.bookingId,
                                        notificationTitle = route.title,
                                        notificationBody = route.body
                                    )
                                )
                            }
                        } else if (navigator.canPop) {
                            navigator.popUntilRoot()
                        }
                        com.juko.app.core.navigation.NotificationRouter.consume(route)
                    }
                    is com.juko.app.core.navigation.NotificationRoute.PublishedRide -> {
                        if (route.rideId.isNotBlank()) {
                            var matchedBooking = bookingRepository.customerBookings.value.find { it.rideId == route.rideId }
                            if (matchedBooking == null) {
                                bookingRepository.getCustomerBookings()
                                matchedBooking = bookingRepository.customerBookings.value.find { it.rideId == route.rideId }
                            }
                            if (matchedBooking != null) {
                                bookingRepository.selectRidesTab(1)
                                val current = navigator.lastItem as? com.juko.app.feature.rides.presentation.BookedRideDetailScreen
                                if (current?.bookingId != matchedBooking.id) {
                                    if (navigator.canPop) navigator.popUntilRoot()
                                    navigator.push(
                                        com.juko.app.feature.rides.presentation.BookedRideDetailScreen(
                                            bookingId = matchedBooking.id,
                                            notificationTitle = route.title,
                                            notificationBody = route.body
                                        )
                                    )
                                }
                            } else {
                                bookingRepository.selectRidesTab(0)
                                val current = navigator.lastItem as? com.juko.app.feature.postride.presentation.PublishedRideDetailScreen
                                if (current?.rideId != route.rideId) {
                                    if (navigator.canPop) navigator.popUntilRoot()
                                    navigator.push(
                                        com.juko.app.feature.postride.presentation.PublishedRideDetailScreen(
                                            rideId = route.rideId,
                                            notificationTitle = route.title,
                                            notificationBody = route.body
                                        )
                                    )
                                }
                            }
                        } else {
                            bookingRepository.selectRidesTab(0)
                            if (navigator.canPop) navigator.popUntilRoot()
                        }
                        com.juko.app.core.navigation.NotificationRouter.consume(route)
                    }
                    else -> {}
                }
            }
            CurrentScreen()
        }
    }
}

internal object InboxTab : Tab {
    override val options: TabOptions
        @Composable
        get() {
            val icon = rememberVectorPainter(Icons.Outlined.ChatBubble)
            return remember {
                TabOptions(
                    index = 3u,
                    title = "Inbox",
                    icon = icon
                )
            }
        }

    @Composable
    override fun Content() {
        val isLoggedIn by com.juko.app.core.data.AuthStateManager.isLoggedIn.collectAsState()
        val pendingRoute by com.juko.app.core.navigation.NotificationRouter.pendingRoute.collectAsState()
        val currentUserId by com.juko.app.core.data.AuthStateManager.currentUserId.collectAsState()
        Navigator(com.juko.app.feature.inbox.presentation.InboxScreen()) { navigator ->
            LaunchedEffect(isLoggedIn) {
                if (!isLoggedIn && navigator.canPop) {
                    navigator.popUntilRoot()
                }
            }
            LaunchedEffect(pendingRoute, isLoggedIn, navigator.lastItem) {
                if (!isLoggedIn) return@LaunchedEffect
                val route = pendingRoute as? com.juko.app.core.navigation.NotificationRoute.Chat ?: return@LaunchedEffect
                val otherUserId = com.juko.app.core.navigation.NotificationRouter.resolveChatOtherUserId(route, currentUserId)
                if (route.rideId > 0 && otherUserId > 0) {
                    val current = navigator.lastItem as? com.juko.app.feature.inbox.presentation.ChatScreen
                    if (current?.rideId != route.rideId || current.receiverId != otherUserId) {
                        if (navigator.canPop) navigator.popUntilRoot()
                        navigator.push(
                            com.juko.app.feature.inbox.presentation.ChatScreen(
                                conversationId = "chat_${route.rideId}_$otherUserId",
                                participantName = route.participantName,
                                routeInfo = route.routeInfo,
                                rideId = route.rideId,
                                receiverId = otherUserId
                            )
                        )
                    }
                }
                com.juko.app.core.navigation.NotificationRouter.consume(route)
            }
            CurrentScreen()
        }
    }
}

internal object ProfileTab : Tab {
    override val options: TabOptions
        @Composable
        get() {
            val icon = rememberVectorPainter(Icons.Outlined.Person)
            return remember {
                TabOptions(
                    index = 4u,
                    title = "Profile",
                    icon = icon
                )
            }
        }

    @Composable
    override fun Content() {
        val isLoggedIn by com.juko.app.core.data.AuthStateManager.isLoggedIn.collectAsState()
        Navigator(com.juko.app.feature.profile.presentation.ProfileScreen()) { navigator ->
            LaunchedEffect(isLoggedIn) {
                if (!isLoggedIn && navigator.canPop) {
                    navigator.popUntilRoot()
                }
            }
            CurrentScreen()
        }
    }
}
