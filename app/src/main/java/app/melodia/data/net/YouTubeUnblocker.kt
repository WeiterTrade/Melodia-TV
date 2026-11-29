package app.melodia.data.net

import android.content.Context
import android.util.Log
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/**
 * Автоматический обход замедления YouTube. Пользователю ничего нажимать не нужно:
 * 1) проверяем, быстро ли YouTube открывается напрямую;
 * 2) если нет — перебираем способы нарезки соединения и замеряем скорость;
 * 3) лучший способ запоминаем на сутки и включаем для YouTube внутри приложения
 *    (плеер в WebView и запросы к API). Остальной трафик не трогаем.
 */
class YouTubeUnblocker(context: Context, private val baseHttp: OkHttpClient) {

    private val prefs = context.getSharedPreferences("unblock", Context.MODE_PRIVATE)
    private val proxy = DpiBypassProxy()

    /** null — напрямую (обход не нужен). */
    @Volatile var active: DpiBypassProxy.Strategy? = null
        private set
    @Volatile var status: String = "не проверялось"
        private set

    private val ytHosts = listOf("youtube.com", "googlevideo.com", "ytimg.com", "ggpht.com", "youtube-nocookie.com", "googleapis.com")

    /** HTTP-клиент для YouTube API: идёт через обход, когда он включён. */
    val http: OkHttpClient by lazy {
        baseHttp.newBuilder().proxySelector(object : ProxySelector() {
            override fun select(uri: URI?): List<Proxy> {
                val host = uri?.host.orEmpty()
                val s = active
                return if (s != null && proxy.isRunning && ytHosts.any { host.endsWith(it) })
                    listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", proxy.port)))
                else listOf(Proxy.NO_PROXY)
            }
            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {}
        }).build()
    }

    /** Применить сохранённый выбор сразу при запуске, затем перепроверить, если пора. */
    fun restoreAndCheck() {
        val saved = prefs.getString("strategy", null)
        val checkedAt = prefs.getLong("checked", 0)
        if (saved != null) applyStrategy(if (saved == "DIRECT") null else runCatching { DpiBypassProxy.Strategy.valueOf(saved) }.getOrNull())
        if (System.currentTimeMillis() - checkedAt > 24 * 3600 * 1000L || saved == null) autoTune()
    }

    /** Полный автоподбор. Блокирующий — вызывать в фоне. */
    @Synchronized
    fun autoTune() {
        status = "проверяю…"
        val direct = measure(null)
        Log.d(TAG, "direct: $direct ms")
        // Быстро напрямую — обход не нужен
        if (direct != null && direct < FAST_MS) {
            save(null, "напрямую, обход не нужен"); return
        }
        var best: Pair<DpiBypassProxy.Strategy, Long>? = null
        for (s in DpiBypassProxy.Strategy.entries) {
            val t = measure(s) ?: continue
            Log.d(TAG, "$s: $t ms")
            if (best == null || t < best.second) best = s to t
        }
        when {
            best != null && (direct == null || best.second < direct * 0.8) -> save(best.first, "включён: ${best.first.title}")
            direct != null -> save(null, "напрямую (обход не ускорил)")
            else -> { applyStrategy(null); status = "YouTube недоступен — проверьте интернет" }
        }
    }

    /** Если что-то перестало грузиться — перепроверить. */
    fun reportFailure() {
        prefs.edit().putLong("checked", 0).apply()
        Thread { runCatching { autoTune() } }.start()
    }

    private fun save(s: DpiBypassProxy.Strategy?, text: String) {
        applyStrategy(s)
        status = text
        prefs.edit().putString("strategy", s?.name ?: "DIRECT").putLong("checked", System.currentTimeMillis()).apply()
    }

    private fun applyStrategy(s: DpiBypassProxy.Strategy?) {
        active = s
        if (s != null) {
            proxy.strategy = s
            val port = proxy.start()
            if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                val cfg = ProxyConfig.Builder().apply {
                    addProxyRule("127.0.0.1:$port")
                    addBypassRule("<local>")
                }.build()
                runCatching { ProxyController.getInstance().setProxyOverride(cfg, DIRECT_EXECUTOR) {} }
            }
            status = "включён: ${s.title}"
        } else {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                runCatching { ProxyController.getInstance().clearProxyOverride(DIRECT_EXECUTOR) {} }
            }
            proxy.stop()
        }
    }

    /** Время загрузки тестовых ресурсов YouTube, мс; null — не загрузилось. */
    private fun measure(s: DpiBypassProxy.Strategy?): Long? {
        val client = baseHttp.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS).callTimeout(12, TimeUnit.SECONDS)
            .apply {
                if (s != null) {
                    val test = DpiBypassProxy().also { it.strategy = s }
                    val port = test.start()
                    proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", port)))
                    eventListener(object : okhttp3.EventListener() {
                        override fun callEnd(call: okhttp3.Call) = test.stop()
                        override fun callFailed(call: okhttp3.Call, ioe: IOException) = test.stop()
                    })
                }
            }.build()
        val t0 = System.currentTimeMillis()
        return runCatching {
            for (url in TEST_URLS) {
                client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    if (!r.isSuccessful) return null
                    r.body?.bytes()
                }
            }
            System.currentTimeMillis() - t0
        }.getOrNull()
    }

    private companion object {
        const val TAG = "YouTubeUnblocker"
        const val FAST_MS = 2500L
        val DIRECT_EXECUTOR = Executor { it.run() }
        // Страница и крупная картинка с CDN YouTube — их замедляют так же, как видео
        val TEST_URLS = listOf(
            "https://www.youtube.com/generate_204",
            "https://i.ytimg.com/vi/aqz-KE-bpKQ/maxresdefault.jpg",
        )
    }
}
