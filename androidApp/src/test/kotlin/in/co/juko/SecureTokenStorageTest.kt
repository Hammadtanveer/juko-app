package `in`.co.juko

import android.content.SharedPreferences
import com.juko.app.core.data.AndroidPersistentTokenManager
import java.lang.reflect.Proxy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class SecureTokenStorageTest {
    @Test
    fun keystoreFailureNeverWritesTokensToLegacyPreferences() = runTest {
        var legacyOpened = false
        val manager = AndroidPersistentTokenManager(
            securePreferencesFactory = { throw IllegalStateException("Keystore unavailable") },
            legacyPreferencesFactory = { legacyOpened = true; MemoryPreferences().prefs }
        )
        manager.saveAccessToken("session_access")
        manager.saveRefreshToken("session_refresh")
        assertEquals("session_access", manager.getAccessToken())
        assertEquals("session_refresh", manager.getRefreshToken())
        assertFalse(legacyOpened)
        manager.clear()
        assertNull(manager.getAccessToken())
        assertNull(manager.getRefreshToken())
    }

    @Test
    fun failedEncryptedMigrationPreservesLegacyTokens() = runTest {
        val legacy = MemoryPreferences(mutableMapOf("access_token" to "old_access", "refresh_token" to "old_refresh"))
        val secure = MemoryPreferences(commitSucceeds = false)
        val manager = AndroidPersistentTokenManager({ secure.prefs }, { legacy.prefs })
        assertNull(manager.getAccessToken())
        assertEquals("old_access", legacy.values["access_token"])
        assertEquals("old_refresh", legacy.values["refresh_token"])
        assertTrue(secure.values.isEmpty())
    }

    @Test
    fun migrationPreservesNewerSecureCredentialsAndRemovesLegacyCopies() = runTest {
        val secure = MemoryPreferences(mutableMapOf("access_token" to "new_access"))
        val legacy = MemoryPreferences(mutableMapOf("access_token" to "stale_access", "refresh_token" to "refresh"))
        val manager = AndroidPersistentTokenManager({ secure.prefs }, { legacy.prefs })
        assertEquals("new_access", manager.getAccessToken())
        assertEquals("refresh", manager.getRefreshToken())
        assertTrue(legacy.values.isEmpty())
    }

    @Test
    fun encryptedWriteFailureUsesMemoryRatherThanReturningStaleTokens() = runTest {
        val secure = MemoryPreferences(mutableMapOf("access_token" to "stale"), commitSucceeds = false)
        val legacy = MemoryPreferences()
        val manager = AndroidPersistentTokenManager({ secure.prefs }, { legacy.prefs })
        manager.saveAccessToken("current")
        assertEquals("current", manager.getAccessToken())
        assertTrue(legacy.values.isEmpty())
    }

    @Test
    fun normalRestartLogoutAndNewLoginUseEncryptedStorage() = runTest {
        val secure = MemoryPreferences()
        val legacy = MemoryPreferences()
        fun manager() = AndroidPersistentTokenManager({ secure.prefs }, { legacy.prefs })
        val first = manager()
        first.saveAccessToken("access")
        first.saveRefreshToken("refresh")
        val restarted = manager()
        assertEquals("access", restarted.getAccessToken())
        assertEquals("refresh", restarted.getRefreshToken())
        restarted.clear()
        assertNull(restarted.getAccessToken())
        assertTrue(secure.values.isEmpty())
        restarted.saveAccessToken("next_login")
        assertEquals("next_login", manager().getAccessToken())
    }

    private class MemoryPreferences(
        val values: MutableMap<String, String> = mutableMapOf(),
        val commitSucceeds: Boolean = true
    ) {
        val prefs = Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader, arrayOf(SharedPreferences::class.java)
        ) { _, method, args ->
            when (method.name) {
                "contains" -> values.containsKey(args!![0])
                "getString" -> values[args!![0]] ?: args[1]
                "edit" -> editor()
                else -> error("Unexpected preferences operation: ${method.name}")
            }
        } as SharedPreferences

        private fun editor(): SharedPreferences.Editor {
            var clear = false
            val pending = mutableMapOf<String, String>()
            return Proxy.newProxyInstance(
                SharedPreferences.Editor::class.java.classLoader, arrayOf(SharedPreferences.Editor::class.java)
            ) { proxy, method, args ->
                when (method.name) {
                    "putString" -> { pending[args!![0] as String] = args[1] as String; proxy }
                    "clear" -> { clear = true; proxy }
                    "commit" -> {
                        if (commitSucceeds) {
                            if (clear) values.clear()
                            values.putAll(pending)
                        }
                        commitSucceeds
                    }
                    else -> error("Unexpected editor operation: ${method.name}")
                }
            } as SharedPreferences.Editor
        }
    }
}
