# Keep Compose
-keepclassmembers class * {
    @androidx.compose.runtime.Composable <methods>;
}

# Keep Gson models
-keep class com.cigshop.accounting.core.data.** { *; }
-keep class com.cigshop.accounting.core.auth.** { *; }
-keep class com.cigshop.accounting.core.expenses.** { *; }

# Keep enum classes
-keepclassmembers enum * { *; }

# Keep BuildConfig
-keep class com.cigshop.accounting.BuildConfig { *; }
