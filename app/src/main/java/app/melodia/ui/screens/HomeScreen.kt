package app.melodia.ui.screens

import androidx.compose.foundation.layout.Arrangement
import app.melodia.ui.components.MediaCard
import app.melodia.ui.components.TileColors
import app.melodia.ui.components.ActionTile
import app.melodia.data.HomeRow
import app.melodia.data.HomeItem
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.melodia.ui.Load
import app.melodia.ui.MainViewModel
import app.melodia.ui.components.ErrorBox
import app.melodia.ui.components.FocusSurface
import app.melodia.ui.components.Loading
import app.melodia.ui.components.PlaylistCard
import app.melodia.ui.theme.LocalIsTv

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(vm: MainViewModel) {
    val tv = LocalIsTv.current
    when (val h = vm.home.value) {
        Load.Idle, Load.Loading -> Loading()
        is Load.Err -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f)) { ErrorBox(h.message) { vm.loadHome() } }
            // Без интернета можно слушать скачанное
            if (vm.offlineTracks.value.isNotEmpty()) {
                BigAction("Офлайн", Icons.Default.DownloadDone, Modifier.padding(bottom = 32.dp)) { vm.openDownloads() }
            }
        }
        is Load.Ok -> {
            val data = h.value
            val first = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(if (tv) 190.dp else 150.dp),
                contentPadding = PaddingValues(if (tv) 32.dp else 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Text("Привет, ${data.account.displayName}", style = MaterialTheme.typography.headlineSmall)
                        if (!data.account.hasSubscription) {
                            Text(
                                "Нужна подписка",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(Modifier.size(16.dp))
                        // Плитки: на телефоне — сеткой по две, на ТВ и планшете — в ряд
                        val tiles = buildList<Triple<String, ImageVector, Pair<List<androidx.compose.ui.graphics.Color>, () -> Unit>>> {
                            add(Triple("Моя волна", Icons.Default.GraphicEq, TileColors.Wave to { vm.playWave(); Unit }))
                            add(Triple("Мои треки", Icons.Default.Favorite, TileColors.Liked to { vm.openLiked() }))
                            add(Triple("Альбомы", Icons.Default.Album, TileColors.Albums to { vm.openAlbums() }))
                            add(Triple("Исполнители", Icons.Default.Person, TileColors.Artists to { vm.openArtists() }))
                            if (data.account.hasSubscription || vm.offlineTracks.value.isNotEmpty()) {
                                add(Triple("Офлайн", Icons.Default.DownloadDone, TileColors.Offline to { vm.openDownloads() }))
                            }
                        }
                        val narrow = !tv && androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600
                        if (narrow) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                tiles.chunked(2).forEachIndexed { r, pair ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        pair.forEachIndexed { c, (title, icon, cfg) ->
                                            ActionTile(title, icon, cfg.first,
                                                Modifier.weight(1f).then(if (r == 0 && c == 0) Modifier.focusRequester(first) else Modifier),
                                                onClick = cfg.second)
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                tiles.forEachIndexed { i, (title, icon, cfg) ->
                                    ActionTile(title, icon, cfg.first,
                                        Modifier.width(if (tv) 210.dp else 190.dp).then(if (i == 0) Modifier.focusRequester(first) else Modifier),
                                        onClick = cfg.second)
                                }
                            }
                        }
                    }
                }
                vm.homeRows().forEach { row ->
                    item(span = { GridItemSpan(maxLineSpan) }, key = "row:${row.title}") { Shelf(vm, row) }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("Мои плейлисты", style = MaterialTheme.typography.titleLarge)
                }
                items(data.playlists, key = { "${it.ownerUid}:${it.kind}" }) { p ->
                    PlaylistCard(p, onClick = { vm.openPlaylist(p) })
                }
            }
        }
    }
}

@Composable
private fun BigAction(title: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val tv = LocalIsTv.current
    FocusSurface(onClick, modifier) {
        Row(
            Modifier.padding(horizontal = 24.dp, vertical = if (tv) 22.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Горизонтальная полка: на ТВ листается стрелками влево/вправо. */
@Composable
private fun Shelf(vm: MainViewModel, row: HomeRow) {
    val tv = LocalIsTv.current
    val cardWidth = if (tv) 170.dp else 130.dp
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(row.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            row.allTracks?.let { all ->
                TextButton(onClick = { vm.openTracks("Чарт · Топ-${all.size}", all) }) { Text("Топ-${all.size}") }
            }
        }
        // Отступы внутри ряда, чтобы увеличенная карточка в фокусе и её рамка не обрезались по краям
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        ) {
            items(row.items.size) { i ->
                val modifier = Modifier.width(cardWidth)
                when (val item = row.items[i]) {
                    is HomeItem.PlaylistItem -> Box(modifier) {
                        MediaCard(item.playlist.title, "", item.playlist.coverUrl) { vm.openPlaylist(item.playlist) }
                    }
                    is HomeItem.AlbumItem -> Box(modifier) {
                        MediaCard(item.album.title, item.album.artist, item.album.coverUrl) { vm.openAlbum(item.album) }
                    }
                    is HomeItem.TrackItem -> Box(modifier) {
                        val prefix = if (row.allTracks != null) "${item.index + 1}. " else ""
                        MediaCard(prefix + item.track.title, item.track.artist, item.track.coverUrl) {
                            vm.play(item.queue, item.index)
                        }
                    }
                }
            }
        }
    }
}
