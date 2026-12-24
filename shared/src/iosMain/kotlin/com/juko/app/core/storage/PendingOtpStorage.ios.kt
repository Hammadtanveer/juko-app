package com.juko.app.core.storage

import platform.Foundation.NSUserDefaults

actual class PendingOtpStorage actual constructor() {

    actual fun savePendingOtp(email: String, flowName: String) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || flowName.isBlank()) return
        try {
            val defaults = NSUserDefaults.standardUserDefaults
            defaults.setObject(cleanEmail, forKey = KEY_EMAIL)
            defaults.setObject(flowName, forKey = KEY_FLOW)
        } catch (_: Exception) {}
    }

    actual fun loadPendingOtp(): PendingOtpSession? {
        return try {
            val defaults = NSUserDefaults.standardUserDefaults
            val email = defaults.stringForKey(KEY_EMAIL)?.trim().orEmpty()
            val flowName = defaults.stringForKey(KEY_FLOW)?.trim().orEmpty()
            if (email.isBlank() || flowName.isBlank()) null else PendingOtpSession(email, flowName)
        } catch (_: Exception) {
            null
        }
    }

    actual fun clearPendingOtp() {
        try {
            val defaults = NSUserDefaults.standardUserDefaults
            defaults.removeObjectForKey(KEY_EMAIL)
            defaults.removeObjectForKey(KEY_FLOW)
        } catch (_: Exception) {}
    }

    companion object {
        private const val KEY_EMAIL = "juko_pending_otp_email"
        private const val KEY_FLOW = "juko_pending_otp_flow"
    }
}
