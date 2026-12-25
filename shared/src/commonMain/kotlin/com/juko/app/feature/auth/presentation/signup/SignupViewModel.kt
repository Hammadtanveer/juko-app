package com.juko.app.feature.auth.presentation.signup

import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import com.juko.app.core.util.toUserFriendlyMessage
import com.juko.app.feature.auth.domain.usecase.SignupUseCase
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SignupViewModel(
    private val signupUseCase: SignupUseCase
) : ScreenModel {

    private val _state = MutableStateFlow(SignupState())
    val state = _state.asStateFlow()

    private val _effect = Channel<SignupSideEffect>()
    val effect = _effect.receiveAsFlow()

    fun onEvent(event: SignupEvent) {
        when (event) {
            is SignupEvent.ProfilePhotoSelected -> _state.update { 
                it.copy(
                    profilePhotoUri = event.uri,
                    profileImageData = event.imageData,
                    profilePhotoError = null,
                    generalError = null
                ) 
            }
            is SignupEvent.ProfilePhotoError -> {
                _state.update {
                    it.copy(
                        profilePhotoError = event.message
                    )
                }
                screenModelScope.launch {
                    _effect.send(SignupSideEffect.ShowError(event.message))
                }
            }
            is SignupEvent.NameChanged -> _state.update { it.copy(fullName = event.value, nameError = null, generalError = null) }
            is SignupEvent.EmailChanged -> _state.update { it.copy(email = event.value, emailError = null, generalError = null) }
            is SignupEvent.PhoneChanged -> {
                val digits = event.value.filter { char -> char.isDigit() }.take(10)
                val error = if (digits.length in 1..9) "Phone number must be 10 digits" else null
                _state.update { it.copy(phone = digits, phoneError = error, generalError = null) }
            }
            is SignupEvent.PasswordChanged -> _state.update { it.copy(password = event.value.take(16), passwordError = null, generalError = null) }
            is SignupEvent.ConfirmPasswordChanged -> _state.update { it.copy(confirmPassword = event.value.take(16), confirmPasswordError = null, generalError = null) }
            is SignupEvent.Submit -> performSignup()
            is SignupEvent.LoginClicked -> {
                screenModelScope.launch { _effect.send(SignupSideEffect.NavigateToLogin) }
            }
            is SignupEvent.ClearErrors -> {
                _state.update { 
                    it.copy(
                        nameError = null, 
                        emailError = null, 
                        phoneError = null, 
                        passwordError = null, 
                        confirmPasswordError = null,
                        generalError = null
                    ) 
                }
            }
        }
    }

    private fun performSignup() {
        val currentState = _state.value

        var hasError = false

        if (currentState.fullName.trim().isBlank()) {
            _state.update { it.copy(nameError = "Please enter your full name") }
            hasError = true
        }

        if (currentState.email.trim().isBlank() || !currentState.email.contains("@")) {
            _state.update { it.copy(emailError = "Please enter a valid email address") }
            hasError = true
        }

        if (currentState.phone.filter { it.isDigit() }.length < 10) {
            _state.update { it.copy(phoneError = "Please enter a valid 10-digit mobile number") }
            hasError = true
        }

        if (currentState.password.length < 8) {
            _state.update { it.copy(passwordError = "Password must be at least 8 characters") }
            hasError = true
        }

        if (currentState.password != currentState.confirmPassword) {
            _state.update { it.copy(confirmPasswordError = "Passwords do not match") }
            hasError = true
        }

        if (hasError) return

        val name = currentState.fullName.trim()
        val email = currentState.email.trim()
        val phone = currentState.phone.filter { it.isDigit() }
        val password = currentState.password
        val confirmPassword = currentState.confirmPassword
        val profileImage = currentState.profileImageData

        screenModelScope.launch {
            _state.update { it.copy(isLoading = true, generalError = null) }

            signupUseCase(
                name = name,
                email = email,
                phone = phone,
                password = password,
                confirmPassword = confirmPassword,
                profileImage = profileImage
            ).onSuccess { user ->
                _state.update { it.copy(isLoading = false) }
                _effect.send(SignupSideEffect.NavigateToOtp(email = email))
            }.onFailure { error ->
                val friendlyMsg = error.toUserFriendlyMessage("We couldn't create your account. Please try again.")
                _state.update { 
                    it.copy(
                        isLoading = false, 
                        generalError = friendlyMsg
                    ) 
                }
                _effect.send(SignupSideEffect.ShowError(friendlyMsg))
            }
        }
    }
}
