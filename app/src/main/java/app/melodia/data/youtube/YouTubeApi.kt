package app.melodia.data.youtube

import android.text.Html
import app.melodia.data.ApiException
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

data class YtVideo(val id: String, val title: String, val channel: String, val thumbUrl: String?)

/**
 * Официальный YouTube Data API v3 (нужен ключ Google API). Только поиск и списки —
 * воспроизведение идёт через официальный встроенный плеер YouTube, со всей его рекламой.
 * Квота бесплатного ключа: 10 000 единиц в день; поиск стоит 100 (≈100 поисков), популярное — 1.
 */
class YouTubeApi(private val http: OkHttpClient, private val key: () -> String?) {

    val hasKey: Boolean get() = !key().isNullOrBlank()

    fun search(query: String): List<YtVideo> {
        val q = URLEncoder.encode(query, "UTF-8")
        val json = get("search?part=snippet&type=video&videoCategoryId=10&videoEmbeddable=true&maxResults=25&q=$q")
        return items(json).mapNotNull { o ->
            val id = o.optJSONObject("id")?.optString("videoId")?.ifBlank { null } ?: return@mapNotNull null
            parse(id, o.optJSONObject("snippet"))
        }
    }

    fun popular(region: String = "RU"): List<YtVideo> {
        val json = get("videos?part=snippet&chart=mostPopular&videoCategoryId=10&maxResults=25&regionCode=$region")
        return items(json).mapNotNull { o -> parse(o.optString("id").ifBlank { return@mapNotNull null }, o.optJSONObject("snippet")) }
    }

    private fun parse(id: String, s: JSONObject?): YtVideo {
        val thumbs = s?.optJSONObject("thumbnails")
        val thumb = (thumbs?.optJSONObject("high") ?: thumbs?.optJSONObject("medium") ?: thumbs?.optJSONObject("default"))
            ?.optString("url")
        return YtVideo(
            id = id,
            title = decode(s?.optString("title").orEmpty()),
            channel = decode(s?.optString("channelTitle").orEmpty()).removeSuffix(" - Topic"),
            thumbUrl = thumb,
        )
    }

    private fun items(json: JSONObject): List<JSONObject> {
        val arr = json.optJSONArray("items") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    }

    private fun get(path: String): JSONObject {
        val k = key()?.trim().orEmpty()
        if (k.isEmpty()) throw ApiException(401, "Не задан ключ YouTube API")
        val req = Request.Builder().url("https://www.googleapis.com/youtube/v3/$path&key=$k").build()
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

    @Suppress("DEPRECATION")
    private fun decode(s: String) = Html.fromHtml(s).toString()
}
