# R8 rules for the Haraan release build (2026-12-19).
#
# Release builds are shrunk and obfuscated since 1.0.109: Play flagged 0% DEX obfuscation
# (fix by Feb 2027). The app's own code is renamed; the libraries below that reach Java
# from native code, from a WebView or by reflection are kept whole.
#
# The mapping file (build/outputs/mapping/release/mapping.txt) travels inside the AAB, so
# Play de-obfuscates crash stack traces on its own.

# Readable crash lines: keep line numbers, hide the real file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,Exceptions

# Anything a WebView page calls into (Razorpay checkout, the YouTube IFrame player).
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Razorpay Standard Checkout — its own published rules.
-keep class com.razorpay.** { *; }
-dontwarn com.razorpay.**
-optimizations !method/inlining/
-keepclasseswithmembers class * {
    public void onPayment*(...);
}

# OpenCV: the native library calls back into these classes by name.
-keep class org.opencv.** { *; }
-dontwarn org.opencv.**

# LiteRT (TensorFlow Lite) — JNI.
-keep class org.tensorflow.lite.** { *; }
-keep class com.google.ai.edge.litert.** { *; }
-dontwarn org.tensorflow.lite.**
-dontwarn com.google.ai.edge.litert.**

# LiveKit commentary (WebRTC JNI + protobuf-lite messages).
-keep class org.webrtc.** { *; }
-keep class io.livekit.** { *; }
-keep class livekit.** { *; }
-dontwarn org.webrtc.**
-dontwarn io.livekit.**
-dontwarn livekit.**

# RootEncoder (YouTube Live RTMPS) and the YouTube player.
-keep class com.pedro.** { *; }
-dontwarn com.pedro.**
-keep class com.pierfrancescosoffritti.androidyoutubeplayer.** { *; }

# Our own JNI-free, but anything native code might name in future stays safe:
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# kotlinx.serialization: the library ships its rules; keep the generated serializers of
# our own @Serializable classes, including companions, as its docs recommend.
-keepclassmembers @kotlinx.serialization.Serializable class com.haraan.app.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.haraan.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# slf4j (pulled in by a dependency) looks for an optional logging backend we don't ship.
-dontwarn org.slf4j.impl.StaticLoggerBinder

# WorkManager 2.7 (pulled in by Razorpay) and its Room 2.2 database: both create classes
# by reflection. Without these, release crashed at launch (2026-12-19) with
# "Failed to create an instance of androidx.work.impl.WorkDatabase".
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.InputMerger { public <init>(); }

# PitchGround: R8 mis-scheduled the wide-register moves for the 11-double constructor call
# when it was inlined into PitchGround.fromWicket, and ART rejected the class (VerifyError,
# "copy-cat2 ... Double (High Half)") — every tracking screen crashed. Keeping the helper
# stops R8 inlining it back; names are still obfuscated.
-keepclassmembers,allowobfuscation class com.haraan.app.vision.PitchGround$Companion$Solved {
    *** toGround(...);
}
