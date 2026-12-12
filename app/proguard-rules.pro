# Keep Hilt / DataStore / HID classes intact if needed
-keepattributes Signature
-keepattributes *Annotation*

# Strip verbose/debug logs in optimized R8 release builds while keeping warnings/errors
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
