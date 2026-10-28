package com.example.juko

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
    }
}
