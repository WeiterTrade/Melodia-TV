package app.melodia.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import app.melodia.ui.Load
import app.melodia.ui.MainViewModel
import app.melodia.ui.components.ErrorBox
import app.melodia.ui.components.Loading
import app.melodia.ui.components.MediaCard
import app.melodia.ui.components.TrackRow
import app.melodia.ui.theme.LocalIsTv

@Composable
private fun Grid(content: LazyGridScope.() -> Unit) {
    val tv = LocalIsTv.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (tv) 170.dp else 140.dp),
        contentPadding = PaddingValues(if (tv) 32.dp else 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

private fun LazyGridScope.header(text: String) {
    item(span = { GridItemSpan(maxLineSpan) }) { Text(text, style = MaterialTheme.typography.headlineSmall) }
}

private fun LazyGridScope.empty(text: String) {
    item(span = { GridItemSpan(maxLineSpan) }) { Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
fun AlbumsScreen(vm: MainViewModel) {
    when (val s = vm.albums.value) {
        Load.Idle, Load.Loading -> Loading()
        is Load.Err -> ErrorBox(s.message)
        is Load.Ok -> Grid {
            header("Альбомы")
            if (s.value.isEmpty()) empty("Нет сохранённых альбомов")
            items(s.value, key = { it.id }) { a -> MediaCard(a.title, a.artist, a.coverUrl) { vm.openAlbum(a) } }
        }
    }
}

@Composable
fun ArtistsScreen(vm: MainViewModel) {
    when (val s = vm.artists.value) {
        Load.Idle, Load.Loading -> Loading()
        is Load.Err -> ErrorBox(s.message)
        is Load.Ok -> Grid {
            header("Исполнители")
            if (s.value.isEmpty()) empty("Нет сохранённых исполнителей")
            items(s.value, key = { it.id }) { a -> MediaCard(a.name, "", a.coverUrl, round = true) { vm.openArtist(a) } }
        }
    }
}

@Composable
fun ArtistScreen(vm: MainViewModel, name: String) {
    when (val s = vm.artistPage.value) {
        Load.Idle, Load.Loading -> Loading()
        is Load.Err -> ErrorBox(s.message)
        is Load.Ok -> {
            val page = s.value
            val first = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
            Grid {
                header(page.artist.name.ifBlank { name })
                if (page.popularTracks.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Button(onClick = { vm.play(page.popularTracks, 0) }, Modifier.focusRequester(first)) {
                            Icon(Icons.Default.PlayArrow, null); Text(" Слушать популярное")
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) { Text("Популярные треки", style = MaterialTheme.typography.titleLarge) }
                    itemsIndexed(page.popularTracks.take(10), key = { i, t -> "t$i:${t.id}" }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { i, t ->
                        TrackRow(
                            t, onClick = { vm.play(page.popularTracks, i) },
                            liked = t.id in vm.likedIds.value, onLike = { vm.toggleLike(t.id) }, onLongClick = { vm.showMenu(t) },
                        )
                    }
                }
                if (page.albums.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { Text("Альбомы", style = MaterialTheme.typography.titleLarge) }
                    items(page.albums, key = { "a:${it.id}" }) { a -> MediaCard(a.title, "", a.coverUrl) { vm.openAlbum(a) } }
                }
            }
        }
    }
}
