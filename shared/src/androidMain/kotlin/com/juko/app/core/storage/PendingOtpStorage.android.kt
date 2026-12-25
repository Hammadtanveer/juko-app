package com.juko.app.core.storage

import android.content.Context

actual class PendingOtpStorage actual constructor() {

    private fun getPrefs() = AndroidPlatformContext.context?.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    actual fun savePendingOtp(email: String, flowName: String) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || flowName.isBlank()) return
        try {
            getPrefs()?.edit()
                ?.putString(KEY_EMAIL, cleanEmail)
                ?.putString(KEY_FLOW, flowName)
                ?.apply()
        } catch (_: Exception) {}
    }

    actual fun loadPendingOtp(): PendingOtpSession? {
        return try {
            val prefs = getPrefs() ?: return null
            val email = prefs.getString(KEY_EMAIL, null)?.trim().orEmpty()
            val flowName = prefs.getString(KEY_FLOW, null)?.trim().orEmpty()
            if (email.isBlank() || flowName.isBlank()) null else PendingOtpSession(email, flowName)
        } catch (_: Exception) {
            null
        }
    }

    actual fun clearPendingOtp() {
        try {
            getPrefs()?.edit()
                ?.remove(KEY_EMAIL)
                ?.remove(KEY_FLOW)
                ?.apply()
        } catch (_: Exception) {}
    }

    companion object {
        private const val PREFS_NAME = "juko_pending_otp_prefs"
        private const val KEY_EMAIL = "pending_otp_email"
        private const val KEY_FLOW = "pending_otp_flow"
    }
}
