package app.melodia.data

import android.content.Context
import org.json.JSONObject

/** Где остановились в аудиокниге: глава, позиция и скорость. Хранится на устройстве. */
data class BookProgress(
    val albumId: String,
    val title: String,
    val author: String,
    val coverUrl: String?,
    val chapterIndex: Int,
    val chapterCount: Int,
    val positionMs: Long,
    val speed: Float,
    val updatedAt: Long,
)

class BookProgressStore(context: Context) {
    private val prefs = context.getSharedPreferences("book_progress", Context.MODE_PRIVATE)

    @Synchronized
    fun all(): List<BookProgress> = prefs.all.values.mapNotNull { v ->
        runCatching {
            val o = JSONObject(v as String)
            BookProgress(
                albumId = o.getString("id"),
                title = o.optString("title"),
                author = o.optString("author"),
                coverUrl = o.optString("cover").ifBlank { null },
                chapterIndex = o.optInt("chapter"),
                chapterCount = o.optInt("chapters"),
                positionMs = o.optLong("pos"),
                speed = o.optDouble("speed", 1.0).toFloat(),
                updatedAt = o.optLong("updated"),
            )
        }.getOrNull()
    }.sortedByDescending { it.updatedAt }

    fun get(albumId: String): BookProgress? = all().find { it.albumId == albumId }

    @Synchronized
    fun save(p: BookProgress) {
        val o = JSONObject()
            .put("id", p.albumId).put("title", p.title).put("author", p.author)
            .put("cover", p.coverUrl ?: "").put("chapter", p.chapterIndex).put("chapters", p.chapterCount)
            .put("pos", p.positionMs).put("speed", p.speed.toDouble()).put("updated", p.updatedAt)
        prefs.edit().putString(p.albumId, o.toString()).apply()
    }

    fun remove(albumId: String) = prefs.edit().remove(albumId).apply()
}
