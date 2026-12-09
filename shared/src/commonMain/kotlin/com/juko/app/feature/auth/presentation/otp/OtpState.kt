package com.juko.app.feature.auth.presentation.otp

enum class OtpFlow {
    SIGNUP,
    UNVERIFIED_LOGIN,
    PASSWORD_RESET
}

data class OtpState(
    val email: String = "",
    val otp: String = "",
    val flow: OtpFlow = OtpFlow.SIGNUP,
    val resetToken: String? = null,
    val isLoading: Boolean = false,
    val isSendingOtp: Boolean = false,
    val isAutoSending: Boolean = false,
    val resendTimer: Int = 30,
    val canResend: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null
)

sealed interface OtpEvent {
    data class Init(
        val email: String,
        val flow: OtpFlow = OtpFlow.SIGNUP,
        val isAutoResendRequired: Boolean = (flow == OtpFlow.UNVERIFIED_LOGIN)
    ) : OtpEvent
    data class EmailChanged(val value: String) : OtpEvent
    data object SendOtpClicked : OtpEvent
    data class OtpChanged(val value: String) : OtpEvent
    data object Submit : OtpEvent
    data object ResendClicked : OtpEvent
    data object BackClicked : OtpEvent
    data object ClearError : OtpEvent
}

sealed interface OtpSideEffect {
    data class NavigateToNext(val flow: OtpFlow, val resetToken: String? = null) : OtpSideEffect
    data object NavigateBack : OtpSideEffect
    data class ShowError(val message: String) : OtpSideEffect
}
