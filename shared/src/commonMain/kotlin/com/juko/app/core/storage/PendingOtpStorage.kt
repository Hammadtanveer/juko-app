package com.juko.app.core.storage

/**
 * Lightweight persisted snapshot of an in-progress email verification OTP session
 * so minimizing the app (e.g. to check Gmail) or process death restores the OTP screen.
 */
data class PendingOtpSession(
    val email: String,
    val flowName: String
)

expect class PendingOtpStorage() {
    fun savePendingOtp(email: String, flowName: String)
    fun loadPendingOtp(): PendingOtpSession?
    fun clearPendingOtp()
}
