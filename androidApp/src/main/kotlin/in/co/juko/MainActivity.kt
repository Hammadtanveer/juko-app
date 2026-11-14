package `in`.co.juko

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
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
        com.juko.app.core.data.RideStateManager.restoreFromStorage()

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
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
