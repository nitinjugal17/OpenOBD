# OpenOBD AI R8 / ProGuard Release Rules
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.openobd.**$$serializer { *; }
-keepclassmembers class com.example.openobd.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.openobd.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room Database
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class * { *; }

# MediaPipe Tasks GenAI (JNI)
-keep class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }

# PDFBox-Android
-dontwarn org.bouncycastle.**
-dontwarn org.apache.commons.logging.**
-keep class com.tom_roush.pdfbox.** { *; }

# OkHttp3
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# AndroidX Security Crypto / Tink
-keepclassmembers class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite {
    <fields>;
}
