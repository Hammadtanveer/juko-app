package com.juko.app.core.data

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.kCFBooleanTrue
import platform.Foundation.CFBridgingRelease
import platform.Foundation.NSData
import platform.Foundation.NSMutableDictionary
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/**
 * iOS implementation of [TokenManager] backed by Apple Keychain Services (kSecClassGenericPassword).
 * Stores credentials in the Secure Enclave, isolated from unencrypted backups and standard sandbox file reads.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosPersistentTokenManager : TokenManager {

    private var inMemoryAccess: String? = null
    private var inMemoryRefresh: String? = null

    override suspend fun saveAccessToken(token: String) {
        inMemoryAccess = token
        saveToKeychain(KEY_ACCESS_TOKEN, token)
    }

    override suspend fun saveRefreshToken(token: String) {
        inMemoryRefresh = token
        saveToKeychain(KEY_REFRESH_TOKEN, token)
    }

    override suspend fun getAccessToken(): String? {
        return readFromKeychain(KEY_ACCESS_TOKEN) ?: inMemoryAccess
    }

    override suspend fun getRefreshToken(): String? {
        return readFromKeychain(KEY_REFRESH_TOKEN) ?: inMemoryRefresh
    }

    override suspend fun clear() {
        inMemoryAccess = null
        inMemoryRefresh = null
        deleteFromKeychain(KEY_ACCESS_TOKEN)
        deleteFromKeychain(KEY_REFRESH_TOKEN)
    }

    private fun saveToKeychain(key: String, value: String) {
        val data = (value as NSString).dataUsingEncoding(NSUTF8StringEncoding) ?: return

        deleteFromKeychain(key)

        val query = NSMutableDictionary().apply {
            setObject(kSecClassGenericPassword, forKey = kSecClass)
            setObject(SERVICE_NAME, forKey = kSecAttrService)
            setObject(key, forKey = kSecAttrAccount)
            setObject(data, forKey = kSecValueData)
        }

        SecItemAdd(query as CFDictionaryRef, null)
    }

    private fun readFromKeychain(key: String): String? {
        memScoped {
            val query = NSMutableDictionary().apply {
                setObject(kSecClassGenericPassword, forKey = kSecClass)
                setObject(SERVICE_NAME, forKey = kSecAttrService)
                setObject(key, forKey = kSecAttrAccount)
                setObject(kCFBooleanTrue, forKey = kSecReturnData)
                setObject(kSecMatchLimitOne, forKey = kSecMatchLimit)
            }

            val result = alloc<CFTypeRef?>()
            val status = SecItemCopyMatching(query as CFDictionaryRef, result.ptr)
            if (status == errSecSuccess && result.value != null) {
                val data = CFBridgingRelease(result.value) as? NSData
                if (data != null) {
                    return NSString.create(data, NSUTF8StringEncoding) as? String
                }
            }
        }
        return null
    }

    private fun deleteFromKeychain(key: String) {
        val query = NSMutableDictionary().apply {
            setObject(kSecClassGenericPassword, forKey = kSecClass)
            setObject(SERVICE_NAME, forKey = kSecAttrService)
            setObject(key, forKey = kSecAttrAccount)
        }
        SecItemDelete(query as CFDictionaryRef)
    }

    companion object {
        private const val SERVICE_NAME = "com.juko.app.tokens"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
    }
}

actual fun createPersistentTokenManager(): TokenManager = IosPersistentTokenManager()
