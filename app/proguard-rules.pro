# AURA AI keep rules.

# --- OkHttp / Okio ---
-dontwarn okhttp3.**
-dontwarn okio.**
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*
-keep class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# --- Kotlin coroutines ---
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-keepclassmembernames class kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keepclassmembernames class kotlinx.coroutines.android.AndroidExceptionPreHandler { *; }

# --- Model classes referenced via reflection by JSON parsing are parsed with
#     org.json (no reflection), but keep data class members used by Room. ---
-keep class com.aura.ai.data.db.entity.** { *; }

# --- MediaPipe Tasks ---
-dontwarn com.google.mediapipe.**
-keep class com.google.mediapipe.framework.** { *; }
-keep class com.google.mediapipe.tasks.** { *; }

# --- ML Kit ---
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# --- App entry points ---
-keep public class * extends android.app.Service
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Application
-keep public class * extends android.content.BroadcastReceiver

# Compose keeps (handled by default rules of compose artifacts, extra safety)
-dontwarn androidx.compose.**
