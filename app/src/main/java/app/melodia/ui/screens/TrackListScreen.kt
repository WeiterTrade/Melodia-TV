package app.melodia.ui.screens

import androidx.compose.foundation.layout.Arrangement
import app.melodia.ui.components.MediaCard
import androidx.compose.material3.TabRow
import androidx.compose.material3.Tab
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.melodia.data.Track
import app.melodia.ui.Load
import app.melodia.ui.MainViewModel
import app.melodia.ui.components.ErrorBox
import app.melodia.ui.components.Loading
import app.melodia.ui.components.TrackRow
import app.melodia.ui.theme.LocalIsTv

@Composable
fun TrackListScreen(vm: MainViewModel, title: String) {
    when (val s = vm.trackList.value) {
        Load.Idle, Load.Loading -> Loading()
        is Load.Err -> ErrorBox(s.message)
        is Load.Ok -> {
            val first = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
            val book = vm.listBook.value
            val progress = book?.let { vm.progressFor(it.id) }
            val playAt: (Int) -> Unit = { i -> if (book != null) vm.playBook(book, s.value, i) else vm.play(s.value, i) }
            Tracks(
                tracks = s.value,
                header = {
                    Text(title, style = MaterialTheme.typography.headlineSmall)
                    if (progress != null) {
                        Text(
                            "Вы остановились: глава ${progress.chapterIndex + 1} из ${s.value.size}, " +
                                app.melodia.ui.components.formatTime(progress.positionMs),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (book != null && progress != null) {
                            Button(onClick = { vm.resumeBook(progress) }, Modifier.focusRequester(first)) {
                                Icon(Icons.Default.PlayArrow, null); Text(" Продолжить")
                            }
                            OutlinedButton(onClick = { vm.playBook(book, s.value, 0) }) { Text("С начала") }
                        } else Button(onClick = { playAt(0) }, Modifier.focusRequester(first)) {
                            Icon(Icons.Default.PlayArrow, null); Text(if (book != null) " Слушать" else " Слушать")
                        }
                        if (book == null) OutlinedButton(onClick = { vm.play(s.value, 0, shuffle = true) }) {
                            Icon(Icons.Default.Shuffle, null); Text(" Перемешать")
                        }
                        if (vm.hasSubscription) {
                            OutlinedButton(onClick = { vm.download(s.value) }) {
                                Icon(Icons.Default.Download, null); Text(" Загрузить")
                            }
                        }
                    }
                },
                onClick = playAt,
                liked = vm.likedIds.value,
                onLike = vm::toggleLike,
                onMenu = vm::showMenu,
            )
        }
    }
}

/** Скачанные треки: играют без интернета, удаляются кнопкой справа от трека. */
@Composable
fun DownloadsScreen(vm: MainViewModel) {
    val tracks = vm.offlineTracks.value
    Tracks(
        tracks = tracks,
        header = {
            Text("Офлайн", style = MaterialTheme.typography.headlineSmall)
            if (tracks.isEmpty()) {
                Text(
                    "Здесь пока пусто. Откройте плейлист или «Мои треки» и нажмите «Загрузить».",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { vm.play(tracks, 0) }) { Icon(Icons.Default.PlayArrow, null); Text(" Слушать") }
                    OutlinedButton(onClick = { vm.play(tracks, 0, shuffle = true) }) {
                        Icon(Icons.Default.Shuffle, null); Text(" Перемешать")
                    }
                }
            }
        },
        onClick = { i -> vm.play(tracks, i) },
        liked = vm.likedIds.value,
        onLike = vm::toggleLike,
        onRemove = { id -> vm.removeDownload(id) },
        onMenu = vm::showMenu,
    )
}

@Composable
fun SearchScreen(vm: MainViewModel) {
    val tv = LocalIsTv.current
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf(0) }
    val results = vm.searchResults.value
    // Если лучший результат — исполнитель, сразу показываем вкладку исполнителей
    LaunchedEffect(results) { if (results is Load.Ok) tab = if (results.value.bestIsArtist) 1 else 0 }

    Column(Modifier.fillMaxSize().padding(if (tv) 32.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Трек, исполнитель или альбом") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.search(query) }),
            modifier = Modifier.fillMaxWidth(),
        )
        when (results) {
            Load.Idle -> {}
            Load.Loading -> Loading()
            is Load.Err -> Text(results.message, color = MaterialTheme.colorScheme.error)
            is Load.Ok -> {
                val r = results.value
                val tabs = listOf("Треки · ${r.tracks.size}", "Исполнители · ${r.artists.size}", "Альбомы · ${r.albums.size}")
                TabRow(selectedTabIndex = tab) {
                    tabs.forEachIndexed { i, title ->
                        Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title) })
                    }
                }
                when (tab) {
                    0 -> if (r.tracks.isEmpty()) Text("Треки не найдены") else Tracks(
                        tracks = r.tracks,
                        header = {},
                        onClick = { i -> vm.play(r.tracks, i) },
                        liked = vm.likedIds.value,
                        onLike = vm::toggleLike,
                        onMenu = vm::showMenu,
                        padding = 0.dp,
                    )
                    1 -> CardGrid(r.artists.size, "Исполнители не найдены") { i ->
                        val a = r.artists[i]
                        MediaCard(a.name, "", a.coverUrl, round = true) { vm.openArtist(a) }
                    }
                    else -> CardGrid(r.albums.size, "Альбомы не найдены") { i ->
                        val a = r.albums[i]
                        MediaCard(a.title, a.artist, a.coverUrl) { vm.openAlbum(a) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardGrid(count: Int, emptyText: String, card: @Composable (Int) -> Unit) {
    if (count == 0) {
        Text(emptyText, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val tv = LocalIsTv.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (tv) 170.dp else 130.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(count) { i -> card(i) }
    }
}

@Composable
private fun Tracks(
    tracks: List<Track>,
    header: @Composable () -> Unit,
    onClick: (Int) -> Unit,
    liked: Set<String>,
    onLike: (String) -> Unit,
    onRemove: ((String) -> Unit)? = null,
    onMenu: ((Track) -> Unit)? = null,
    padding: androidx.compose.ui.unit.Dp? = null,
) {
    val tv = LocalIsTv.current
    LazyColumn(
        contentPadding = PaddingValues(padding ?: if (tv) 32.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { header() } }
        itemsIndexed(tracks, key = { i, t -> "$i:${t.id}" }) { i, t ->
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                TrackRow(t, onClick = { onClick(i) }, Modifier.weight(1f), liked = t.id in liked, onLike = { onLike(t.id) },
                    onLongClick = onMenu?.let { m -> { m(t) } })
                if (onRemove != null) {
                    androidx.compose.material3.IconButton(onClick = { onRemove(t.id) }) {
                        Icon(Icons.Default.Delete, "Убрать из офлайна")
                    }
                }
            }
        }
    }
}
