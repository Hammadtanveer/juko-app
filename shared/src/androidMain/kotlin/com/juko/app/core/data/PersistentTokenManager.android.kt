package com.juko.app.core.data

import android.content.Context
import android.content.SharedPreferences
import com.juko.app.core.storage.AndroidPlatformContext

class AndroidPersistentTokenManager : TokenManager {

    private var fallbackAccess: String? = null
    private var fallbackRefresh: String? = null

    private fun getPrefs(): SharedPreferences? {
        return AndroidPlatformContext.context?.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )
    }

    override suspend fun saveAccessToken(token: String) {
        val prefs = getPrefs()
        if (prefs != null) {
            prefs.edit().putString(KEY_ACCESS_TOKEN, token).apply()
        } else {
            fallbackAccess = token
        }
    }

    override suspend fun saveRefreshToken(token: String) {
        val prefs = getPrefs()
        if (prefs != null) {
            prefs.edit().putString(KEY_REFRESH_TOKEN, token).apply()
        } else {
            fallbackRefresh = token
        }
    }

    override suspend fun getAccessToken(): String? {
        val prefs = getPrefs()
        return if (prefs != null) {
            prefs.getString(KEY_ACCESS_TOKEN, null)
        } else {
            fallbackAccess
        }
    }

    override suspend fun getRefreshToken(): String? {
        val prefs = getPrefs()
        return if (prefs != null) {
            prefs.getString(KEY_REFRESH_TOKEN, null)
        } else {
            fallbackRefresh
        }
    }

    override suspend fun clear() {
        val prefs = getPrefs()
        if (prefs != null) {
            prefs.edit().remove(KEY_ACCESS_TOKEN).remove(KEY_REFRESH_TOKEN).apply()
        }
        fallbackAccess = null
        fallbackRefresh = null
    }

    companion object {
        private const val PREFS_NAME = "juko_secure_tokens"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
    }
}

actual fun createPersistentTokenManager(): TokenManager = AndroidPersistentTokenManager()
