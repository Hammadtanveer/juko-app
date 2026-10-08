package com.juko.app.core.storage

import com.juko.app.core.model.RecentSearch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import platform.Foundation.NSUserDefaults

private val recentSearchJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
}

actual class RecentSearchStorage actual constructor() {
    actual fun saveSearches(searches: List<RecentSearch>) {
        try {
            val serialized = recentSearchJson.encodeToString(searches)
            NSUserDefaults.standardUserDefaults.setObject(serialized, forKey = KEY_SEARCHES)
        } catch (_: Exception) {}
    }

    actual fun loadSearches(): List<RecentSearch>? {
        val raw = NSUserDefaults.standardUserDefaults.stringForKey(KEY_SEARCHES) ?: return null
        if (raw.isBlank()) return emptyList()
        return try {
            if (raw.trimStart().startsWith("[")) {
                recentSearchJson.decodeFromString<List<RecentSearch>>(raw)
            } else {
                // Backward-compatible fallback for legacy delimiter-separated format
                raw.split(";").filter { it.isNotBlank() }.map { part ->
                    val tokens = part.split("|")
                    RecentSearch(
                        from = tokens.getOrElse(0) { "" },
                        to = tokens.getOrElse(1) { "" },
                        passengers = tokens.getOrElse(2) { "1" }.toIntOrNull() ?: 1,
                        date = tokens.getOrElse(3) { "Today" },
                        timestamp = tokens.getOrElse(4) { "0" }.toLongOrNull() ?: 0L,
                        originLatitude = tokens.getOrNull(5)?.toDoubleOrNull(),
                        originLongitude = tokens.getOrNull(6)?.toDoubleOrNull(),
                        destLatitude = tokens.getOrNull(7)?.toDoubleOrNull(),
                        destLongitude = tokens.getOrNull(8)?.toDoubleOrNull()
                    )
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    actual fun clearSearches() {
        NSUserDefaults.standardUserDefaults.removeObjectForKey(KEY_SEARCHES)
    }

    companion object {
        private const val KEY_SEARCHES = "juko_recent_searches"
    }
}
