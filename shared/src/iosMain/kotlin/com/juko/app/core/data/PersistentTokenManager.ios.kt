package com.juko.app.core.data

import platform.Foundation.NSUserDefaults

class IosPersistentTokenManager : TokenManager {

    override suspend fun saveAccessToken(token: String) {
        NSUserDefaults.standardUserDefaults.setObject(token, forKey = KEY_ACCESS_TOKEN)
    }

    override suspend fun saveRefreshToken(token: String) {
        NSUserDefaults.standardUserDefaults.setObject(token, forKey = KEY_REFRESH_TOKEN)
    }

    override suspend fun getAccessToken(): String? {
        return NSUserDefaults.standardUserDefaults.stringForKey(KEY_ACCESS_TOKEN)
    }

    override suspend fun getRefreshToken(): String? {
        return NSUserDefaults.standardUserDefaults.stringForKey(KEY_REFRESH_TOKEN)
    }

    override suspend fun clear() {
        NSUserDefaults.standardUserDefaults.removeObjectForKey(KEY_ACCESS_TOKEN)
        NSUserDefaults.standardUserDefaults.removeObjectForKey(KEY_REFRESH_TOKEN)
    }

    companion object {
        private const val KEY_ACCESS_TOKEN = "juko_access_token"
        private const val KEY_REFRESH_TOKEN = "juko_refresh_token"
    }
}

actual fun createPersistentTokenManager(): TokenManager = IosPersistentTokenManager()
