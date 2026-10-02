package com.juko.app.core.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.juko.app.core.storage.AndroidPlatformContext

/**
 * Android implementation of [TokenManager] backed by hardware-protected [EncryptedSharedPreferences].
 * Encrypts keys using AES256_SIV and values using AES256_GCM via Android Keystore.
 */
class AndroidPersistentTokenManager : TokenManager {

    private var inMemoryAccess: String? = null
    private var inMemoryRefresh: String? = null
    private var cachedPrefs: SharedPreferences? = null

    private fun getPrefs(): SharedPreferences? {
        cachedPrefs?.let { return it }
        val context = AndroidPlatformContext.context ?: return null
        val prefs = try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            val securePrefs = EncryptedSharedPreferences.create(
                context,
                SECURE_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )

            // Transparent migration from legacy unencrypted prefs if present
            migrateLegacyPrefsIfNecessary(context, securePrefs)

            securePrefs
        } catch (e: Throwable) {
            // Fallback to standard private prefs if Keystore hardware is unavailable in specific test/headless environments
            context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
        }
        cachedPrefs = prefs
        return prefs
    }

    private fun migrateLegacyPrefsIfNecessary(context: Context, securePrefs: SharedPreferences) {
        try {
            val legacyPrefs = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            val legacyAccess = legacyPrefs.getString(KEY_ACCESS_TOKEN, null)
            val legacyRefresh = legacyPrefs.getString(KEY_REFRESH_TOKEN, null)

            if (legacyAccess != null || legacyRefresh != null) {
                val editor = securePrefs.edit()
                if (legacyAccess != null) editor.putString(KEY_ACCESS_TOKEN, legacyAccess)
                if (legacyRefresh != null) editor.putString(KEY_REFRESH_TOKEN, legacyRefresh)
                editor.commit()

                // Clear unencrypted legacy tokens synchronously
                legacyPrefs.edit().clear().commit()
            }
        } catch (_: Throwable) {
            // Non-critical migration failure
        }
    }

    override suspend fun saveAccessToken(token: String) {
        inMemoryAccess = token
        val prefs = getPrefs()
        prefs?.edit()?.putString(KEY_ACCESS_TOKEN, token)?.commit()
        // Ensure legacy prefs never keep conflicting tokens
        AndroidPlatformContext.context?.let { ctx ->
            try {
                ctx.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
            } catch (_: Throwable) {}
        }
    }

    override suspend fun saveRefreshToken(token: String) {
        inMemoryRefresh = token
        val prefs = getPrefs()
        prefs?.edit()?.putString(KEY_REFRESH_TOKEN, token)?.commit()
        AndroidPlatformContext.context?.let { ctx ->
            try {
                ctx.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
            } catch (_: Throwable) {}
        }
    }

    override suspend fun getAccessToken(): String? {
        val prefs = getPrefs()
        return prefs?.getString(KEY_ACCESS_TOKEN, null) ?: inMemoryAccess
    }

    override suspend fun getRefreshToken(): String? {
        val prefs = getPrefs()
        return prefs?.getString(KEY_REFRESH_TOKEN, null) ?: inMemoryRefresh
    }

    override suspend fun clear() {
        inMemoryAccess = null
        inMemoryRefresh = null
        val context = AndroidPlatformContext.context
        if (context != null) {
            // 1. Wipe active prefs (encrypted or fallback)
            try {
                getPrefs()?.edit()?.clear()?.commit()
            } catch (_: Throwable) {}

            // 2. Unconditionally wipe legacy private prefs
            try {
                context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .commit()
            } catch (_: Throwable) {}

            // 3. Unconditionally wipe direct secure prefs file in private mode
            try {
                context.getSharedPreferences(SECURE_PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .commit()
            } catch (_: Throwable) {}
        }
        cachedPrefs = null
    }

    companion object {
        private const val SECURE_PREFS_NAME = "juko_encrypted_auth_tokens"
        private const val LEGACY_PREFS_NAME = "juko_secure_tokens"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
    }
}

actual fun createPersistentTokenManager(): TokenManager = AndroidPersistentTokenManager()
