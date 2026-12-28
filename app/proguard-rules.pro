# OpenOBD AI R8 / ProGuard Release Rules
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-allowaccessmodification
-repackageclasses ''

# Strip verbose/debug logs in release & R8 builds (reduces reverse-engineering clues)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}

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
# Optional MediaPipe vision image classes (unused by text-only GenAI) and compile-only protobuf annotations
-dontwarn com.google.mediapipe.framework.image.**
-dontwarn com.google.protobuf.Internal$ProtoMethodMayReturnNull
-dontwarn com.google.protobuf.Internal$ProtoNonnullApi
-dontwarn com.google.protobuf.ProtoField
-dontwarn com.google.protobuf.ProtoPresenceBits
-dontwarn com.google.protobuf.ProtoPresenceCheckedField

# PDFBox-Android
-dontwarn org.bouncycastle.**
-dontwarn org.apache.commons.logging.**
# Optional JP2000 image codec referenced by PDFBox-Android
-dontwarn com.gemalto.jp2.**
-keep class com.tom_roush.pdfbox.** { *; }

# OkHttp3
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# AndroidX Security Crypto / Tink
-keepclassmembers class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite {
    <fields>;
}

# droiduvc (JNI libuvc wrapper for USB UVC cameras in Fog Vision)
-keep class com.mikimn.droiduvc.** { *; }
-keepclassmembers class com.mikimn.droiduvc.** {
    native <methods>;
}
