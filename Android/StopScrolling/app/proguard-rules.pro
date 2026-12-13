# Keep class names used by Android components and the XML view binding layer.
-keep class com.stopscrolling.StopScrollingApp { *; }
-keep class com.stopscrolling.MainActivity { *; }
-keep class com.stopscrolling.ui.SettingsActivity { *; }
-keep class com.stopscrolling.service.** { *; }
-keep class com.stopscrolling.core.** { *; }

# Kotlin metadata is not required at runtime.
-dontwarn kotlinx.**
