package app.melodia.player

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.melodia.MelodiaApp
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.ConcurrentHashMap

/**
 * Фоновое воспроизведение. MediaSession даёт управление с пульта (кнопки Play/Pause/Next),
 * уведомление на телефоне и карточку «Сейчас играет» на Android TV.
 *
 * В очередь кладутся адреса вида ym://track/<id>; реальная ссылка на поток запрашивается
 * в момент начала воспроизведения, потому что ссылки Яндекса живут недолго.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private val urlCache = ConcurrentHashMap<String, Pair<String, Long>>()

    override fun onCreate() {
        super.onCreate()
        val app = application as MelodiaApp

        val resolving = ResolvingDataSource.Factory(OkHttpDataSource.Factory(app.http)) { spec ->
            if (spec.uri.scheme == SCHEME) {
                val id = spec.uri.lastPathSegment ?: error("Пустой id трека")
                val now = SystemClock.elapsedRealtime()
                val url = urlCache[id]?.takeIf { now - it.second < URL_TTL_MS }?.first
                    ?: app.yandex.streamUrl(id).also { urlCache[id] = it to now }
                spec.withUri(Uri.parse(url))
            } else spec
        }

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(
                    // Сначала ищем трек среди скачанных, иначе — поток из сети (в кэш не пишем)
                    CacheDataSource.Factory()
                        .setCache(app.offline.cache)
                        .setUpstreamDataSourceFactory(resolving)
                        .setCacheWriteDataSinkFactory(null)
                        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                )
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        session = MediaSession.Builder(this, player)
            .setCallback(object : MediaSession.Callback {
                // Контроллер передаёт только id и метаданные — восстанавливаем адрес здесь.
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> =
                    Futures.immediateFuture(
                        mediaItems.map { it.buildUpon().setUri(trackUri(it.mediaId)).build() }.toMutableList()
                    )
            })
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    companion object {
        const val SCHEME = "ym"
        private const val URL_TTL_MS = 10 * 60 * 1000L
        fun trackUri(id: String): Uri = Uri.parse("$SCHEME://track/$id")
    }
}
