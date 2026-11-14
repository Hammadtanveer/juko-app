package com.juko.app.core.storage

/**
 * Storage abstraction for persisting ride, booking, and navigation state
 * across Android process death and activity recreation.
 */
interface RideStateStorage {
    fun saveState(rawJson: String)
    fun loadState(): String?
    fun clear()
}

expect fun createDefaultRideStateStorage(): RideStateStorage
