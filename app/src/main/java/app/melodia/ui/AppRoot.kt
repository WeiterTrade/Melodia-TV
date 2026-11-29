package app.melodia.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import app.melodia.ui.screens.AccountsScreen
import app.melodia.ui.screens.AlbumsScreen
import app.melodia.ui.screens.ArtistScreen
import app.melodia.ui.screens.ArtistsScreen
import app.melodia.ui.screens.DownloadsScreen
import app.melodia.ui.screens.ImportScreen
import app.melodia.ui.screens.AppleListScreen
import app.melodia.ui.screens.YouTubePlayerScreen
import app.melodia.ui.screens.YouTubeScreen
import app.melodia.ui.screens.BooksScreen
import app.melodia.ui.screens.HomeScreen
import app.melodia.ui.screens.LoginScreen
import app.melodia.ui.screens.MiniPlayer
import app.melodia.ui.screens.NowPlayingScreen
import app.melodia.ui.screens.SearchScreen
import app.melodia.ui.screens.StartScreen
import app.melodia.ui.screens.YouTubeKeySetup
import app.melodia.ui.screens.TrackListScreen
import app.melodia.ui.screens.TrackMenu
import app.melodia.ui.theme.LocalIsTv

private data class Tab(val screen: Screen, val label: String, val icon: ImageVector)

private val allTabs = listOf(
    Tab(Screen.Home, "Главная", Icons.Default.Home),
    Tab(Screen.Search, "Поиск", Icons.Default.Search),
    Tab(Screen.Books, "Книги", Icons.Default.MenuBook),
    Tab(Screen.YouTube, "YouTube", Icons.Default.SmartDisplay),
    Tab(Screen.Accounts, "Профиль", Icons.Default.AccountCircle),
)

/**
 * Корневой экран. Раскладка выбирается автоматически:
 *  • ТВ и широкие экраны (планшет, телефон в альбомной) — боковое меню (NavigationRail);
 *  • телефон в портретной ориентации — нижняя панель.
 */
@Composable
fun AppRoot(vm: MainViewModel) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val anyService = vm.loggedIn.value || vm.ytHasKey.value
        // Окно входа поверх приложения (или на старте)
        when (vm.loginTarget.value) {
            "yandex" -> {
                BackHandler { vm.loginTarget.value = null }
                LoginScreen(vm)
                return@Surface
            }
            "youtube" -> {
                BackHandler { vm.cancelGoogleLogin(); vm.loginTarget.value = null }
                YouTubeKeySetup(vm)
                return@Surface
            }
        }
        if (!anyService) {
            StartScreen(vm)
            return@Surface
        }
        // Только YouTube — открываем его вкладку вместо главной Яндекса
        LaunchedEffect(vm.loggedIn.value) {
            if (!vm.loggedIn.value && vm.stack.first() in listOf(Screen.Home, Screen.Search, Screen.Books)) vm.openTab(Screen.YouTube)
        }

        // Вкладки Яндекса — только когда вошли в Яндекс
        val tabs = if (vm.loggedIn.value) allTabs
        else allTabs.filter { it.screen == Screen.YouTube || it.screen == Screen.Accounts }
        val wide = LocalIsTv.current || LocalConfiguration.current.screenWidthDp >= 600
        val current = vm.stack.last()
        val rootTab = vm.stack.first()
        BackHandler(enabled = vm.stack.size > 1) { vm.back() }

        val snackbar = remember { SnackbarHostState() }
        LaunchedEffect(vm.message.value) {
            vm.message.value?.let { snackbar.showSnackbar(it); vm.message.value = null }
        }

        val content: @Composable (Modifier) -> Unit = { m ->
            Box(m) {
                when (current) {
                    Screen.Home -> HomeScreen(vm)
                    Screen.Search -> SearchScreen(vm)
                    Screen.Books -> BooksScreen(vm)
                    Screen.Accounts -> AccountsScreen(vm)
                    Screen.Player -> {
                        val id = vm.player.state.value.mediaId
                        NowPlayingScreen(
                            vm.player,
                            liked = id != null && id in vm.likedIds.value,
                            onLike = { id?.let(vm::toggleLike) },
                            onMenu = { vm.showMenu(vm.currentTrack()) },
                            onSpeed = if (vm.playingBook.value != null) vm::cycleSpeed else null,
                        )
                    }
                    Screen.Albums -> AlbumsScreen(vm)
                    Screen.Downloads -> DownloadsScreen(vm)
                    Screen.Import -> ImportScreen(vm)
                    Screen.YouTube -> YouTubeScreen(vm)
                    Screen.YouTubePlayer -> YouTubePlayerScreen(vm)
                    is Screen.AppleList -> AppleListScreen(vm, current.title)
                    Screen.Artists -> ArtistsScreen(vm)
                    is Screen.Artist -> ArtistScreen(vm, current.name)
                    is Screen.TrackList -> TrackListScreen(vm, current.title)
                }
            }
        }
        val showMini = current != Screen.Player && current != Screen.YouTubePlayer
        TrackMenu(vm)

        if (wide) {
            Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { pad ->
                Row(Modifier.padding(pad).fillMaxSize()) {
                    NavigationRail {
                        tabs.forEach { t ->
                            NavigationRailItem(
                                selected = rootTab == t.screen,
                                onClick = { vm.openTab(t.screen) },
                                icon = { Icon(t.icon, null) },
                                label = { Text(t.label) },
                            )
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        content(Modifier.weight(1f))
                        DownloadStrip(vm)
                        if (showMini) MiniPlayer(vm.player) { vm.open(Screen.Player) }
                    }
                }
            }
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbar) },
                bottomBar = {
                    Column {
                        DownloadStrip(vm)
                        if (showMini) MiniPlayer(vm.player) { vm.open(Screen.Player) }
                        NavigationBar {
                            tabs.forEach { t ->
                                NavigationBarItem(
                                    selected = rootTab == t.screen,
                                    onClick = { vm.openTab(t.screen) },
                                    icon = { Icon(t.icon, null) },
                                    label = { Text(t.label) },
                                )
                            }
                        }
                    }
                },
            ) { pad -> content(Modifier.padding(pad).fillMaxSize()) }
        }
    }
}

@Composable
private fun DownloadStrip(vm: MainViewModel) {
    val text = vm.downloading.value ?: return
    androidx.compose.foundation.layout.Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodySmall, maxLines = 1, modifier = Modifier.weight(1f),
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        androidx.compose.material3.TextButton(onClick = vm::cancelDownload) { Text("Остановить") }
    }
}
