package `in`.co.juko

import com.juko.app.core.config.AppConfig
import com.juko.app.core.config.AppEnvironment

/** Applies the build's backend configuration before creating networking dependencies. */
internal fun configureAppForBuild() {
    val environment = AppEnvironment.valueOf(BuildConfig.APP_ENVIRONMENT)
    check(BuildConfig.DEBUG || environment == AppEnvironment.PROD) {
        "Release builds must use the production environment"
    }

    AppConfig.isDebug = BuildConfig.DEBUG
    AppConfig.customBaseUrl = null
    AppConfig.environment = environment
}
