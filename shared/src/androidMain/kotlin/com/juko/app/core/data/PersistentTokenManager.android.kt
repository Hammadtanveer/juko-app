package com.juko.app.core.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.juko.app.core.storage.AndroidPlatformContext

/** Encrypted persistence when available; a storage failure keeps this session in memory only. */
class AndroidPersistentTokenManager(
    private val securePreferencesFactory: () -> SharedPreferences? = {
        AndroidPlatformContext.context?.let { context ->
            val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(
                context, SECURE_PREFS_NAME, key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    },
    private val legacyPreferencesFactory: () -> SharedPreferences? = {
        AndroidPlatformContext.context?.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
    }
) : TokenManager {
    private var inMemoryAccess: String? = null
    private var inMemoryRefresh: String? = null
    private var cachedPrefs: SharedPreferences? = null
    private var storageUnavailable = false
    private var loggedOut = false

    private fun getPrefs(): SharedPreferences? {
        if (storageUnavailable) return null
        cachedPrefs?.let { return it }
        return try {
            val secure = securePreferencesFactory() ?: return null
            val legacy = legacyPreferencesFactory()
            val access = legacy?.getString(KEY_ACCESS_TOKEN, null)
            val refresh = legacy?.getString(KEY_REFRESH_TOKEN, null)
            if (access != null || refresh != null) {
                val editor = secure.edit()
                // A failed legacy cleanup must never overwrite newer encrypted credentials.
                if (access != null && !secure.contains(KEY_ACCESS_TOKEN)) editor.putString(KEY_ACCESS_TOKEN, access)
                if (refresh != null && !secure.contains(KEY_REFRESH_TOKEN)) editor.putString(KEY_REFRESH_TOKEN, refresh)
                check(editor.commit()) { "Unable to migrate credentials securely" }
                check(legacy.edit().clear().commit()) { "Unable to clear legacy credentials" }
            }
            cachedPrefs = secure
            secure
        } catch (_: Exception) {
            storageUnavailable = true
            null
        }
    }

    private fun persist(key: String, value: String) {
        val prefs = getPrefs() ?: return
        try {
            if (!prefs.edit().putString(key, value).commit()) {
                storageUnavailable = true
                cachedPrefs = null
            }
        } catch (_: Exception) {
            storageUnavailable = true
            cachedPrefs = null
        }
    }

    override suspend fun saveAccessToken(token: String) {
        if (loggedOut) {
            storageUnavailable = false
            loggedOut = false
        }
        inMemoryAccess = token
        persist(KEY_ACCESS_TOKEN, token)
    }

    override suspend fun saveRefreshToken(token: String) {
        inMemoryRefresh = token
        persist(KEY_REFRESH_TOKEN, token)
    }

    private fun read(key: String, memory: String?): String? {
        return try {
            getPrefs()?.getString(key, null) ?: memory
        } catch (_: Exception) {
            storageUnavailable = true
            cachedPrefs = null
            memory
        }
    }

    override suspend fun getAccessToken(): String? = read(KEY_ACCESS_TOKEN, inMemoryAccess)
    override suspend fun getRefreshToken(): String? = read(KEY_REFRESH_TOKEN, inMemoryRefresh)

    override suspend fun clear() {
        inMemoryAccess = null
        inMemoryRefresh = null
        try { getPrefs()?.edit()?.clear()?.commit() } catch (_: Exception) {}
        try { legacyPreferencesFactory()?.edit()?.clear()?.commit() } catch (_: Exception) {}
        // Clear the encrypted file even when Keystore cannot open it; never use it for plaintext writes.
        try {
            AndroidPlatformContext.context?.getSharedPreferences(SECURE_PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()?.clear()?.commit()
        } catch (_: Exception) {}
        cachedPrefs = null
        // Do not reload old disk credentials after logout if clearing the file failed.
        storageUnavailable = true
        loggedOut = true
    }

    companion object {
        private const val SECURE_PREFS_NAME = "juko_encrypted_auth_tokens"
        private const val LEGACY_PREFS_NAME = "juko_secure_tokens"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
    }
}

actual fun createPersistentTokenManager(): TokenManager = AndroidPersistentTokenManager()
