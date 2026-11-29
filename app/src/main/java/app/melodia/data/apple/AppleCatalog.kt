package app.melodia.data.apple

import app.melodia.data.Album
import app.melodia.data.Artist
import app.melodia.data.SearchResult
import app.melodia.data.Source
import app.melodia.data.Track
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Открытый каталог Apple Music / iTunes (без ключа): чарты, поиск, альбомы, обложки.
 * Отсюда берутся только описания треков; звук играет официальный плеер YouTube.
 */
class AppleCatalog(private val http: OkHttpClient) {

    /** Топ песен страны (ru, us…). */
    fun topSongs(cc: String, limit: Int = 50): List<Track> {
        val ids = feedIds(cc, "songs", limit)
        return lookupSongs(ids, cc)
    }

    /** Популярные альбомы страны. */
    fun topAlbums(cc: String, limit: Int = 50): List<Album> {
        val ids = feedIds(cc, "albums", limit)
        if (ids.isEmpty()) return emptyList()
        return lookup("id=${ids.joinToString(",")}&country=$cc").filter { it.optString("collectionType") == "Album" || it.has("collectionId") }
            .filter { it.optString("wrapperType") == "collection" }.map(::album)
    }

    fun search(term: String, cc: String): SearchResult {
        val q = URLEncoder.encode(term, "UTF-8")
        val songs = get("https://itunes.apple.com/search?term=$q&media=music&entity=song&limit=50&country=$cc").results().map(::song)
        val albums = get("https://itunes.apple.com/search?term=$q&media=music&entity=album&limit=30&country=$cc").results().map(::album)
        val artists = get("https://itunes.apple.com/search?term=$q&media=music&entity=musicArtist&limit=20&country=$cc").results()
            .map { Artist(it.optLong("artistId").toString(), it.optString("artistName"), null) }
        // Обложка исполнителя — с его первого альбома из выдачи
        val artistCovers = albums.groupBy { it.artist }.mapValues { it.value.first().coverUrl }
        return SearchResult(
            tracks = songs,
            artists = artists.map { a -> a.copy(coverUrl = artistCovers[a.name]) },
            albums = albums,
            bestIsArtist = artists.firstOrNull()?.name?.equals(term.trim(), ignoreCase = true) == true,
        )
    }

    fun albumTracks(albumId: String, cc: String): List<Track> =
        lookup("id=$albumId&entity=song&country=$cc").filter { it.optString("wrapperType") == "track" }
            .sortedWith(compareBy({ it.optInt("discNumber") }, { it.optInt("trackNumber") })).map(::song)

    fun artistSongs(artistId: String, cc: String): List<Track> =
        lookup("id=$artistId&entity=song&limit=50&country=$cc").filter { it.optString("wrapperType") == "track" }.map(::song)

    fun artistAlbums(artistId: String, cc: String): List<Album> =
        lookup("id=$artistId&entity=album&limit=50&country=$cc").filter { it.optString("wrapperType") == "collection" }.map(::album)

    // ---------- разбор ----------

    private fun song(o: JSONObject) = Track(
        id = o.optLong("trackId").toString(),
        title = o.optString("trackName"),
        artist = o.optString("artistName"),
        coverUrl = art(o),
        durationMs = o.optLong("trackTimeMillis"),
        available = true,
        source = Source.APPLE,
        artistId = o.optLong("artistId").takeIf { it != 0L }?.toString(),
        albumId = o.optLong("collectionId").takeIf { it != 0L }?.toString(),
    )

    private fun album(o: JSONObject) = Album(
        id = o.optLong("collectionId").toString(),
        title = o.optString("collectionName"),
        artist = o.optString("artistName"),
        coverUrl = art(o),
        trackCount = o.optInt("trackCount"),
    )

    /** Обложка 600×600 вместо 100×100. */
    private fun art(o: JSONObject) = o.optString("artworkUrl100").ifBlank { null }
        ?.replace(Regex("/\\d+x\\d+(bb)?\\.(jpg|png)$"), "/600x600bb.jpg")

    private fun lookupSongs(ids: List<String>, cc: String): List<Track> {
        if (ids.isEmpty()) return emptyList()
        val byId = ids.chunked(150).flatMap { chunk ->
            lookup("id=${chunk.joinToString(",")}&country=$cc").filter { it.optString("wrapperType") == "track" }
        }.associateBy { it.optLong("trackId").toString() }
        return ids.mapNotNull { byId[it] }.map(::song) // порядок чарта сохраняем
    }

    /** id из RSS-ленты Apple (два адреса: новый и прежний). */
    private fun feedIds(cc: String, type: String, limit: Int): List<String> {
        for (host in listOf("rss.marketingtools.apple.com", "rss.applemarketingtools.com")) {
            val json = runCatching { get("https://$host/api/v2/$cc/music/most-played/$limit/$type.json") }.getOrNull() ?: continue
            val arr = json.optJSONObject("feed")?.optJSONArray("results") ?: continue
            val ids = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("id")?.ifBlank { null } }
            if (ids.isNotEmpty()) return ids
        }
        return emptyList()
    }

    private fun lookup(query: String): List<JSONObject> = get("https://itunes.apple.com/lookup?$query").results()

    private fun JSONObject.results(): List<JSONObject> {
        val arr = optJSONArray("results") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    }

    private fun get(url: String): JSONObject =
        http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw java.io.IOException("Apple: HTTP ${r.code}")
            JSONObject(r.body?.string().orEmpty())
        }
}
