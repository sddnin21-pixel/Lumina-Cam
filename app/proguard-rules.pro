# Lumina Cam ProGuard rules
-keepattributes *Annotation*
-keepclassmembers class * {
    @androidx.annotation.Keep <methods>;
}
-keep class androidx.camera.** { *; }
-dontwarn androidx.camera.**
