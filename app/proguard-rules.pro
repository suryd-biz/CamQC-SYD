# ProGuard / R8 Rules for CamQC
-keepattributes *Annotation*
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
