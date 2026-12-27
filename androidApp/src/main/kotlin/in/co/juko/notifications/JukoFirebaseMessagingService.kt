package `in`.co.juko.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.juko.app.core.network.FcmTokenSyncService
import com.juko.app.core.util.JukoLogger
import `in`.co.juko.MainActivity
import `in`.co.juko.R
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

/**
 * Handles Firebase Cloud Messaging token updates and incoming push notifications.
 */
class JukoFirebaseMessagingService : FirebaseMessagingService() {

    companion object {
        const val CHANNEL_ID = "juko_alerts_channel"
        const val CHANNEL_NAME = "Juko Notifications"
        const val PREFS_NAME = "juko_fcm_prefs"
        const val KEY_FCM_TOKEN = "fcm_device_token"
        private val notificationIdCounter = AtomicInteger(1000)
        private val tokenSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        internal fun nextNotificationId(): Int = notificationIdCounter.getAndIncrement()

        /**
         * Ensures the default high-importance notification channel is created for Android 8.0+.
         */
        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifications for ride updates, bookings, and chat messages"
                    enableLights(true)
                    enableVibration(true)
                }
                val notificationManager = context.getSystemService(NotificationManager::class.java)
                notificationManager?.createNotificationChannel(channel)
            }
        }
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        JukoLogger.d("FCM", "FCM registration token refreshed")

        // Persist token locally
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_FCM_TOKEN, token).apply()

        // Sync rotated token to backend when user is authenticated
        val syncService = GlobalContext.getOrNull()?.getOrNull<FcmTokenSyncService>() ?: return
        tokenSyncScope.launch {
            syncService.syncToken(token)
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        JukoLogger.d("FCM", "Message received from: ${remoteMessage.from}")

        // 1. Extract title and body from notification payload or data payload
        val notifType = (
            remoteMessage.data["type"]
                ?: remoteMessage.data["notification_type"]
                ?: remoteMessage.data["notificationType"]
            )?.trim()?.lowercase()
        val hasExplicitTitle = !remoteMessage.notification?.title.isNullOrBlank() ||
            !remoteMessage.data["title"].isNullOrBlank()
        val (title, body) = com.juko.app.core.navigation.NotificationRouter.resolveDisplayContent(
            data = remoteMessage.data,
            explicitTitle = remoteMessage.notification?.title,
            explicitBody = remoteMessage.notification?.body
        )

        if (body.isNotBlank() || hasExplicitTitle || !notifType.isNullOrBlank()) {
            val notifId = remoteMessage.messageId ?: "fcm_${System.currentTimeMillis()}"
            val enrichedData = buildMap {
                putAll(remoteMessage.data)
                if (hasExplicitTitle || title != "Juko") {
                    putIfAbsent("title", title)
                    put("juko_notif_title", title)
                }
                if (body.isNotBlank()) {
                    putIfAbsent("body", body)
                    put("juko_notif_body", body)
                }
            }
            com.juko.app.core.storage.AndroidPlatformContext.context = applicationContext
            com.juko.app.core.data.NotificationHistoryManager.recordIncoming(
                id = notifId,
                title = title,
                body = body,
                data = enrichedData
            )
            com.juko.app.core.navigation.NotificationRouter.onPushReceived(enrichedData)
            showNotification(notifId, title, body, enrichedData)
        }
    }

    private fun showNotification(notifId: String, title: String, body: String, data: Map<String, String>) {
        createNotificationChannel(this)

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            data.forEach { (key, value) ->
                putExtra(key, value)
            }
            putExtra("juko_notification", "true")
            putExtra("juko_notif_id", notifId)
            if (title.isNotBlank() && title != "Juko") {
                putExtra("juko_notif_title", title)
            }
            if (body.isNotBlank()) {
                putExtra("juko_notif_body", body)
            }
        }

        val notificationId = nextNotificationId()
        val pendingIntent = PendingIntent.getActivity(
            this,
            notificationId,
            intent,
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificationBuilder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(pendingIntent)
            .apply {
                if (body.isNotBlank()) {
                    setStyle(NotificationCompat.BigTextStyle().bigText(body))
                }
            }

        val notificationManager = NotificationManagerCompat.from(this)
        try {
            notificationManager.notify(notificationId, notificationBuilder.build())
        } catch (e: SecurityException) {
            JukoLogger.w("FCM", "POST_NOTIFICATIONS permission not granted: ${e.message}")
        }
    }
}
