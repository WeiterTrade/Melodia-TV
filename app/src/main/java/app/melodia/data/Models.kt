package app.melodia.data

/** Источник контента. Новые сервисы добавляются сюда и реализуют [MusicProvider]. */
enum class Source { YANDEX, APPLE }

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val coverUrl: String?,
    val durationMs: Long,
    val available: Boolean,
    val source: Source,
    val artistId: String? = null,
    val albumId: String? = null,
)

data class Playlist(
    val ownerUid: Long,
    val kind: Long,
    val title: String,
    val trackCount: Int,
    val coverUrl: String?,
)

data class Album(
    val id: String,
    val title: String,
    val artist: String,
    val coverUrl: String?,
    val trackCount: Int,
)

data class Artist(
    val id: String,
    val name: String,
    val coverUrl: String?,
)

data class ArtistPage(
    val artist: Artist,
    val popularTracks: List<Track>,
    val albums: List<Album>,
)

/** Полка на главной: заголовок и горизонтальный ряд карточек. */
data class HomeRow(val title: String, val items: List<HomeItem>, val allTracks: List<Track>? = null)

sealed interface HomeItem {
    data class PlaylistItem(val playlist: Playlist) : HomeItem
    data class AlbumItem(val album: Album) : HomeItem
    data class TrackItem(val track: Track, val queue: List<Track>, val index: Int) : HomeItem
}

data class SearchResult(
    val tracks: List<Track>,
    val artists: List<Artist>,
    val albums: List<Album>,
    val bestIsArtist: Boolean,
)

data class Account(
    val uid: Long,
    val displayName: String,
    val hasSubscription: Boolean,
)

/** Общий интерфейс музыкального сервиса — UI работает только с ним. */
interface MusicProvider {
    val source: Source
    fun account(): Account
    fun myWave(): List<Track>
    fun likedTracks(): List<Track>
    fun playlists(): List<Playlist>
    fun playlistTracks(playlist: Playlist): List<Track>
    fun search(query: String): List<Track>
    /** Прямая ссылка на поток для воспроизведения (выдаётся сервисом по правам аккаунта). */
    fun streamUrl(trackId: String): String
}

class ApiException(val code: Int, message: String) : Exception(message)
