package `in`.co.juko

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import cafe.adriel.voyager.navigator.CurrentScreen
import cafe.adriel.voyager.navigator.Navigator
import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.AuthStateManager
import com.juko.app.core.data.TokenManager
import com.juko.app.core.network.FcmTokenSyncService
import com.juko.app.core.navigation.NotificationRoute
import com.juko.app.core.navigation.NotificationRouter
import com.juko.app.core.presentation.components.LocalRootNavigator
import com.juko.app.core.presentation.theme.JukoTheme
import com.juko.app.core.storage.PendingOtpStorage
import com.juko.app.feature.auth.presentation.auth.AuthScreen
import com.juko.app.feature.auth.presentation.otp.OtpFlow
import com.juko.app.feature.auth.presentation.otp.OtpScreen
import com.juko.app.feature.main.MainContainerScreen
import com.juko.app.feature.notifications.presentation.NotificationsScreen
import com.juko.app.feature.profile.domain.usecase.GetProfileUseCase
import org.koin.compose.koinInject

@Composable
@Preview
fun App() {
    val tokenManager = koinInject<TokenManager>()
    val getProfileUseCase = koinInject<GetProfileUseCase>()
    val fcmTokenSyncService = koinInject<FcmTokenSyncService>()
    val pendingRoute by NotificationRouter.pendingRoute.collectAsState()
    val isLoggedIn by AuthStateManager.isLoggedIn.collectAsState()
    val isAuthInitialized by AuthStateManager.isInitialized.collectAsState()
    var isSessionVerified by remember { mutableStateOf(false) }
    var promptedAuthForRoute by remember { mutableStateOf<NotificationRoute?>(null) }
    val pendingOtpStorage = remember { PendingOtpStorage() }
    var pendingOtpToRestore by remember { mutableStateOf<Pair<String, OtpFlow>?>(null) }

    LaunchedEffect(Unit) {
        AuthStateManager.initialize(tokenManager)
        val token = tokenManager.getAccessToken()
        val hasToken = !token.isNullOrBlank()
        AuthStateManager.setLoggedIn(hasToken)
        AuthStateManager.markInitialized()
        if (hasToken) {
            pendingOtpStorage.clearPendingOtp()
            getProfileUseCase()
            AppConfig.deviceTokenProvider()?.takeIf { it.isNotBlank() }?.let { fcmToken ->
                fcmTokenSyncService.syncToken(fcmToken)
            }
        } else {
            val savedOtp = pendingOtpStorage.loadPendingOtp()
            val savedFlow = savedOtp?.let { session ->
                OtpFlow.entries.firstOrNull { it.name == session.flowName }
            }
            if (savedOtp != null && (savedFlow == OtpFlow.SIGNUP || savedFlow == OtpFlow.UNVERIFIED_LOGIN)) {
                pendingOtpToRestore = savedOtp.email to savedFlow
            } else if (savedOtp != null) {
                pendingOtpStorage.clearPendingOtp()
            }
        }
        isSessionVerified = true
    }

    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn) {
            pendingOtpStorage.clearPendingOtp()
            pendingOtpToRestore = null
        }
    }

    JukoTheme {
        Navigator(screen = MainContainerScreen()) { rootNavigator ->
            val inAuthFlow = rootNavigator.items.any {
                it is AuthScreen ||
                    it is com.juko.app.feature.auth.presentation.otp.OtpScreen ||
                    it is com.juko.app.feature.auth.presentation.forgotpassword.ForgotPasswordScreen ||
                    it is com.juko.app.feature.auth.presentation.resetpassword.ResetPasswordScreen
            }
            val pauseRouting = !isAuthInitialized || (isLoggedIn && !isSessionVerified) || inAuthFlow
            LaunchedEffect(pauseRouting) {
                NotificationRouter.setRoutingPaused(pauseRouting)
            }

            LaunchedEffect(pendingOtpToRestore, isAuthInitialized, isLoggedIn) {
                val pending = pendingOtpToRestore ?: return@LaunchedEffect
                if (!isAuthInitialized) return@LaunchedEffect
                if (isLoggedIn) {
                    pendingOtpStorage.clearPendingOtp()
                    pendingOtpToRestore = null
                    return@LaunchedEffect
                }
                if (rootNavigator.items.none { it is OtpScreen }) {
                    if (rootNavigator.items.none { it is AuthScreen }) {
                        rootNavigator.push(AuthScreen(initialTab = 0))
                    }
                    rootNavigator.push(
                        OtpScreen(
                            initialEmail = pending.first,
                            flow = pending.second,
                            isRestoredSession = true
                        )
                    )
                }
                pendingOtpToRestore = null
            }

            LaunchedEffect(pendingRoute, isLoggedIn, isAuthInitialized, isSessionVerified, inAuthFlow, rootNavigator.lastItem) {
                val route = pendingRoute
                if (route == null) {
                    promptedAuthForRoute = null
                    return@LaunchedEffect
                }
                if (!isAuthInitialized) return@LaunchedEffect

                if (route is NotificationRoute.SharedRide) {
                    if (!inAuthFlow && (!isLoggedIn || isSessionVerified)) {
                        promptedAuthForRoute = null
                        if (rootNavigator.canPop) {
                            rootNavigator.popUntilRoot()
                        }
                    }
                    return@LaunchedEffect
                }

                if (!isLoggedIn) {
                    if (promptedAuthForRoute != route) {
                        promptedAuthForRoute = route
                        if (!inAuthFlow) {
                            rootNavigator.push(AuthScreen())
                        }
                    } else if (!inAuthFlow) {
                        // User backed out of AuthScreen without signing in; drop stale notification route.
                        NotificationRouter.consume(route)
                        promptedAuthForRoute = null
                    }
                    return@LaunchedEffect
                }

                if (!isSessionVerified || inAuthFlow) {
                    return@LaunchedEffect
                }

                promptedAuthForRoute = null
                when (route) {
                    NotificationRoute.Notifications -> {
                        if (rootNavigator.lastItem !is NotificationsScreen) {
                            if (rootNavigator.canPop) rootNavigator.popUntilRoot()
                            rootNavigator.push(NotificationsScreen())
                        }
                        NotificationRouter.consume(route)
                    }
                    is NotificationRoute.Chat,
                    is NotificationRoute.Booking,
                    is NotificationRoute.PublishedRide,
                    is NotificationRoute.SharedRide -> {
                        if (rootNavigator.canPop) {
                            rootNavigator.popUntilRoot()
                        }
                    }
                }
            }
            CompositionLocalProvider(LocalRootNavigator provides rootNavigator) {
                CurrentScreen()
            }
        }
    }
}
