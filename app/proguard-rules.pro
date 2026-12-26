# ==============================================================================
# TRICK A4IF TUBE — R8 Code Obfuscation & Anti-Reverse Rules
# ==============================================================================

-allowaccessmodification
-repackageclasses 'a'
-renamesourcefileattribute SourceFile
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*,RuntimeVisibleAnnotations,RuntimeInvisibleAnnotations

# Strip debug/info/verbose/warn/error android.util.Log calls in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
}

# Preserve Android entry points, services, widgets & viewmodels
-keep public class com.example.MainActivity { *; }
-keep public class com.example.service.BackgroundAudioService { *; }
-keep public class com.example.widget.TubeQuickWidgetProvider { *; }
-keep class com.example.viewmodel.** { *; }
-keep class com.example.data.** { *; }
-keep class com.example.config.** { *; }
-keep class com.example.security.** { *; }
-keep class com.example.util.** { *; }

# Preserve Face Blur & Gender Detection Engine, enums, and tracked regions
-keep class com.example.util.FaceGenderBlurEngine** { *; }
-keep class com.example.model.FaceBlurMode { *; }
-keep class com.example.model.TrackedFaceBlurRegion** { *; }
-keep enum com.example.model.** { *; }

# Preserve WebView JavaScript bridge methods
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Preserve Room database entities, DAOs, and generated implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class com.example.data.**_Impl { *; }

# Preserve Firebase Firestore & Auth DTOs
-keep @androidx.annotation.Keep class * { *; }
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }
-keepclassmembers class com.example.firebase.** {
    public <init>(...);
}

# Preserve AndroidX Media3, DataStore, and Credential Manager / Google Sign-In
-keep class androidx.media3.** { *; }
-keep class androidx.datastore.** { *; }
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn androidx.media3.**
-dontwarn androidx.datastore.**
-dontwarn androidx.credentials.**

# Preserve Kotlin Coroutines & reflection metadata used by Moshi / Retrofit / ML Kit
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class * extends kotlinx.coroutines.internal.CoroutineExceptionHandler {
    public <init>(...);
}
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.common.api.ApiException { *; }

# Preserve TensorFlow Lite & MediaPipe Tasks Vision (required for on-device face & gender blur)
-keep class org.tensorflow.lite.** { *; }
-keep interface org.tensorflow.lite.** { *; }
-keep class com.google.mediapipe.** { *; }
-keep interface com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }
-dontwarn org.tensorflow.lite.**
-dontwarn com.google.mediapipe.**
-dontwarn com.google.protobuf.**

-keep class okhttp3.** { *; }
-keep class okio.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**

# Ignore compile-time annotation processor references (auto-value / javapoet) absent on Android runtime
-dontwarn javax.lang.model.**
-dontwarn com.google.auto.value.processor.**
-dontwarn autovalue.shaded.**
