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
        val pendingRoute by com.juko.app.core.navigation.NotificationRouter.pendingRoute.collectAsState()
        val isRoutingPaused by com.juko.app.core.navigation.NotificationRouter.isRoutingPaused.collectAsState()
        Navigator(HomeScreen()) { navigator ->
            LaunchedEffect(isLoggedIn) {
                if (!isLoggedIn && navigator.canPop && pendingRoute !is com.juko.app.core.navigation.NotificationRoute.SharedRide) {
                    navigator.popUntilRoot()
                }
            }
            LaunchedEffect(pendingRoute, isRoutingPaused, navigator.lastItem) {
                if (isRoutingPaused) return@LaunchedEffect
                val route = pendingRoute as? com.juko.app.core.navigation.NotificationRoute.SharedRide ?: return@LaunchedEffect
                val targetRideId = com.juko.app.core.navigation.NotificationRouter.normalizeRideId(route.rideId)
                if (targetRideId.isNotBlank()) {
                    val current = navigator.lastItem as? com.juko.app.feature.search.presentation.RideDetailsScreen
                    if (current == null || com.juko.app.core.navigation.NotificationRouter.normalizeRideId(current.ride.id) != targetRideId) {
                        if (navigator.canPop) navigator.popUntilRoot()
                        navigator.push(com.juko.app.feature.search.presentation.RideDetailsScreen.forRideId(targetRideId))
                    }
                }
                com.juko.app.core.navigation.NotificationRouter.consume(route)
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
        val rideRepository = org.koin.compose.koinInject<com.juko.app.core.domain.repository.RideRepository>()
        val pendingRoute by com.juko.app.core.navigation.NotificationRouter.pendingRoute.collectAsState()
        val isRoutingPaused by com.juko.app.core.navigation.NotificationRouter.isRoutingPaused.collectAsState()
        Navigator(com.juko.app.feature.rides.presentation.MyRidesScreen()) { navigator ->
            fun openOrRefreshBookedRide(bookingId: String, title: String, body: String) {
                bookingRepository.selectRidesTab(1)
                val targetId = com.juko.app.core.navigation.NotificationRouter.normalizeBookingId(bookingId)
                val current = navigator.lastItem as? com.juko.app.feature.rides.presentation.BookedRideDetailScreen
                if (current != null && com.juko.app.core.navigation.NotificationRouter.normalizeBookingId(current.bookingId) == targetId) {
                    if ((title.isNotBlank() && title != current.notificationTitle) ||
                        (body.isNotBlank() && body != current.notificationBody)
                    ) {
                        navigator.replace(
                            com.juko.app.feature.rides.presentation.BookedRideDetailScreen(
                                bookingId = targetId,
                                notificationTitle = title,
                                notificationBody = body,
                                refreshKey = com.juko.app.core.navigation.NotificationRouter.requestScreenRefresh()
                            )
                        )
                    } else {
                        com.juko.app.core.navigation.NotificationRouter.requestScreenRefresh()
                    }
                } else {
                    if (navigator.canPop) navigator.popUntilRoot()
                    navigator.push(
                        com.juko.app.feature.rides.presentation.BookedRideDetailScreen(
                            bookingId = targetId,
                            notificationTitle = title,
                            notificationBody = body
                        )
                    )
                }
            }

            fun openOrRefreshPublishedRide(rideId: String, title: String, body: String) {
                bookingRepository.selectRidesTab(0)
                val targetId = com.juko.app.core.navigation.NotificationRouter.normalizeRideId(rideId)
                val current = navigator.lastItem as? com.juko.app.feature.postride.presentation.PublishedRideDetailScreen
                if (current != null && com.juko.app.core.navigation.NotificationRouter.normalizeRideId(current.rideId) == targetId) {
                    if ((title.isNotBlank() && title != current.notificationTitle) ||
                        (body.isNotBlank() && body != current.notificationBody)
                    ) {
                        navigator.replace(
                            com.juko.app.feature.postride.presentation.PublishedRideDetailScreen(
                                rideId = targetId,
                                notificationTitle = title,
                                notificationBody = body,
                                refreshKey = com.juko.app.core.navigation.NotificationRouter.requestScreenRefresh()
                            )
                        )
                    } else {
                        com.juko.app.core.navigation.NotificationRouter.requestScreenRefresh()
                    }
                } else {
                    if (navigator.canPop) navigator.popUntilRoot()
                    navigator.push(
                        com.juko.app.feature.postride.presentation.PublishedRideDetailScreen(
                            rideId = targetId,
                            notificationTitle = title,
                            notificationBody = body
                        )
                    )
                }
            }

            LaunchedEffect(isLoggedIn) {
                if (!isLoggedIn && navigator.canPop) {
                    navigator.popUntilRoot()
                }
            }
            LaunchedEffect(pendingRoute, isLoggedIn, isRoutingPaused, navigator.lastItem) {
                if (!isLoggedIn || isRoutingPaused) return@LaunchedEffect
                when (val route = pendingRoute) {
                    is com.juko.app.core.navigation.NotificationRoute.Booking -> {
                        val targetBookingId = com.juko.app.core.navigation.NotificationRouter.normalizeBookingId(route.bookingId)
                        val targetRideId = com.juko.app.core.navigation.NotificationRouter.normalizeRideId(route.rideId)
                        if (route.isAmbiguousRole) {
                            var matchedBooking = bookingRepository.customerBookings.value.find {
                                (targetBookingId.isNotBlank() && com.juko.app.core.navigation.NotificationRouter.normalizeBookingId(it.id) == targetBookingId) ||
                                    (targetBookingId.isBlank() && targetRideId.isNotBlank() && com.juko.app.core.navigation.NotificationRouter.normalizeRideId(it.rideId) == targetRideId)
                            }
                            if (matchedBooking == null) {
                                bookingRepository.getCustomerBookings()
                                matchedBooking = bookingRepository.customerBookings.value.find {
                                    (targetBookingId.isNotBlank() && com.juko.app.core.navigation.NotificationRouter.normalizeBookingId(it.id) == targetBookingId) ||
                                        (targetBookingId.isBlank() && targetRideId.isNotBlank() && com.juko.app.core.navigation.NotificationRouter.normalizeRideId(it.rideId) == targetRideId)
                                }
                            }
                            if (matchedBooking != null) {
                                openOrRefreshBookedRide(matchedBooking.id, route.title, route.body)
                            } else {
                                var matchedPublished = rideRepository.publishedRides.value.find { ride ->
                                    (targetRideId.isNotBlank() && com.juko.app.core.navigation.NotificationRouter.normalizeRideId(ride.id) == targetRideId) ||
                                        (targetBookingId.isNotBlank() && ride.passengersList.any { com.juko.app.core.navigation.NotificationRouter.normalizeBookingId(it.id) == targetBookingId })
                                }
                                if (matchedPublished == null) {
                                    rideRepository.getPublishedRides()
                                    matchedPublished = rideRepository.publishedRides.value.find { ride ->
                                        (targetRideId.isNotBlank() && com.juko.app.core.navigation.NotificationRouter.normalizeRideId(ride.id) == targetRideId) ||
                                            (targetBookingId.isNotBlank() && ride.passengersList.any { com.juko.app.core.navigation.NotificationRouter.normalizeBookingId(it.id) == targetBookingId })
                                    }
                                }
                                when {
                                    matchedPublished != null ->
                                        openOrRefreshPublishedRide(matchedPublished.id, route.title, route.body)
                                    targetBookingId.isNotBlank() ->
                                        openOrRefreshBookedRide(targetBookingId, route.title, route.body)
                                    targetRideId.isNotBlank() ->
                                        openOrRefreshPublishedRide(targetRideId, route.title, route.body)
                                    else -> {
                                        bookingRepository.selectRidesTab(1)
                                        if (navigator.canPop) navigator.popUntilRoot()
                                    }
                                }
                            }
                        } else if (targetBookingId.isNotBlank()) {
                            openOrRefreshBookedRide(targetBookingId, route.title, route.body)
                        } else if (targetRideId.isNotBlank()) {
                            var matchedBooking = bookingRepository.customerBookings.value.find {
                                com.juko.app.core.navigation.NotificationRouter.normalizeRideId(it.rideId) == targetRideId
                            }
                            if (matchedBooking == null) {
                                bookingRepository.getCustomerBookings()
                                matchedBooking = bookingRepository.customerBookings.value.find {
                                    com.juko.app.core.navigation.NotificationRouter.normalizeRideId(it.rideId) == targetRideId
                                }
                            }
                            if (matchedBooking != null) {
                                openOrRefreshBookedRide(matchedBooking.id, route.title, route.body)
                            } else {
                                bookingRepository.selectRidesTab(1)
                                if (navigator.canPop) navigator.popUntilRoot()
                            }
                        } else {
                            bookingRepository.selectRidesTab(1)
                            if (navigator.canPop) navigator.popUntilRoot()
                        }
                        com.juko.app.core.navigation.NotificationRouter.consume(route)
                    }
                    is com.juko.app.core.navigation.NotificationRoute.PublishedRide -> {
                        val targetRideId = com.juko.app.core.navigation.NotificationRouter.normalizeRideId(route.rideId)
                        if (route.isDriverTarget) {
                            if (targetRideId.isNotBlank()) {
                                openOrRefreshPublishedRide(targetRideId, route.title, route.body)
                            } else {
                                bookingRepository.selectRidesTab(0)
                                if (navigator.canPop) navigator.popUntilRoot()
                            }
                        } else if (targetRideId.isNotBlank()) {
                            var matchedPublished = rideRepository.publishedRides.value.find {
                                com.juko.app.core.navigation.NotificationRouter.normalizeRideId(it.id) == targetRideId
                            }
                            var matchedBooking = bookingRepository.customerBookings.value.find {
                                com.juko.app.core.navigation.NotificationRouter.normalizeRideId(it.rideId) == targetRideId
                            }
                            if (matchedPublished == null && matchedBooking == null) {
                                rideRepository.getPublishedRides()
                                matchedPublished = rideRepository.publishedRides.value.find {
                                    com.juko.app.core.navigation.NotificationRouter.normalizeRideId(it.id) == targetRideId
                                }
                                if (matchedPublished == null) {
                                    bookingRepository.getCustomerBookings()
                                    matchedBooking = bookingRepository.customerBookings.value.find {
                                        com.juko.app.core.navigation.NotificationRouter.normalizeRideId(it.rideId) == targetRideId
                                    }
                                }
                            }
                            if (matchedBooking != null) {
                                openOrRefreshBookedRide(matchedBooking.id, route.title, route.body)
                            } else {
                                openOrRefreshPublishedRide(targetRideId, route.title, route.body)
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
        val isRoutingPaused by com.juko.app.core.navigation.NotificationRouter.isRoutingPaused.collectAsState()
        val currentUserId by com.juko.app.core.data.AuthStateManager.currentUserId.collectAsState()
        val getInboxUseCase = org.koin.compose.koinInject<com.juko.app.feature.inbox.domain.usecase.GetInboxUseCase>()
        val getProfileUseCase = org.koin.compose.koinInject<com.juko.app.feature.profile.domain.usecase.GetProfileUseCase>()
        Navigator(com.juko.app.feature.inbox.presentation.InboxScreen()) { navigator ->
            LaunchedEffect(isLoggedIn) {
                if (!isLoggedIn && navigator.canPop) {
                    navigator.popUntilRoot()
                }
            }
            LaunchedEffect(pendingRoute, isLoggedIn, isRoutingPaused, currentUserId, navigator.lastItem) {
                if (!isLoggedIn || isRoutingPaused) return@LaunchedEffect
                val route = pendingRoute as? com.juko.app.core.navigation.NotificationRoute.Chat ?: return@LaunchedEffect

                var resolvedUserId = currentUserId
                if (resolvedUserId == null) {
                    getProfileUseCase(forceRefresh = false)
                    resolvedUserId = com.juko.app.core.data.AuthStateManager.currentUserId.value
                }
                if (resolvedUserId == null) return@LaunchedEffect

                val otherUserId = com.juko.app.core.navigation.NotificationRouter.resolveChatOtherUserId(route, resolvedUserId)
                if (route.rideId > 0 && otherUserId > 0 && otherUserId != resolvedUserId) {
                    var resolvedReadOnly = route.isReadOnly ||
                        (route.rideEndTime.isNotBlank() && com.juko.app.core.network.dto.isRideChatArchived(route.rideEndTime)) ||
                        com.juko.app.core.data.RideStateManager.rideHistory.value.any {
                            com.juko.app.core.navigation.NotificationRouter.normalizeRideId(it.id).toIntOrNull() == route.rideId
                        }
                    var resolvedParticipantName = route.participantName
                    var resolvedParticipantAvatar: String? = null
                    var resolvedRouteInfo = route.routeInfo

                    if (!resolvedReadOnly || resolvedRouteInfo.isBlank()) {
                        val conv = try {
                            getInboxUseCase().getOrNull()?.find {
                                it.rideId == route.rideId && it.userId == otherUserId
                            }
                        } catch (_: Exception) {
                            null
                        }
                        if (conv != null) {
                            if (com.juko.app.core.network.dto.isRideChatArchived(conv.rideEndTime)) {
                                resolvedReadOnly = true
                            }
                            if (resolvedParticipantName.isBlank() || resolvedParticipantName == "Chat") {
                                resolvedParticipantName = conv.participantName
                            }
                            if (resolvedRouteInfo.isBlank()) {
                                resolvedRouteInfo = conv.route
                            }
                            resolvedParticipantAvatar = conv.avatarUrl
                        }
                    }

                    val current = navigator.lastItem as? com.juko.app.feature.inbox.presentation.ChatScreen
                    if (current?.rideId != route.rideId || current.receiverId != otherUserId || current.isReadOnly != resolvedReadOnly) {
                        if (navigator.canPop) navigator.popUntilRoot()
                        navigator.push(
                            com.juko.app.feature.inbox.presentation.ChatScreen(
                                conversationId = "chat_${route.rideId}_$otherUserId",
                                participantName = resolvedParticipantName,
                                participantAvatar = resolvedParticipantAvatar,
                                routeInfo = resolvedRouteInfo,
                                rideId = route.rideId,
                                receiverId = otherUserId,
                                isReadOnly = resolvedReadOnly
                            )
                        )
                    }
                    com.juko.app.core.navigation.NotificationRouter.consume(route)
                } else {
                    com.juko.app.core.navigation.NotificationRouter.fallbackToNotifications(route)
                }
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
