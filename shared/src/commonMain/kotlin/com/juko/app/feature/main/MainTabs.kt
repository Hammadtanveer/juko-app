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
        Navigator(com.juko.app.feature.rides.presentation.MyRidesScreen()) { navigator ->
            LaunchedEffect(isLoggedIn) {
                if (!isLoggedIn && navigator.canPop) {
                    navigator.popUntilRoot()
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
        Navigator(com.juko.app.feature.inbox.presentation.InboxScreen()) { navigator ->
            LaunchedEffect(isLoggedIn) {
                if (!isLoggedIn && navigator.canPop) {
                    navigator.popUntilRoot()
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
