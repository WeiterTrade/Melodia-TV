package app.melodia.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.melodia.player.PlayerController
import app.melodia.ui.components.Cover
import app.melodia.ui.components.FocusSurface
import app.melodia.ui.components.formatTime
import app.melodia.ui.theme.LocalIsTv
import kotlinx.coroutines.delay

/** Обновляет позицию воспроизведения раз в полсекунды, пока трек играет. */
@Composable
fun TickWhilePlaying(player: PlayerController) {
    val playing = player.state.value.isPlaying
    LaunchedEffect(playing) {
        while (playing) {
            player.refresh()
            delay(500)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NowPlayingScreen(
    player: PlayerController,
    liked: Boolean = false,
    onLike: (() -> Unit)? = null,
    onMenu: (() -> Unit)? = null,
    onSpeed: (() -> Unit)? = null,
) {
    val s = player.state.value
    val tv = LocalIsTv.current
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { playFocus.requestFocus() } }
    TickWhilePlaying(player)

    val info: @Composable (Modifier) -> Unit = { m ->
        Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(s.title.ifBlank { "Ничего не играет" }, style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(s.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            s.error?.let { Text("Ошибка: $it", color = MaterialTheme.colorScheme.error) }
            LinearProgressIndicator(
                progress = { if (s.durationMs > 0) s.positionMs.toFloat() / s.durationMs else 0f },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(s.positionMs)); Text(formatTime(s.durationMs))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Ctl(Icons.Default.SkipPrevious, "Назад") { player.previous() }
                Ctl(Icons.Default.Replay10, "−10 с") { player.seekBy(-10_000) }
                FilledIconButton(
                    onClick = { player.togglePlay() },
                    modifier = Modifier.size(if (tv) 80.dp else 68.dp).focusRequester(playFocus),
                ) {
                    Icon(if (s.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        if (s.isPlaying) "Пауза" else "Играть", Modifier.size(40.dp))
                }
                Ctl(Icons.Default.Forward10, "+10 с") { player.seekBy(10_000) }
                Ctl(Icons.Default.SkipNext, "Вперёд") { player.next() }
            }
            // Сердечко и меню — отдельной строкой, чтобы кнопки помещались на узком экране телефона
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onLike != null && s.mediaId != null) {
                    IconButton(onClick = onLike, modifier = Modifier.size(52.dp)) {
                        Icon(
                            if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            if (liked) "Убрать из Моих треков" else "Добавить в Мои треки",
                            Modifier.size(30.dp),
                            tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                if (onSpeed != null) {
                    // Скорость чтения для аудиокниг
                    androidx.compose.material3.TextButton(onClick = onSpeed) {
                        Text(if (s.speed % 1f == 0f) "${s.speed.toInt()}×" else "${s.speed}×")
                    }
                }
                if (onMenu != null && s.mediaId != null) {
                    Ctl(Icons.Default.MoreVert, "Меню трека") { onMenu() }
                }
            }
        }
    }

    if (tv) {
        // Горизонтальная раскладка для экрана 16:9
        Row(
            Modifier.fillMaxSize().padding(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(48.dp),
        ) {
            Cover(s.artworkUrl, Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true).menuOnLongPress(onMenu))
            info(Modifier.weight(1f))
        }
    } else {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Cover(s.artworkUrl, Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f).menuOnLongPress(onMenu))
            Spacer(Modifier.size(24.dp))
            info(Modifier.widthIn(max = 480.dp))
        }
    }
}

@Composable
private fun Ctl(icon: ImageVector, label: String, size: Dp = 52.dp, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(size)) { Icon(icon, label, Modifier.size(32.dp)) }
}

/** Компактная полоса «Сейчас играет» внизу экрана. */
@Composable
fun MiniPlayer(player: PlayerController, onOpen: () -> Unit) {
    val s = player.state.value
    if (!s.hasMedia) return
    FocusSurface(onOpen, Modifier.fillMaxWidth().padding(8.dp)) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(s.artworkUrl, Modifier.size(48.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(s.artist, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { player.togglePlay() }) {
                Icon(if (s.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null)
            }
        }
    }
}

/** Долгое нажатие на обложку открывает меню трека (на телефоне). */
@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.menuOnLongPress(onMenu: (() -> Unit)?): Modifier =
    if (onMenu == null) this else this.combinedClickable(onClick = {}, onLongClick = onMenu)
