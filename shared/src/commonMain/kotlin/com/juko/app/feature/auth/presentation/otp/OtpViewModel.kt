package com.juko.app.feature.auth.presentation.otp

import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import com.juko.app.core.network.dto.OtpPurpose
import com.juko.app.core.util.toUserFriendlyMessage
import com.juko.app.feature.auth.domain.usecase.SendOtpUseCase
import com.juko.app.feature.auth.domain.usecase.VerifyOtpUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

class OtpViewModel(
    private val sendOtpUseCase: SendOtpUseCase,
    private val verifyOtpUseCase: VerifyOtpUseCase
) : ScreenModel {

    private val _state = MutableStateFlow(OtpState())
    val state = _state.asStateFlow()

    private val _effect = Channel<OtpSideEffect>()
    val effect = _effect.receiveAsFlow()

    private var timerJob: Job? = null
    private var hasAutoSentOtp = false

    fun onEvent(event: OtpEvent) {
        when (event) {
            is OtpEvent.Init -> {
                _state.update {
                    it.copy(
                        email = event.email,
                        flow = event.flow,
                        error = null,
                        successMessage = null
                    )
                }
                if (event.isAutoResendRequired && !hasAutoSentOtp) {
                    hasAutoSentOtp = true
                    performSendOtp(isAutomatic = true)
                } else if (!hasAutoSentOtp) {
                    startResendTimer()
                }
            }
            is OtpEvent.EmailChanged -> {
                _state.update { it.copy(email = event.value, error = null) }
            }
            is OtpEvent.SendOtpClicked -> performSendOtp(isAutomatic = false)
            is OtpEvent.OtpChanged -> {
                if (event.value.length <= 4) {
                    _state.update { it.copy(otp = event.value, error = null, successMessage = null) }
                    if (event.value.length == 4) performVerify()
                }
            }
            is OtpEvent.Submit -> performVerify()
            is OtpEvent.ResendClicked -> {
                if (_state.value.canResend && !_state.value.isSendingOtp && !_state.value.isAutoSending) {
                    performSendOtp(isAutomatic = false)
                }
            }
            is OtpEvent.BackClicked -> {
                screenModelScope.launch { _effect.send(OtpSideEffect.NavigateBack) }
            }
            is OtpEvent.ClearError -> {
                _state.update { it.copy(error = null) }
            }
        }
    }

    private fun performSendOtp(isAutomatic: Boolean = false) {
        if (_state.value.isSendingOtp || _state.value.isAutoSending) return

        val email = _state.value.email.trim()
        if (email.isBlank()) {
            _state.update { it.copy(error = "Please enter your email address") }
            return
        }

        val purpose = when (_state.value.flow) {
            OtpFlow.SIGNUP -> OtpPurpose.REGISTER
            OtpFlow.UNVERIFIED_LOGIN -> OtpPurpose.EMAIL_VERIFICATION
            OtpFlow.PASSWORD_RESET -> OtpPurpose.FORGOT_PASSWORD
        }

        screenModelScope.launch {
            _state.update {
                it.copy(
                    isSendingOtp = !isAutomatic,
                    isAutoSending = isAutomatic,
                    canResend = false,
                    error = null,
                    successMessage = null
                )
            }
            sendOtpUseCase(email = email, purpose = purpose, type = 1)
                .onSuccess {
                    _state.update {
                        it.copy(
                            isSendingOtp = false,
                            isAutoSending = false,
                            error = null,
                            otp = if (!isAutomatic) "" else it.otp,
                            successMessage = if (isAutomatic)
                                "A fresh verification code has been sent to your email."
                            else
                                "A new verification code has been sent to your email."
                        )
                    }
                    startResendTimer()
                }
                .onFailure { error ->
                    val friendly = error.toUserFriendlyMessage("We couldn't send the verification code. Please try again.")
                    _state.update {
                        it.copy(
                            isSendingOtp = false,
                            isAutoSending = false,
                            canResend = true,
                            error = friendly
                        )
                    }
                    _effect.send(OtpSideEffect.ShowError(friendly))
                }
        }
    }

    private fun startResendTimer() {
        timerJob?.cancel()
        _state.update { it.copy(resendTimer = 30, canResend = false) }
        timerJob = screenModelScope.launch {
            while (_state.value.resendTimer > 0) {
                delay(1.seconds)
                _state.update { it.copy(resendTimer = it.resendTimer - 1) }
            }
            _state.update { it.copy(canResend = true) }
        }
    }

    private fun performVerify() {
        if (_state.value.isLoading) return

        val currentState = _state.value
        val email = currentState.email.trim()
        val otp = currentState.otp.trim()

        if (otp.length < 4) {
            _state.update { it.copy(error = "Please enter the 4-digit verification code") }
            return
        }

        val purpose = when (currentState.flow) {
            OtpFlow.SIGNUP -> OtpPurpose.REGISTER
            OtpFlow.UNVERIFIED_LOGIN -> OtpPurpose.EMAIL_VERIFICATION
            OtpFlow.PASSWORD_RESET -> OtpPurpose.FORGOT_PASSWORD
        }

        screenModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, successMessage = null) }

            verifyOtpUseCase(email = email, otp = otp, purpose = purpose)
                .onSuccess { user ->
                    if (currentState.flow == OtpFlow.PASSWORD_RESET && user.resetToken.isNullOrBlank()) {
                        val friendly = "Reset session could not be verified. Please request a new code."
                        _state.update {
                            it.copy(
                                isLoading = false,
                                error = friendly,
                                canResend = true
                            )
                        }
                        _effect.send(OtpSideEffect.ShowError(friendly))
                    } else {
                        _state.update { it.copy(isLoading = false, resetToken = user.resetToken) }
                        _effect.send(OtpSideEffect.NavigateToNext(currentState.flow, user.resetToken))
                    }
                }
                .onFailure { error ->
                    val isNoActiveOtp = error.message?.contains("No active OTP", ignoreCase = true) == true
                    val friendly = if (isNoActiveOtp) {
                        "Your verification code has expired. Please request a new one."
                    } else {
                        error.toUserFriendlyMessage("The code you entered is incorrect or has expired. Please try again.")
                    }
                    _state.update {
                        it.copy(
                            isLoading = false,
                            error = friendly,
                            canResend = if (isNoActiveOtp) true else it.canResend
                        )
                    }
                    _effect.send(OtpSideEffect.ShowError(friendly))
                }
        }
    }
}
