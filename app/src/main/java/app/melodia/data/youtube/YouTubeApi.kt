package app.melodia.data.youtube

import android.text.Html
import app.melodia.data.ApiException
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

data class YtPlaylist(val id: String, val title: String, val count: Int, val thumbUrl: String?)

data class YtVideo(
    val id: String,
    val title: String,
    val channel: String,
    val thumbUrl: String?,
    val durationSec: Int = 0,
    /** Официальный аудиотрек («Исполнитель - Topic»): превью = обложка релиза. */
    val isArtTrack: Boolean = false,
)

/**
 * Официальный YouTube Data API v3 (нужен ключ Google API). Только поиск и списки —
 * воспроизведение идёт через официальный встроенный плеер YouTube, со всей его рекламой.
 * Квота бесплатного ключа: 10 000 единиц в день; поиск стоит 100 (≈100 поисков), популярное — 1.
 */
class YouTubeApi(
    private val http: OkHttpClient,
    private val key: () -> String?,
    private val auth: GoogleAuth,
) {

    /** Можно работать: пользователь вошёл через Google или задан ключ API. */
    val hasKey: Boolean get() = auth.isSignedIn || !key().isNullOrBlank()

    /** Плейлисты аккаунта (только после входа через Google). */
    fun myPlaylists(): List<YtPlaylist> {
        val json = get("playlists?part=snippet,contentDetails&mine=true&maxResults=50")
        val own = items(json).map { o ->
            val s = o.optJSONObject("snippet")
            YtPlaylist(
                id = o.optString("id"),
                title = decode(s?.optString("title").orEmpty()),
                count = o.optJSONObject("contentDetails")?.optInt("itemCount") ?: 0,
                thumbUrl = s?.optJSONObject("thumbnails")?.let { (it.optJSONObject("high") ?: it.optJSONObject("medium"))?.optString("url") },
            )
        }
        // «Понравившиеся» (LL) — системный плейлист аккаунта
        return listOf(YtPlaylist("LL", "Понравившиеся", 0, null)) + own
    }

    fun playlistVideos(playlistId: String): List<YtVideo> {
        val out = mutableListOf<YtVideo>()
        var page: String? = null
        do {
            val json = get("playlistItems?part=snippet&maxResults=50&playlistId=$playlistId" + (page?.let { "&pageToken=$it" } ?: ""))
            items(json).forEach { o ->
                val s = o.optJSONObject("snippet") ?: return@forEach
                val id = s.optJSONObject("resourceId")?.optString("videoId")?.ifBlank { null } ?: return@forEach
                val owner = decode(s.optString("videoOwnerChannelTitle"))
                out += parse(id, s).let { v ->
                    v.copy(channel = owner.removeSuffix(" - Topic").ifBlank { v.channel }, isArtTrack = owner.endsWith(" - Topic"))
                }
            }
            page = json.optString("nextPageToken").ifBlank { null }
        } while (page != null && out.size < 500)
        return onlyMusic(out)
    }

    /** Поиск только музыки: категория «Музыка» и длительность до [MAX_SEC] — без часовых видео. */
    fun search(query: String): List<YtVideo> {
        val q = URLEncoder.encode(query, "UTF-8")
        val json = get("search?part=snippet&type=video&videoCategoryId=10&videoEmbeddable=true&maxResults=50&q=$q")
        val found = items(json).mapNotNull { o ->
            val id = o.optJSONObject("id")?.optString("videoId")?.ifBlank { null } ?: return@mapNotNull null
            parse(id, o.optJSONObject("snippet"))
        }
        // Сначала официальные аудиотреки с обложками, потом клипы
        return onlyMusic(found).sortedByDescending { it.isArtTrack }
    }

    /**
     * Находит официальный чарт-плейлист YouTube Music по названию («Top 100 Songs Russia»).
     * Это дорогой поиск (100 единиц), поэтому id кэшируется вызывающей стороной на неделю.
     */
    fun findChartPlaylist(query: String, mustContain: List<String>): String? {
        val q = URLEncoder.encode(query, "UTF-8")
        val json = get("search?part=snippet&type=playlist&maxResults=10&q=$q")
        return items(json).firstOrNull { o ->
            val title = o.optJSONObject("snippet")?.optString("title").orEmpty().lowercase()
            mustContain.all { title.contains(it.lowercase()) }
        }?.optJSONObject("id")?.optString("playlistId")?.ifBlank { null }
    }

    /** Топ музыки по стране (RU, US…). Стоит 1 единицу квоты. */
    fun popular(region: String = "RU"): List<YtVideo> {
        val json = get("videos?part=snippet,contentDetails&chart=mostPopular&videoCategoryId=10&maxResults=50&regionCode=$region")
        return items(json).mapNotNull { o ->
            val id = o.optString("id").ifBlank { return@mapNotNull null }
            parse(id, o.optJSONObject("snippet")).copy(durationSec = isoSeconds(o.optJSONObject("contentDetails")?.optString("duration")))
        }.filter { it.durationSec in MIN_SEC..MAX_SEC }
    }

    /** Новинки: свежие официальные треки за 2 недели. */
    fun newReleases(region: String = "RU"): List<YtVideo> {
        // minSdk 24: без java.time
        val after = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
            .format(java.util.Date(System.currentTimeMillis() - 14L * 24 * 3600 * 1000))
        val q = URLEncoder.encode("official audio|official music video|премьера трека", "UTF-8")
        val json = get(
            "search?part=snippet&type=video&videoCategoryId=10&videoEmbeddable=true&maxResults=50" +
                "&order=viewCount&publishedAfter=$after&regionCode=$region&q=$q"
        )
        val found = items(json).mapNotNull { o ->
            val id = o.optJSONObject("id")?.optString("videoId")?.ifBlank { null } ?: return@mapNotNull null
            parse(id, o.optJSONObject("snippet"))
        }
        return onlyMusic(found)
    }

    /** Подтягивает длительность и оставляет только треки (без часовых сборников, стримов, подкастов). */
    private fun onlyMusic(videos: List<YtVideo>): List<YtVideo> {
        if (videos.isEmpty()) return videos
        val durations = HashMap<String, Int>()
        videos.map { it.id }.distinct().chunked(50).forEach { ids ->
            items(get("videos?part=contentDetails&id=${ids.joinToString(",")}")).forEach { o ->
                durations[o.optString("id")] = isoSeconds(o.optJSONObject("contentDetails")?.optString("duration"))
            }
        }
        return videos.map { it.copy(durationSec = durations[it.id] ?: 0) }
            .filter { it.durationSec in MIN_SEC..MAX_SEC }
    }

    /** ISO 8601 «PT3M42S» → секунды. */
    private fun isoSeconds(iso: String?): Int {
        if (iso.isNullOrBlank()) return 0
        val m = Regex("P(?:(\\d+)D)?T?(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?").find(iso) ?: return 0
        val (d, h, min, sec) = m.destructured
        return (d.toIntOrNull() ?: 0) * 86400 + (h.toIntOrNull() ?: 0) * 3600 + (min.toIntOrNull() ?: 0) * 60 + (sec.toIntOrNull() ?: 0)
    }

    private fun parse(id: String, s: JSONObject?): YtVideo {
        val thumbs = s?.optJSONObject("thumbnails")
        // 16:9 без чёрных полос (maxres/medium): квадрат по центру = обложка релиза
        val thumb = (thumbs?.optJSONObject("maxres") ?: thumbs?.optJSONObject("medium")
            ?: thumbs?.optJSONObject("high") ?: thumbs?.optJSONObject("default"))?.optString("url")
        val channel = decode(s?.optString("channelTitle").orEmpty())
        return YtVideo(
            id = id,
            title = decode(s?.optString("title").orEmpty()),
            channel = channel.removeSuffix(" - Topic"),
            thumbUrl = thumb,
            isArtTrack = channel.endsWith(" - Topic"),
        )
    }

    private fun items(json: JSONObject): List<JSONObject> {
        val arr = json.optJSONArray("items") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    }

    private fun get(path: String): JSONObject {
        // Вошли через Google — запрос от имени пользователя; иначе — по ключу API
        val bearer = runCatching { auth.token() }.getOrNull()
        val k = key()?.trim().orEmpty()
        if (bearer == null && k.isEmpty()) throw ApiException(401, "Войдите через Google")
        val url = "https://www.googleapis.com/youtube/v3/$path" + if (bearer == null) "&key=$k" else ""
        val req = Request.Builder().url(url).apply { bearer?.let { header("Authorization", "Bearer $it") } }.build()
        http.newCall(req).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) {
                val reason = runCatching {
                    JSONObject(text).getJSONObject("error").getJSONArray("errors").getJSONObject(0).optString("reason")
                }.getOrDefault("")
                throw ApiException(r.code, when (reason) {
                    "quotaExceeded" -> "Дневной лимит YouTube API исчерпан, попробуйте завтра"
                    "keyInvalid" -> "Неверный ключ YouTube API"
                    else -> "YouTube: HTTP ${r.code} $reason"
                })
            }
            return JSONObject(text)
        }
    }

    companion object {
        /** Трек — от 40 секунд до 10 минут. Всё длиннее — сборники, концерты, подкасты. */
        const val MIN_SEC = 40
        const val MAX_SEC = 10 * 60
    }

    @Suppress("DEPRECATION")
    private fun decode(s: String) = Html.fromHtml(s).toString()
}
