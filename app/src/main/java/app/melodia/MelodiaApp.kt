package app.melodia

import android.app.Application
import app.melodia.data.TokenStore
import app.melodia.data.yandex.YandexAuth
import app.melodia.data.yandex.YandexProvider
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class MelodiaApp : Application() {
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

    override fun onCreate() {
        super.onCreate()
        tokens = TokenStore(this)
        yandex = YandexProvider(http) { tokens.yandexToken }
        yandexAuth = YandexAuth(http, BuildConfig.YANDEX_CLIENT_ID, BuildConfig.YANDEX_CLIENT_SECRET)
    }
}
