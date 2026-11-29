package app.melodia

import android.app.ActivityManager
import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import app.melodia.data.OfflineStore
import app.melodia.data.TokenStore
import app.melodia.data.yandex.YandexAuth
import app.melodia.data.yandex.YandexProvider
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class MelodiaApp : Application(), ImageLoaderFactory {
    val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
    lateinit var tokens: TokenStore
        private set
    lateinit var yandex: YandexProvider
        private set
    lateinit var yandexAuth: YandexAuth
        private set
    /** Автоматический обход замедления YouTube (подбирается сам, пользователю ничего делать не нужно). */
    val unblocker by lazy { app.melodia.data.net.YouTubeUnblocker(this, http) }

    val apple by lazy { app.melodia.data.apple.AppleCatalog(http) }
    val ytMatcher by lazy { app.melodia.data.youtube.YouTubeMatcher(this, youtube) }
    val covers by lazy { app.melodia.data.youtube.CoverResolver(this, http) }

    val googleAuth by lazy {
        app.melodia.data.youtube.GoogleAuth(this, http, BuildConfig.GOOGLE_CLIENT_ID, BuildConfig.GOOGLE_CLIENT_SECRET)
    }
    val youtube: app.melodia.data.youtube.YouTubeApi by lazy {
        app.melodia.data.youtube.YouTubeApi(unblocker.http, { tokens.youtubeKey }, googleAuth)
    }
    val offline: OfflineStore by lazy { OfflineStore(this, http) { yandex.streamUrl(it) } }

    override fun onCreate() {
        super.onCreate()
        tokens = TokenStore(this)
        yandex = YandexProvider(http) { tokens.yandexToken }
        yandexAuth = YandexAuth(http, BuildConfig.YANDEX_CLIENT_ID, BuildConfig.YANDEX_CLIENT_SECRET)
    }

    /** Слабые ТВ-приставки (≈1–2 ГБ ОЗУ): экономим память на картинках. */
    val isLowRam: Boolean by lazy {
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        am.isLowRamDevice || am.memoryClass <= 192
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient(http)
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(if (isLowRam) 0.12 else 0.2).build() }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("covers")).maxSizeBytes(64L * 1024 * 1024).build() }
        .allowRgb565(isLowRam)      // вдвое меньше памяти на обложку
        .crossfade(false)            // без анимаций появления — меньше работы на слабом железе
        .respectCacheHeaders(false)  // обложки не меняются, берём из кэша
        .build()
}
