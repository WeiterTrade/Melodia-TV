package app.melodia.data.youtube

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Оформление треков YouTube по каталогу Apple: обложка релиза 600×600, чистое название
 * и исполнитель (вместо «Artist - Title (Official Video) [4K]»). Звук и сам трек — с YouTube.
 * Результат кэшируется на устройстве навсегда (id видео → данные или «не найдено»).
 */
class CoverResolver(context: Context, private val http: OkHttpClient) {
    data class Meta(val cover: String?, val title: String?, val artist: String?)

    private val prefs = context.getSharedPreferences("yt_meta", Context.MODE_PRIVATE)

    fun isKnown(videoId: String) = prefs.contains(videoId)

    fun cached(videoId: String): Meta? = prefs.getString(videoId, null)?.takeIf { it.isNotBlank() }?.let {
        runCatching {
            val o = JSONObject(it)
            Meta(o.optString("c").ifBlank { null }, o.optString("t").ifBlank { null }, o.optString("a").ifBlank { null })
        }.getOrNull()
    }

    /** Блокирующий поиск. Вызывать в фоне. */
    fun resolve(v: YtVideo): Meta? {
        if (prefs.contains(v.id)) return cached(v.id)
        val (artist, title) = splitTitle(v)
        val meta = runCatching { lookup("$artist $title", title) }.getOrNull()
        prefs.edit().putString(v.id, meta?.let {
            JSONObject().put("c", it.cover ?: "").put("t", it.title ?: "").put("a", it.artist ?: "").toString()
        } ?: "").apply()
        return meta
    }

    private fun lookup(term: String, title: String): Meta? {
        if (term.isBlank()) return null
        val q = URLEncoder.encode(term.trim(), "UTF-8")
        val req = Request.Builder().url("https://itunes.apple.com/search?term=$q&media=music&entity=song&limit=5").build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return null
            val res = JSONObject(r.body?.string().orEmpty()).optJSONArray("results") ?: return null
            val items = (0 until res.length()).mapNotNull { res.optJSONObject(it) }
            // Берём только результат с совпадающим названием — лучше без обложки, чем с чужой
            val want = norm(title)
            val best = items.firstOrNull { want.isNotEmpty() && norm(it.optString("trackName")).let { n -> n.isNotEmpty() && (n.contains(want) || want.contains(n)) } }
                ?: return null
            return Meta(
                cover = best.optString("artworkUrl100").ifBlank { null }?.replace(Regex("/\\d+x\\d+(bb)?\\.(jpg|png)$"), "/600x600bb.jpg"),
                title = best.optString("trackName").ifBlank { null },
                artist = best.optString("artistName").ifBlank { null },
            )
        }
    }

    /** «Artist - Title (Official Video) [4K] ft. X» → (Artist, Title). */
    private fun splitTitle(v: YtVideo): Pair<String, String> {
        val cleaned = v.title
            .replace(Regex("\\(([^)]*)\\)|\\[([^]]*)]"), " ")
            .replace(Regex("(?i)\\b(official|music|lyric|lyrics|video|audio|visualizer|клип|премьера|mv|hd|4k)\\b"), " ")
            .replace(Regex("[|\"«»]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val parts = cleaned.split(Regex("\\s[-–—]\\s"), limit = 2)
        return if (parts.size == 2) parts[0].trim() to parts[1].trim() else v.channel to cleaned
    }

    private fun norm(s: String) = s.lowercase().replace(Regex("\\(.*?\\)|\\[.*?]"), " ")
        .replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()
}
