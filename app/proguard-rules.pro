-keep class com.tom_roush.pdfbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
# ML Kit MediaPipe/selfie segmentation registers Java methods from native JNI at runtime.
# Without this keep rule R8 removes zzhr.zzb(long), causing SIGABRT when loading libxeno_native.so.
-keep class com.google.android.gms.internal.mlkit_vision_** { *; }
-keep class com.github.junrar.** { *; }
-dontwarn com.github.junrar.**
-keep class org.apache.commons.compress.** { *; }
-dontwarn org.apache.commons.compress.**
-keep class org.tukaani.xz.** { *; }
-dontwarn org.tukaani.xz.**
-keep class net.lingala.zip4j.** { *; }
-dontwarn net.lingala.zip4j.**
-keep class com.google.zxing.** { *; }
-keep class org.opencv.** { *; }
-dontwarn org.opencv.**
-keep class org.apache.poi.** { *; }
-dontwarn org.apache.poi.**
-keep class org.apache.xmlbeans.** { *; }
-dontwarn org.apache.xmlbeans.**
-keep class com.fasterxml.aalto.stax.** { *; }
-dontwarn com.fasterxml.aalto.**
-dontwarn org.apache.logging.log4j.**
-dontwarn com.microsoft.schemas.**
-keep class androidx.media3.** { *; }
-dontwarn org.slf4j.impl.StaticLoggerBinder

