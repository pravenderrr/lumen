# Lumen Release ProGuard / R8 Rules

# Keep Kotlin metadata & coroutines
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*, Exceptions
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# NewPipeExtractor & Mozilla Rhino JavaScript engine
-keep class org.schabi.newpipe.extractor.** { *; }
-dontwarn org.schabi.newpipe.extractor.**
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn org.mozilla.classfile.**
-dontwarn javax.script.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.jsoup.**
-keep class com.grack.nanojson.** { *; }
-dontwarn com.grack.nanojson.**
-keep class org.jsoup.** { *; }

# Room Database
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keepclassmembers @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Coil 3
-keep class coil3.** { *; }
-dontwarn coil3.**

# AndroidX Media3
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
-keepclassmembers class androidx.media3.datasource.okhttp.OkHttpDataSource { *; }
-keepclassmembers class androidx.media3.extractor.text.** { *; }
-keep class androidx.media3.transformer.** { *; }
-keep class androidx.media3.muxer.** { *; }
-dontwarn androidx.media3.transformer.**
-dontwarn androidx.media3.muxer.**
