# SceneLine Release R8 / ProGuard Rules (A7)

# Preserve clean stack traces while hiding local source filenames
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve WebView @JavascriptInterface callbacks for A3 official YouTube IFrame Player API
-keepattributes *Annotation*
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class com.example.core.media.YouTubeScenePlayer$YouTubeJsBridge {
    public *;
}

# Preserve kotlinx.serialization Navigation routes and seed catalog DTOs
-keepattributes Signature,InnerClasses,EnclosingMethod
-keep,includedescriptorclasses class com.example.feature.navigation.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.data.catalog.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.data.learning.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.core.model.**$$serializer { *; }

# Keep Room database implementations & migrations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Strip verbose debug and info logs in release builds to avoid noise or accidental leakage
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
