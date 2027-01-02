# Compile-time kotlinx.serialization ships its own consumer ProGuard rules;
# no model-specific reflection keep rules are required.

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
