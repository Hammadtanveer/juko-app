package `in`.co.juko

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.juko.app.core.navigation.NotificationRouter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Inject Google Places API Key from BuildConfig / local.properties
        com.juko.app.core.config.AppConfig.googlePlacesApiKey = BuildConfig.GOOGLE_PLACES_API_KEY
        if (!com.juko.app.core.config.AppConfig.isGooglePlacesConfigured) {
            com.juko.app.core.util.JukoLogger.w("AppInit", "Google Places API key is not configured. Place search will use local recent history only.")
        }
        com.juko.app.core.storage.AndroidPlatformContext.context = applicationContext
        com.juko.app.core.data.RecentSearchesManager.loadInitialSearches()
        com.juko.app.core.data.NotificationHistoryManager.loadInitial()
        com.juko.app.core.data.RideStateManager.restoreFromStorage()

        handleNotificationIntent(intent)

        // Request runtime notification permission on Android 13+ (API 33+)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

        setContent {
            App()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            if (NotificationRouter.handleUri(intent.data.toString())) {
                return
            }
        }
        val extras = intent?.extras ?: return
        val payload = buildMap {
            for (key in extras.keySet()) {
                @Suppress("DEPRECATION")
                extras.get(key)?.toString()?.let { put(key, it) }
            }
        }
        val notifId = payload["juko_notif_id"] ?: payload["google.message_id"]
        val rawTitle = payload["juko_notif_title"] ?: payload["title"]
        val rawBody = payload["juko_notif_body"] ?: payload["body"] ?: payload["message"]
        val (resolvedTitle, resolvedBody) = NotificationRouter.resolveDisplayContent(
            data = payload,
            explicitTitle = rawTitle,
            explicitBody = rawBody
        )
        val enrichedPayload = buildMap {
            putAll(payload)
            if (!rawTitle.isNullOrBlank() || resolvedTitle != "Juko") {
                putIfAbsent("title", resolvedTitle)
                putIfAbsent("juko_notif_title", resolvedTitle)
            }
            if (resolvedBody.isNotBlank()) {
                putIfAbsent("body", resolvedBody)
                putIfAbsent("juko_notif_body", resolvedBody)
            }
        }
        if (notifId != null || rawTitle != null || rawBody != null) {
            com.juko.app.core.data.NotificationHistoryManager.recordIncoming(
                id = notifId,
                title = resolvedTitle,
                body = resolvedBody,
                data = enrichedPayload,
                markRead = true
            )
        }
        val routingPayload = notifId?.let { id ->
            com.juko.app.core.data.NotificationHistoryManager.notifications.value
                .find { it.id == id }
                ?.payload
        } ?: enrichedPayload
        NotificationRouter.handlePayload(routingPayload)
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
