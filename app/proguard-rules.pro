# Minimal R8 rules for VoltCraft
# Manifest components (Activity, Service, Receiver, AppWidgetProvider) are kept automatically by AAPT2 rules.

# Preserve Room generated implementations and database constructors
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class * { *; }

# Keep coroutine/exception line numbers tidy without bloating
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Remove Android Log.d/Log.v calls in release
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
