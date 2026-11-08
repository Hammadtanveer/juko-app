# ==============================================================================
# Juko Android ProGuard & R8 Configuration
# ==============================================================================

# Preserve line numbers and source file names for readable stack traces in crash logs
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve standard annotations and inner class attributes
-keepattributes *Annotation*, InnerClasses, EnclosingMethod, Signature, Exceptions

# ------------------------------------------------------------------------------
# Kotlinx Serialization
# ------------------------------------------------------------------------------
-dontnote kotlinx.serialization.SerializationKt

# Keep serializer companion objects and serializer instances
-keepclassmembers class * {
    *** Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class * implements kotlinx.serialization.KSerializer {
    public static *** INSTANCE;
}
-keepclassmembers @kotlinx.serialization.Serializable class * {
    static ** Companion;
}
-keepclassmembers class **$Companion {
    public kotlinx.serialization.KSerializer serializer(...);
}

# Preserve all @Serializable models and DTOs
-keep @kotlinx.serialization.Serializable class * { *; }
-keepclassmembers @kotlinx.serialization.Serializable class * {
    <fields>;
}

# ------------------------------------------------------------------------------
# Juko Core Data, DTOs & Domain Models
# ------------------------------------------------------------------------------
-keep class com.juko.app.core.network.dto.** { *; }
-keep class com.juko.app.core.model.** { *; }
-keep class com.juko.app.core.location.** { *; }
-keep class com.juko.app.core.data.** { *; }
-keep class com.juko.app.feature.profile.domain.** { *; }

# ------------------------------------------------------------------------------
# Ktor HTTP Client & Coroutines
# ------------------------------------------------------------------------------
-keep class io.ktor.** { *; }
-dontwarn io.ktor.**
-keep class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# ------------------------------------------------------------------------------
# Voyager Navigation
# ------------------------------------------------------------------------------
-keep class * extends cafe.adriel.voyager.core.screen.Screen { *; }
-keep class * implements cafe.adriel.voyager.core.screen.Screen { *; }
-keep class cafe.adriel.voyager.** { *; }
-dontwarn cafe.adriel.voyager.**

# ------------------------------------------------------------------------------
# Jetpack Compose & Compose Multiplatform
# ------------------------------------------------------------------------------
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**
-keep class org.jetbrains.compose.** { *; }
-dontwarn org.jetbrains.compose.**
-keep class androidx.lifecycle.** { *; }
-dontwarn androidx.lifecycle.**

# ------------------------------------------------------------------------------
# Security & Crypto (EncryptedSharedPreferences & Tink)
# ------------------------------------------------------------------------------
-keep class androidx.security.crypto.** { *; }
-dontwarn androidx.security.crypto.**
-dontwarn com.google.crypto.tink.**
-dontwarn com.google.errorprone.annotations.**

-keep class in.co.juko.** { *; }
