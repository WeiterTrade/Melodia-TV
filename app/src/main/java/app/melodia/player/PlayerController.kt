package app.melodia.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.melodia.data.Track

data class PlayerUiState(
    val hasMedia: Boolean = false,
    val mediaId: String? = null,
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val artworkUrl: String? = null,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val speed: Float = 1f,
    val error: String? = null,
)

/** Связь UI с [PlaybackService] через MediaController. */
class PlayerController(context: Context) {

    val state = mutableStateOf(PlayerUiState())
    private var controller: MediaController? = null
    private var pending: (() -> Unit)? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()
    }

    private val future = MediaController.Builder(
        context,
        SessionToken(context, ComponentName(context, PlaybackService::class.java)),
    ).buildAsync().also { f ->
        f.addListener({
            controller = f.get().also { it.addListener(listener) }
            pending?.invoke()
            pending = null
            refresh()
        }, ContextCompat.getMainExecutor(context))
    }

    fun play(tracks: List<Track>, startIndex: Int = 0, startPositionMs: Long = 0, speed: Float = 1f) {
        val playable = tracks.filter { it.available }
        if (playable.isEmpty()) return
        val start = playable.indexOfFirst { it.id == tracks.getOrNull(startIndex)?.id }.coerceAtLeast(0)
        val items = playable.map { t ->
            MediaItem.Builder()
                .setMediaId(t.id)
                .setUri(PlaybackService.trackUri(t.id))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(t.title)
                        .setArtist(t.artist)
                        .setArtworkUri(t.coverUrl?.let(Uri::parse))
                        .build()
                )
                .build()
        }
        withController {
            it.setMediaItems(items, start, startPositionMs)
            it.setPlaybackSpeed(speed)
            it.prepare()
            it.play()
        }
    }

    fun setSpeed(speed: Float) = withController { it.setPlaybackSpeed(speed) }

    fun pause() = withController { it.pause() }

    fun togglePlay() = withController { if (it.isPlaying) it.pause() else it.play() }
    fun next() = withController { it.seekToNextMediaItem() }
    fun previous() = withController { it.seekToPreviousMediaItem() }
    fun seekBy(deltaMs: Long) = withController {
        it.seekTo((it.currentPosition + deltaMs).coerceIn(0, maxOf(it.duration, 0)))
    }

    fun refresh() {
        val c = controller ?: return
        val md = c.mediaMetadata
        state.value = PlayerUiState(
            hasMedia = c.mediaItemCount > 0,
            mediaId = c.currentMediaItem?.mediaId,
            isPlaying = c.isPlaying,
            title = md.title?.toString().orEmpty(),
            artist = md.artist?.toString().orEmpty(),
            artworkUrl = md.artworkUri?.toString(),
            positionMs = c.currentPosition,
            durationMs = maxOf(c.duration, 0),
            speed = c.playbackParameters.speed,
            error = c.playerError?.message,
        )
    }

    fun release() {
        MediaController.releaseFuture(future)
        controller = null
    }

    private fun withController(block: (MediaController) -> Unit) {
        controller?.let(block) ?: run { pending = { controller?.let(block) } }
    }
}
