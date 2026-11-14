package com.juko.app.core.storage

import platform.Foundation.NSUserDefaults

actual fun createDefaultRideStateStorage(): RideStateStorage = IosRideStateStorage()

class IosRideStateStorage : RideStateStorage {
    override fun saveState(rawJson: String) {
        try {
            NSUserDefaults.standardUserDefaults.setObject(rawJson, forKey = KEY_RIDE_STATE)
        } catch (_: Throwable) {}
    }

    override fun loadState(): String? {
        return try {
            NSUserDefaults.standardUserDefaults.stringForKey(KEY_RIDE_STATE)
        } catch (_: Throwable) {
            null
        }
    }

    override fun clear() {
        try {
            NSUserDefaults.standardUserDefaults.removeObjectForKey(KEY_RIDE_STATE)
        } catch (_: Throwable) {}
    }

    companion object {
        private const val KEY_RIDE_STATE = "juko_ride_state_snapshot"
    }
}
