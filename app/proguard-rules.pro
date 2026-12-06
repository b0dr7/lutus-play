# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.lutusplay.**$$serializer { *; }
-keepclassmembers class app.lutusplay.** {
    *** Companion;
}
-keepclasseswithmembers class app.lutusplay.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**

# Media3
-dontwarn androidx.media3.**

# CloudStream compatibility layer: extension classes are loaded reflectively and must
# not be renamed or stripped.
-keep class com.lagradost.cloudstream3.** { *; }
-keep class * extends com.lagradost.cloudstream3.MainAPI { *; }
-keep class * extends com.lagradost.cloudstream3.plugins.Plugin { *; }

# Generated serializers and reflective access to manifest models.
-keepclassmembers class app.lutusplay.data.addon.** { *; }
