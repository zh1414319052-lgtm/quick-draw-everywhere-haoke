# ProGuard / R8 rules for Quick Draw Everywhere (Haoke Edition)
-keepattributes Signature
-keepattributes *Annotation*

# Custom Views & Libraries inflated from XML or using reflection
-keep class com.byox.drawview.** { *; }
-keep class com.michaldrabik.tapbarmenulib.** { *; }
-keep class com.tomer.draw.windows.** { *; }

# Keep Serializable classes & enums
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Picasso / OkHttp
-keep class com.squareup.okhttp.** { *; }
-keep interface com.squareup.okhttp.** { *; }
-dontwarn com.squareup.okhttp.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn com.squareup.picasso.**
