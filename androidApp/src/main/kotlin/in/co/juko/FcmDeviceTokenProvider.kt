package `in`.co.juko

import android.content.Context
import com.google.firebase.messaging.FirebaseMessaging
import com.juko.app.core.util.JukoLogger
import `in`.co.juko.notifications.JukoFirebaseMessagingService
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Uses the existing FCM cache; initial token acquisition must not block login indefinitely. */
internal class FcmDeviceTokenProvider(
    private val readCachedToken: () -> String?,
    private val fetchToken: suspend () -> String?,
    private val cacheToken: (String) -> Unit
) {
    constructor(context: Context) : this(
        readCachedToken = {
            context.getSharedPreferences(JukoFirebaseMessagingService.PREFS_NAME, Context.MODE_PRIVATE)
                .getString(JukoFirebaseMessagingService.KEY_FCM_TOKEN, null)
        },
        fetchToken = {
            suspendCancellableCoroutine { continuation ->
                FirebaseMessaging.getInstance().token
                    .addOnSuccessListener { token ->
                        if (continuation.isActive) continuation.resume(token)
                    }
                    .addOnFailureListener { error ->
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }
                    .addOnCanceledListener {
                        if (continuation.isActive) continuation.resume(null)
                    }
            }
        },
        cacheToken = { token ->
            context.getSharedPreferences(JukoFirebaseMessagingService.PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(JukoFirebaseMessagingService.KEY_FCM_TOKEN, token).apply()
        }
    )

    suspend fun getToken(): String? {
        val cached = try { readCachedToken()?.takeIf { it.isNotBlank() } } catch (_: Exception) { null }
        if (cached != null) return cached
        return try {
            val token = withTimeoutOrNull(5_000) { fetchToken() }?.takeIf { it.isNotBlank() }
            if (token != null) {
                try { cacheToken(token) } catch (_: Exception) { /* Still send the acquired token. */ }
            }
            token
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            JukoLogger.w("FCM", "Token unavailable; login will proceed without device registration")
            null
        }
    }
}
