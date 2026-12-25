package com.juko.app.feature.auth.presentation.login

import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import com.juko.app.core.util.toUserFriendlyMessage
import com.juko.app.feature.auth.domain.usecase.LoginUseCase
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LoginViewModel(
    private val loginUseCase: LoginUseCase
) : ScreenModel {

    private val _state = MutableStateFlow(LoginState())
    val state = _state.asStateFlow()

    private val _effect = Channel<LoginSideEffect>()
    val effect = _effect.receiveAsFlow()

    fun onEvent(event: LoginEvent) {
        when (event) {
            is LoginEvent.EmailChanged -> {
                _state.update { it.copy(email = event.value, emailError = null) }
            }
            is LoginEvent.PasswordChanged -> {
                _state.update { it.copy(password = event.value.take(16), passwordError = null) }
            }
            is LoginEvent.Submit -> performLogin()
            is LoginEvent.SignupClicked -> {
                screenModelScope.launch { _effect.send(LoginSideEffect.NavigateToSignup) }
            }
            is LoginEvent.ForgotPasswordClicked -> {
                screenModelScope.launch { _effect.send(LoginSideEffect.NavigateToForgotPassword) }
            }
            is LoginEvent.ClearErrors -> {
                _state.update { it.copy(emailError = null, passwordError = null, generalError = null) }
            }
        }
    }

    private fun performLogin() {
        val currentState = _state.value
        val email = currentState.email.trim()
        val password = currentState.password

        var hasError = false
        if (email.isBlank() || !email.contains("@")) {
            _state.update { it.copy(emailError = "Please enter a valid email address") }
            hasError = true
        }

        if (password.isBlank()) {
            _state.update { it.copy(passwordError = "Please enter your password") }
            hasError = true
        }

        if (hasError) return

        screenModelScope.launch {
            _state.update { it.copy(isLoading = true, generalError = null) }

            loginUseCase(email, password)
                .onSuccess { user ->
                    _state.update { it.copy(isLoading = false) }
                    if (user.isVerified) {
                        _effect.send(LoginSideEffect.NavigateToHome)
                    } else {
                        // Backend indicates account email is not verified; route to OTP
                        _effect.send(LoginSideEffect.NavigateToOtp(email = user.email.ifBlank { email }))
                    }
                }
                .onFailure { error ->
                    val friendlyMsg = error.toUserFriendlyMessage("We couldn't log you in. Please check your credentials and try again.")
                    val isUnverifiedEmail = friendlyMsg.contains("verify your email", ignoreCase = true) ||
                        friendlyMsg.contains("email is not verified", ignoreCase = true) ||
                        friendlyMsg.contains("email not verified", ignoreCase = true)
                    if (isUnverifiedEmail) {
                        _state.update { it.copy(isLoading = false, generalError = null) }
                        _effect.send(LoginSideEffect.NavigateToOtp(email = email.trim()))
                    } else {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                generalError = friendlyMsg
                            )
                        }
                        _effect.send(LoginSideEffect.ShowError(friendlyMsg))
                    }
                }
        }
    }
}
