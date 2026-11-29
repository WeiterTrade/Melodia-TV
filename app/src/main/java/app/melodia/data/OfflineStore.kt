package app.melodia.data

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import app.melodia.player.PlaybackService
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Скачанные треки — как в официальном приложении: только при подписке, хранятся во внутренней
 * памяти приложения (кэш Media3, не MP3-файлы), играют только здесь и удаляются при выходе
 * из аккаунта или если подписка закончилась.
 */
@OptIn(UnstableApi::class)
class OfflineStore(
    context: Context,
    private val http: OkHttpClient,
    private val resolveUrl: (trackId: String) -> String,
) {
    val cache = SimpleCache(File(context.filesDir, "offline"), NoOpCacheEvictor(), StandaloneDatabaseProvider(context))
    private val prefs = context.getSharedPreferences("offline", Context.MODE_PRIVATE)

    @Synchronized
    fun tracks(): List<Track> {
        val arr = JSONArray(prefs.getString(KEY, "[]"))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Track(
                id = o.getString("id"),
                title = o.optString("title"),
                artist = o.optString("artist"),
                coverUrl = o.optString("cover").ifBlank { null },
                durationMs = o.optLong("duration"),
                available = true,
                source = Source.YANDEX,
            )
        }
    }

    fun isSaved(id: String) = tracks().any { it.id == id }

    /** Блокирующий вызов: качает трек целиком в кэш. Вызывать в фоне. */
    fun download(t: Track) {
        if (isSaved(t.id)) return
        val upstream = ResolvingDataSource.Factory(OkHttpDataSource.Factory(http)) { spec ->
            spec.withUri(android.net.Uri.parse(resolveUrl(t.id)))
        }
        val source = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .createDataSource()
        CacheWriter(source, DataSpec(PlaybackService.trackUri(t.id)), null, null).cache()
        save(tracks() + t)
    }

    fun remove(id: String) {
        cache.removeResource(PlaybackService.trackUri(id).toString())
        save(tracks().filterNot { it.id == id })
    }

    fun clear() {
        cache.keys.toList().forEach(cache::removeResource)
        save(emptyList())
    }

    @Synchronized
    private fun save(list: List<Track>) {
        val arr = JSONArray()
        list.distinctBy { it.id }.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id); put("title", t.title); put("artist", t.artist)
                put("cover", t.coverUrl ?: ""); put("duration", t.durationMs)
            })
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    private companion object { const val KEY = "tracks" }
}
