# Keep rules are only applied when isMinifyEnabled is turned on for release.
# BouncyCastle registers providers reflectively.
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**
# OkHttp is reflection-free, but keep its platform integrations quiet.
-dontwarn okhttp3.**
-dontwarn okio.**
