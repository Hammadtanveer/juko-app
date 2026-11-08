package `in`.co.juko

import com.juko.app.core.config.AppConfig
import com.juko.app.core.config.AppEnvironment
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BuildEnvironmentTest {
    private val originalEnvironment = AppConfig.environment
    private val originalOverride = AppConfig.customBaseUrl
    private val originalDebug = AppConfig.isDebug

    @After
    fun restoreConfiguration() {
        AppConfig.environment = originalEnvironment
        AppConfig.customBaseUrl = originalOverride
        AppConfig.isDebug = originalDebug
    }

    @Test
    fun startupSelectsTheExpectedBackendForThisBuildVariant() {
        // Seed different values so the test also checks actual startup initialization.
        AppConfig.environment = AppEnvironment.STAGING
        AppConfig.isDebug = !BuildConfig.DEBUG

        configureAppForBuild()

        val expectedEnvironment = if (BuildConfig.DEBUG) AppEnvironment.DEV else AppEnvironment.PROD
        val expectedUrl = if (BuildConfig.DEBUG) {
            "https://j6w0b5nf-8000.inc1.devtunnels.ms"
        } else {
            "https://api.juko.app"
        }
        assertEquals(expectedEnvironment, AppConfig.environment)
        assertEquals(expectedUrl, AppConfig.baseUrl)
        assertEquals(BuildConfig.DEBUG, AppConfig.isDebug)
    }

    @Test
    fun startupDiscardsAnOldServerOverride() {
        AppConfig.setServerUrl("http://10.0.2.2:8000")

        configureAppForBuild()

        assertNull(AppConfig.customBaseUrl)
        assertEquals(
            if (BuildConfig.DEBUG) AppEnvironment.DEV.defaultBaseUrl else AppEnvironment.PROD.defaultBaseUrl,
            AppConfig.baseUrl
        )
    }
}
