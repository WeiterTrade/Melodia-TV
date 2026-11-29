package app.melodia.data.yandex

import app.melodia.data.Account
import app.melodia.data.Album
import app.melodia.data.Artist
import app.melodia.data.ArtistPage
import app.melodia.data.HomeItem
import app.melodia.data.HomeRow
import app.melodia.data.ApiException
import app.melodia.data.MusicProvider
import app.melodia.data.Playlist
import app.melodia.data.SearchResult
import app.melodia.data.Source
import app.melodia.data.Track
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Клиент Яндекс Музыки, работающий от имени аккаунта пользователя.
 * Всё, что доступно, определяет сервер Яндекса по подписке аккаунта —
 * без подписки сервер отдаёт только фрагменты треков, и приложение это никак не обходит.
 */
class YandexProvider(
    private val http: OkHttpClient,
    private val token: () -> String?,
) : MusicProvider {

    override val source = Source.YANDEX

    @Volatile private var cachedAccount: Account? = null

    fun resetSession() { cachedAccount = null }

    override fun account(): Account {
        cachedAccount?.let { return it }
        val result = get("/account/status").getJSONObject("result")
        val acc = result.getJSONObject("account")
        val name = acc.optString("displayName").ifBlank { acc.optString("login") }
        val hasPlus = result.optJSONObject("plus")?.optBoolean("hasPlus") ?: false
        return Account(acc.getLong("uid"), name, hasPlus).also { cachedAccount = it }
    }

    override fun myWave(): List<Track> {
        val seq = get("/rotor/station/user:onyourwave/tracks?settings2=true")
            .getJSONObject("result").optJSONArray("sequence") ?: JSONArray()
        return seq.objects().mapNotNull { it.optJSONObject("track")?.let(::parseTrack) }
    }

    override fun likedTracks(): List<Track> {
        val ids = likedItems().take(MAX_LIKED).map { o ->
            val album = o.optString("albumId")
            if (album.isNotBlank()) "${o.getString("id")}:$album" else o.getString("id")
        }
        return tracksByIds(ids)
    }

    /** id всех лайкнутых треков — чтобы рисовать сердечки. */
    fun likedTrackIds(): Set<String> = likedItems().map { it.optString("id") }.toSet()

    private fun likedItems(): List<JSONObject> {
        val uid = account().uid
        return (get("/users/$uid/likes/tracks")
            .getJSONObject("result").getJSONObject("library").optJSONArray("tracks") ?: JSONArray()).objects()
    }

    /** Поставить или снять «нравится» — синхронизируется с аккаунтом Яндекса. */
    fun setLiked(trackId: String, liked: Boolean) {
        val uid = account().uid
        post("/users/$uid/likes/tracks/${if (liked) "add-multiple" else "remove"}", mapOf("track-ids" to trackId))
    }

    fun likedAlbums(): List<Album> {
        val uid = account().uid
        val arr = get("/users/$uid/likes/albums?rich=true").optJSONArray("result") ?: JSONArray()
        return arr.objects().mapNotNull { it.optJSONObject("album") ?: it }.filterNot(::isAudiobook).map(::parseAlbum)
    }

    fun likedArtists(): List<Artist> {
        val uid = account().uid
        val arr = get("/users/$uid/likes/artists?with-timestamps=false").optJSONArray("result") ?: JSONArray()
        return arr.objects().map { it.optJSONObject("artist") ?: it }.map(::parseArtist)
    }

    fun artistPage(artistId: String): ArtistPage {
        val res = get("/artists/$artistId/brief-info").getJSONObject("result")
        return ArtistPage(
            artist = parseArtist(res.getJSONObject("artist")),
            popularTracks = (res.optJSONArray("popularTracks") ?: JSONArray()).objects().mapNotNull(::parseTrack),
            albums = (res.optJSONArray("albums") ?: JSONArray()).objects().map(::parseAlbum),
        )
    }

    private fun parseArtist(o: JSONObject): Artist {
        val cover = o.optJSONObject("cover")?.optString("uri")?.takeIf { it.isNotBlank() }
            ?: o.optString("ogImage").takeIf { it.isNotBlank() }
        return Artist(o.optString("id"), o.optString("name"), cover?.let(::coverUrl))
    }

    override fun playlists(): List<Playlist> {
        val uid = account().uid
        val arr = get("/users/$uid/playlists/list").optJSONArray("result") ?: JSONArray()
        return arr.objects().map { parsePlaylist(it, uid) }
    }

    private fun parsePlaylist(o: JSONObject, defaultUid: Long) = Playlist(
        ownerUid = o.optJSONObject("owner")?.optLong("uid")?.takeIf { it != 0L } ?: o.optLong("uid", defaultUid),
        kind = o.optLong("kind"),
        title = o.optString("title"),
        trackCount = o.optInt("trackCount"),
        coverUrl = playlistCover(o),
    )

    // ---------- полки главной страницы ----------

    /** Плейлисты, собранные Яндексом лично для вас (Премьера, Дежавю, Плейлист дня и др.). */
    fun personalPlaylists(): HomeRow? {
        val blocks = get("/landing3?blocks=personalplaylists").getJSONObject("result").optJSONArray("blocks") ?: return null
        val items = blocks.objects().flatMap { b -> (b.optJSONArray("entities") ?: JSONArray()).objects() }
            .mapNotNull { e -> e.optJSONObject("data")?.let { it.optJSONObject("data") ?: it } }
            .filter { it.has("kind") }
            .map { HomeItem.PlaylistItem(parsePlaylist(it, account().uid)) }
        return if (items.isEmpty()) null else HomeRow("Собрано для вас", items)
    }

    fun newReleases(): HomeRow? {
        val ids = get("/landing3/new-releases").getJSONObject("result").optJSONArray("newReleases") ?: return null
        val list = (0 until minOf(ids.length(), 20)).map { ids.get(it).toString() }
        if (list.isEmpty()) return null
        val albums = (post("/albums", mapOf("album-ids" to list.joinToString(","))).optJSONArray("result") ?: JSONArray())
            .objects().map(::parseAlbum)
        return HomeRow("Новые релизы", albums.map { HomeItem.AlbumItem(it) })
    }

    fun newPlaylists(): HomeRow? {
        val arr = get("/landing3/new-playlists").getJSONObject("result").optJSONArray("newPlaylists") ?: return null
        val ids = arr.objects().take(15).map { "${it.optLong("uid")}:${it.optLong("kind")}" }
        if (ids.isEmpty()) return null
        val pls = (post("/playlists/list", mapOf("playlistIds" to ids.joinToString(","))).optJSONArray("result") ?: JSONArray())
            .objects().map { parsePlaylist(it, 0) }
        return HomeRow("Новые плейлисты", pls.map { HomeItem.PlaylistItem(it) })
    }

    /** Чарт: первые 10 треков на полке, все 100 — по кнопке. */
    fun chart(): HomeRow? {
        val chart = get("/landing3/chart").getJSONObject("result").optJSONObject("chart") ?: return null
        val tracks = (chart.optJSONArray("tracks") ?: JSONArray()).objects()
            .mapNotNull { it.optJSONObject("track")?.let(::parseTrack) }
        if (tracks.isEmpty()) return null
        return HomeRow("Чарт", tracks.take(10).mapIndexed { i, t -> HomeItem.TrackItem(t, tracks, i) }, allTracks = tracks)
    }

    override fun playlistTracks(playlist: Playlist): List<Track> {
        val res = get("/users/${playlist.ownerUid}/playlists/${playlist.kind}?rich-tracks=true")
            .getJSONObject("result")
        val items = res.optJSONArray("tracks") ?: JSONArray()
        return items.objects().mapNotNull { it.optJSONObject("track")?.let(::parseTrack) }
    }

    override fun search(query: String): List<Track> {
        val q = URLEncoder.encode(query, "UTF-8")
        val res = get("/search?text=$q&type=track&page=0").optJSONObject("result")
        val results = res?.optJSONObject("tracks")?.optJSONArray("results") ?: JSONArray()
        return results.objects().mapNotNull(::parseTrack)
    }

    // ---------- аудиокниги (альбомы каталога Яндекс Музыки с типом audiobook) ----------

    fun likedAudiobooks(): List<Album> {
        val uid = account().uid
        val arr = get("/users/$uid/likes/albums?rich=true").optJSONArray("result") ?: JSONArray()
        return arr.objects().mapNotNull { it.optJSONObject("album") ?: it }.filter(::isAudiobook).map(::parseAlbum)
    }

    /**
     * Поиск аудиокниг. Яндекс может отдавать книги в разных разделах ответа и по-разному
     * их помечать, поэтому собираем альбомы из всех разделов поиска, оставляем похожие
     * на книги, а если таких нет — показываем все найденные альбомы.
     */
    fun searchAudiobooks(query: String): List<Album> {
        val q = URLEncoder.encode(query, "UTF-8")
        val found = LinkedHashMap<String, Pair<JSONObject, Boolean>>() // id -> (альбом, из «книжного» раздела)
        for (type in listOf("all", "album", "audiobook")) {
            val res = runCatching { get("/search?text=$q&type=$type&page=0").optJSONObject("result") }.getOrNull() ?: continue
            val keys = res.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val section = res.optJSONObject(key) ?: continue
                val bookSection = key.contains("book", ignoreCase = true)
                val items = section.optJSONArray("results") ?: continue
                items.objects().forEach { raw ->
                    val o = raw.optJSONObject("album") ?: raw
                    if (o.has("trackCount") || bookSection) {
                        val id = o.optString("id")
                        if (id.isNotBlank()) found[id] = o to (bookSection || (found[id]?.second ?: false))
                    }
                }
            }
        }
        val books = found.values.filter { (o, fromBookSection) -> fromBookSection || isAudiobook(o) }
        return (books.ifEmpty { found.values.toList() }).map { parseAlbum(it.first) }
    }

    /** Главы книги — это треки альбома, по всем томам по порядку. */
    fun albumTracks(albumId: String): List<Track> {
        val volumes = get("/albums/$albumId/with-tracks").getJSONObject("result").optJSONArray("volumes") ?: JSONArray()
        return (0 until volumes.length()).flatMap { v ->
            volumes.optJSONArray(v)?.objects().orEmpty().mapNotNull(::parseTrack)
        }
    }

    /** Признаки книги в разных полях ответа: тип, метатип, жанр. */
    private fun isAudiobook(o: JSONObject): Boolean {
        val marks = listOf("type", "metaType", "albumType", "contentType", "genre")
            .map { o.optString(it).lowercase() }
        return marks.any { m ->
            "book" in m || "audiobook" in m || "fiction" in m || "literature" in m || "litres" in m
        }
    }

    private fun parseAlbum(o: JSONObject) = Album(
        id = o.optString("id"),
        title = o.optString("title"),
        artist = o.optJSONArray("artists")?.objects()?.joinToString(", ") { it.optString("name") }.orEmpty(),
        coverUrl = o.optString("coverUri").takeIf { it.isNotBlank() }?.let(::coverUrl),
        trackCount = o.optInt("trackCount"),
    )

    // ---------- импорт плейлиста ----------

    /** Создаёт приватный плейлист в аккаунте и добавляет в него треки. */
    fun createPlaylistWith(title: String, tracks: List<Track>): Playlist {
        val uid = account().uid
        val created = post("/users/$uid/playlists/create", mapOf("title" to title, "visibility" to "private"))
            .getJSONObject("result")
        val kind = created.getLong("kind")
        var revision = created.optInt("revision", 1)
        // Добавляем порциями, чтобы не упереться в ограничения запроса
        tracks.filter { it.albumId != null }.chunked(100).forEach { chunk ->
            val items = JSONArray()
            chunk.forEach { items.put(JSONObject().put("id", it.id).put("albumId", it.albumId)) }
            val diff = JSONArray().put(JSONObject().put("op", "insert").put("at", 0).put("tracks", items))
            val res = post(
                "/users/$uid/playlists/$kind/change-relative",
                mapOf("diff" to diff.toString(), "revision" to revision.toString()),
            ).getJSONObject("result")
            revision = res.optInt("revision", revision + 1)
        }
        return parsePlaylist(created, uid)
    }

    /** Лучшее совпадение для строки «Исполнитель — Название». */
    fun findTrack(line: String): Track? {
        val q = URLEncoder.encode(line, "UTF-8")
        val r = get("/search?text=$q&type=track&page=0").optJSONObject("result")
        return (r?.optJSONObject("tracks")?.optJSONArray("results") ?: JSONArray()).objects()
            .firstNotNullOfOrNull(::parseTrack)
    }

    /** Поиск сразу по трекам, исполнителям и альбомам. */
    fun searchAll(query: String): SearchResult {
        val q = URLEncoder.encode(query, "UTF-8")
        val r = get("/search?text=$q&type=all&page=0").optJSONObject("result") ?: JSONObject()
        fun section(name: String) = (r.optJSONObject(name)?.optJSONArray("results") ?: JSONArray()).objects()
        return SearchResult(
            tracks = section("tracks").mapNotNull(::parseTrack),
            artists = section("artists").map(::parseArtist),
            albums = section("albums").map(::parseAlbum),
            bestIsArtist = r.optJSONObject("best")?.optString("type") == "artist",
        )
    }

    override fun streamUrl(trackId: String): String {
        val variants = get("/tracks/$trackId/download-info").getJSONArray("result").objects()
        val best = variants.filter { it.optString("codec") == "mp3" }
            .maxByOrNull { it.optInt("bitrateInKbps") }
            ?: throw ApiException(404, "Нет доступного потока для трека $trackId")

        // Сервер возвращает XML с адресом хранилища; из него собирается ссылка на поток.
        val xml = http.newCall(Request.Builder().url(best.getString("downloadInfoUrl")).build())
            .execute().use { r ->
                if (!r.isSuccessful) throw ApiException(r.code, "download-info: HTTP ${r.code}")
                r.body?.string().orEmpty()
            }
        val host = xml.tag("host")
        val path = xml.tag("path")
        val ts = xml.tag("ts")
        val s = xml.tag("s")
        val sign = md5(SIGN_SALT + path.removePrefix("/") + s)
        return "https://$host/get-mp3/$sign/$ts$path"
    }

    // ---------- helpers ----------

    private fun tracksByIds(ids: List<String>): List<Track> =
        ids.chunked(100).flatMap { chunk ->
            val arr = post("/tracks", mapOf("track-ids" to chunk.joinToString(",")))
                .optJSONArray("result") ?: JSONArray()
            arr.objects().mapNotNull(::parseTrack)
        }

    private fun parseTrack(o: JSONObject): Track? {
        val id = o.optString("id").ifBlank { return null }
        val artists = o.optJSONArray("artists")?.objects()?.joinToString(", ") { it.optString("name") }.orEmpty()
        return Track(
            id = id,
            title = o.optString("title"),
            artist = artists,
            coverUrl = o.optString("coverUri").takeIf { it.isNotBlank() }?.let(::coverUrl),
            durationMs = o.optLong("durationMs"),
            available = o.optBoolean("available", true),
            source = Source.YANDEX,
            artistId = o.optJSONArray("artists")?.optJSONObject(0)?.optString("id")?.ifBlank { null },
            albumId = o.optJSONArray("albums")?.optJSONObject(0)?.optString("id")?.ifBlank { null },
        )
    }

    private fun playlistCover(o: JSONObject): String? {
        val cover = o.optJSONObject("cover")
        val uri = cover?.optString("uri")?.takeIf { it.isNotBlank() }
            ?: cover?.optJSONArray("itemsUri")?.optString(0)?.takeIf { it.isNotBlank() }
            ?: o.optString("ogImage").takeIf { it.isNotBlank() }
        return uri?.let(::coverUrl)
    }

    private fun coverUrl(uri: String) = "https://" + uri.replace("%%", "300x300")

    private fun get(path: String) = request(Request.Builder().url(BASE + path))

    private fun post(path: String, form: Map<String, String>): JSONObject {
        val body = FormBody.Builder().apply { form.forEach { (k, v) -> add(k, v) } }.build()
        return request(Request.Builder().url(BASE + path).post(body))
    }

    private fun request(builder: Request.Builder): JSONObject {
        token()?.let { builder.header("Authorization", "OAuth $it") }
        builder.header("Accept-Language", "ru")
        http.newCall(builder.build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw ApiException(r.code, "HTTP ${r.code}: ${text.take(200)}")
            return JSONObject(text)
        }
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

    private fun String.tag(name: String): String =
        Regex("<$name>(.*?)</$name>").find(this)?.groupValues?.get(1)
            ?: throw ApiException(500, "В ответе нет поля $name")

    private fun md5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val BASE = "https://api.music.yandex.net"
        const val SIGN_SALT = "XGRlBW9FXlekgbPrRHuSiA"
        const val MAX_LIKED = 500
    }
}
