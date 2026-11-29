package app.melodia.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.melodia.ui.MainViewModel

/** Меню действий с треком: открывается долгим нажатием, кнопкой «Меню» на пульте или «⋮» в плеере. */
@Composable
fun TrackMenu(vm: MainViewModel) {
    val t = vm.menuTrack.value ?: return
    val close = { vm.showMenu(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(t.id) { runCatching { first.requestFocus() } }
    val liked = t.id in vm.likedIds.value
    val downloaded = vm.offlineTracks.value.any { it.id == t.id }

    AlertDialog(
        onDismissRequest = close,
        title = { Text(t.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t.artist, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.size(8.dp))
                Action(
                    if (liked) "Убрать из Моих треков" else "Добавить в Мои треки",
                    if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    Modifier.focusRequester(first),
                ) { vm.toggleLike(t.id); close() }
                if (t.artistId != null) {
                    Action("Перейти к исполнителю", Icons.Default.Person) {
                        close(); vm.openArtistById(t.artistId, t.artist)
                    }
                }
                if (t.albumId != null) {
                    Action("Перейти к альбому", Icons.Default.Album) {
                        close(); vm.openAlbumById(t.albumId, t.title)
                    }
                }
                if (vm.hasSubscription && !downloaded) {
                    Action("Сохранить офлайн", Icons.Default.Download) { vm.download(listOf(t)); close() }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Закрыть") } },
    )
}

@Composable
private fun Action(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null)
            Spacer(Modifier.size(12.dp))
            Text(label)
        }
    }
}
