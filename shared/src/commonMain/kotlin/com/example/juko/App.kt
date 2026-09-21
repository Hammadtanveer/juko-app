package com.example.juko

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import cafe.adriel.voyager.navigator.Navigator
import com.juko.app.core.data.TokenManager
import com.juko.app.core.presentation.theme.JukoTheme
import com.juko.app.feature.auth.presentation.auth.AuthScreen
import com.juko.app.feature.home.presentation.HomeScreen
import com.juko.app.feature.main.MainContainerScreen
import org.koin.compose.koinInject

@Composable
@Preview
fun App() {
    val tokenManager = koinInject<TokenManager>()
    val getProfileUseCase = koinInject<com.juko.app.feature.profile.domain.usecase.GetProfileUseCase>()

    LaunchedEffect(Unit) {
        com.juko.app.core.data.AuthStateManager.initialize(tokenManager)
        val token = tokenManager.getAccessToken()
        val hasToken = !token.isNullOrBlank()
        com.juko.app.core.data.AuthStateManager.setLoggedIn(hasToken)
        if (hasToken) {
            getProfileUseCase()
        }
    }

    JukoTheme {
        Navigator(screen = MainContainerScreen())
    }
}
