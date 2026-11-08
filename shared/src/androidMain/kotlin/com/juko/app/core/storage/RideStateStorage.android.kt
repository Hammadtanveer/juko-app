package com.juko.app.core.storage

import android.content.Context
import android.content.SharedPreferences

actual fun createDefaultRideStateStorage(): RideStateStorage = AndroidRideStateStorage()

class AndroidRideStateStorage : RideStateStorage {
    private fun getPrefs(): SharedPreferences? {
        return AndroidPlatformContext.context?.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )
    }

    override fun saveState(rawJson: String) {
        try {
            getPrefs()?.edit()?.putString(KEY_RIDE_STATE, rawJson)?.apply()
        } catch (_: Throwable) {}
    }

    override fun loadState(): String? {
        return try {
            getPrefs()?.getString(KEY_RIDE_STATE, null)
        } catch (_: Throwable) {
            null
        }
    }

    override fun clear() {
        try {
            getPrefs()?.edit()?.remove(KEY_RIDE_STATE)?.apply()
        } catch (_: Throwable) {}
    }

    companion object {
        private const val PREFS_NAME = "juko_ride_state_cache"
        private const val KEY_RIDE_STATE = "ride_state_snapshot"
    }
}
