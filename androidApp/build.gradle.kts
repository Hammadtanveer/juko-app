import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties
import java.io.FileInputStream

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.googleServices)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)

    // Koin for dependency injection
    implementation(libs.koin.android)
    implementation(libs.koin.core)

    // Firebase Cloud Messaging
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

android {
    namespace = "in.co.juko"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    val localProps = Properties()
    val localFile = rootProject.file("local.properties")
    if (localFile.exists()) {
        localProps.load(FileInputStream(localFile))
    }
    val googlePlacesApiKeyProp = localProps.getProperty("GOOGLE_PLACES_API_KEY")?.takeIf { it.isNotBlank() }
    val hasGooglePlacesApiKey = googlePlacesApiKeyProp != null
    val googlePlacesApiKey = if (googlePlacesApiKeyProp != null) {
        googlePlacesApiKeyProp
    } else {
        logger.warn("WARNING: 'GOOGLE_PLACES_API_KEY' is missing or blank in local.properties. Location autocomplete and place resolution will be unavailable.")
        "YOUR_GOOGLE_PLACES_API_KEY_HERE"
    }

    tasks.matching { it.name == "preReleaseBuild" }.configureEach {
        doFirst {
            if (!hasGooglePlacesApiKey) {
                throw GradleException("Missing GOOGLE_PLACES_API_KEY in local.properties. A valid key is required for release builds.")
            }
        }
    }

    defaultConfig {
        applicationId = "in.co.juko"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"

        buildConfigField("String", "GOOGLE_PLACES_API_KEY", "\"$googlePlacesApiKey\"")
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        debug {
            buildConfigField("String", "APP_ENVIRONMENT", "\"DEV\"")
        }
        release {
            buildConfigField("String", "APP_ENVIRONMENT", "\"PROD\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}
