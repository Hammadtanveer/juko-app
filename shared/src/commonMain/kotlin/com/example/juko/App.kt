package com.example.juko

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.tooling.preview.Preview
import cafe.adriel.voyager.navigator.Navigator
import com.juko.app.core.data.AuthStateManager
import com.juko.app.core.data.TokenManager
import com.juko.app.core.presentation.theme.JukoTheme
import com.juko.app.feature.main.MainContainerScreen
import com.juko.app.feature.profile.domain.usecase.GetProfileUseCase
import org.koin.compose.koinInject

@Composable
@Preview
fun App() {
    val tokenManager = koinInject<TokenManager>()
    val getProfileUseCase = koinInject<GetProfileUseCase>()

    LaunchedEffect(Unit) {
        AuthStateManager.initialize(tokenManager)
        val token = tokenManager.getAccessToken()
        val hasToken = !token.isNullOrBlank()
        AuthStateManager.setLoggedIn(hasToken)
        if (hasToken) {
            getProfileUseCase()
        }
    }

    JukoTheme {
        Navigator(screen = MainContainerScreen())
    }
}
