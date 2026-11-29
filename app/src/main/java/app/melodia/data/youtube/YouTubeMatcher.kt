package app.melodia.data.youtube

import android.content.Context
import app.melodia.data.Track
import kotlin.math.abs

/**
 * Находит на YouTube тот же трек, что в каталоге Apple: «исполнитель + название»,
 * приоритет официальным аудио (Topic), совпадению названия и длительности.
 * Найденное запоминается навсегда — повторный запуск трека не тратит лимит YouTube API.
 */
class YouTubeMatcher(context: Context, private val api: YouTubeApi) {
    private val prefs = context.getSharedPreferences("yt_match", Context.MODE_PRIVATE)

    fun cached(t: Track): String? = prefs.getString(t.id, null)?.ifBlank { null }

    /** Блокирующий вызов — в фоне. null — не нашли. */
    fun resolve(t: Track): String? {
        cached(t)?.let { return it }
        val candidates = api.search("${t.artist} ${t.title}")
        val best = candidates.maxByOrNull { score(t, it) }?.takeIf { score(t, it) > 0 }
        prefs.edit().putString(t.id, best?.id ?: "").apply()
        return best?.id
    }

    private fun score(t: Track, v: YtVideo): Int {
        var s = 0
        val title = norm(v.title)
        if (norm(t.title).let { it.isNotEmpty() && title.contains(it) }) s += 40
        if (norm(t.artist).split(" ").firstOrNull()?.let { it.isNotEmpty() && (title.contains(it) || norm(v.channel).contains(it)) } == true) s += 25
        if (v.isArtTrack) s += 20
        if (t.durationMs > 0 && v.durationSec > 0) {
            val diff = abs(t.durationMs / 1000 - v.durationSec)
            s += when { diff <= 3 -> 25; diff <= 10 -> 15; diff <= 30 -> 0; else -> -30 }
        }
        if (Regex("(?i)\\b(live|cover|karaoke|remix|slowed|sped up|nightcore|кавер|караоке)\\b").containsMatchIn(v.title) &&
            !Regex("(?i)\\b(live|remix)\\b").containsMatchIn(t.title)) s -= 35
        return s
    }

    private fun norm(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()
}
