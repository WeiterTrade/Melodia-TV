package app.melodia.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Favorite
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

@Composable
fun HomeScreen(vm: MainViewModel) {
    val tv = LocalIsTv.current
    when (val h = vm.home.value) {
        Load.Idle, Load.Loading -> Loading()
        is Load.Err -> ErrorBox(h.message) { vm.loadHome() }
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
                                "Без подписки Плюс Яндекс отдаёт только фрагменты треков.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(Modifier.size(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            BigAction("Моя волна", Icons.Default.GraphicEq, Modifier.focusRequester(first)) { vm.playWave() }
                            BigAction("Мне нравится", Icons.Default.Favorite) { vm.openLiked() }
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("Плейлисты", style = MaterialTheme.typography.titleLarge)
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
