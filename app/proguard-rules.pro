# OkHttp / Okio
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Мост JS → Kotlin для плеера YouTube
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
