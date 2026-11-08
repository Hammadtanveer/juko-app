package `in`.co.juko

import android.app.Application
import com.juko.app.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin

class JukoApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        com.juko.app.core.storage.AndroidPlatformContext.context = this
        com.juko.app.core.config.AppConfig.isDebug = BuildConfig.DEBUG
        // shortcut: devtunnel used while server is being set up. Switch to PROD once server is deployed.
        com.juko.app.core.config.AppConfig.environment = com.juko.app.core.config.AppEnvironment.DEV
        com.juko.app.core.data.RideStateManager.restoreFromStorage()

        val koinApp = startKoin {
            if (BuildConfig.DEBUG) {
                androidLogger()
            } else {
                androidLogger(org.koin.core.logger.Level.ERROR)
            }
            androidContext(this@JukoApplication)
            modules(appModule)
        }

        val tokenManager = koinApp.koin.get<com.juko.app.core.data.TokenManager>()
        com.juko.app.core.data.AuthStateManager.initialize(tokenManager)

        // Initialize Firebase push notification channel
        `in`.co.juko.notifications.JukoFirebaseMessagingService.createNotificationChannel(this)

        // Eagerly fetch and cache initial FCM token
        com.google.firebase.messaging.FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val token = task.result
                com.juko.app.core.util.JukoLogger.d("FCM", "Current FCM registration token: $token")
                val prefs = getSharedPreferences(`in`.co.juko.notifications.JukoFirebaseMessagingService.PREFS_NAME, android.content.Context.MODE_PRIVATE)
                prefs.edit().putString(`in`.co.juko.notifications.JukoFirebaseMessagingService.KEY_FCM_TOKEN, token).apply()
            } else {
                com.juko.app.core.util.JukoLogger.w("FCM", "Failed to retrieve initial FCM token: ${task.exception?.message}")
            }
        }
    }
}
