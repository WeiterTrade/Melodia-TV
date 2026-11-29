package app.melodia.data.youtube

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Обложки релизов для клипов YouTube: по «Исполнитель — Название» ищем трек
 * в открытом каталоге iTunes (без ключа) и берём обложку альбома 600×600.
 * Результат кэшируется на устройстве навсегда (id видео → ссылка или «не найдено»).
 */
class CoverResolver(context: Context, private val http: OkHttpClient) {
    private val prefs = context.getSharedPreferences("yt_covers", Context.MODE_PRIVATE)

    /** Уже известная обложка (или null, если ещё не искали / не нашли). */
    fun cached(videoId: String): String? = prefs.getString(videoId, null)?.ifBlank { null }

    fun isKnown(videoId: String) = prefs.contains(videoId)

    /** Блокирующий поиск обложки. Вызывать в фоне. */
    fun resolve(v: YtVideo): String? {
        if (prefs.contains(v.id)) return cached(v.id)
        val url = runCatching { lookup(searchTerm(v)) }.getOrNull()
        prefs.edit().putString(v.id, url ?: "").apply()
        return url
    }

    private fun lookup(term: String): String? {
        if (term.isBlank()) return null
        val q = URLEncoder.encode(term, "UTF-8")
        val req = Request.Builder().url("https://itunes.apple.com/search?term=$q&media=music&entity=song&limit=1").build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return null
            val res = JSONObject(r.body?.string().orEmpty()).optJSONArray("results") ?: return null
            val art = res.optJSONObject(0)?.optString("artworkUrl100")?.ifBlank { null } ?: return null
            return art.replace("100x100bb", "600x600bb")
        }
    }

    /** «Artist - Title (Official Video) [4K] ft. X» → «Artist Title». */
    private fun searchTerm(v: YtVideo): String {
        val cleaned = v.title
            .replace(Regex("\\(([^)]*)\\)|\\[([^]]*)]"), " ")                 // (Official Video), [Lyric]
            .replace(Regex("(?i)\\b(official|music|lyric|lyrics|video|audio|клип|премьера|mv|hd|4k)\\b"), " ")
            .replace(Regex("[|\"«»]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (cleaned.contains(" - ") || cleaned.contains(" – ") || cleaned.contains(" — ")) cleaned
        else "${v.channel} $cleaned"
    }
}
