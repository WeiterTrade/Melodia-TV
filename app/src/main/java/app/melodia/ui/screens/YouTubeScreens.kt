package app.melodia.ui.screens

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyColumn
import app.melodia.ui.components.QrCode
import app.melodia.data.youtube.YtPlaylist
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.viewinterop.AndroidView
import app.melodia.data.HomeItem
import app.melodia.data.youtube.YtVideo
import app.melodia.ui.Load
import app.melodia.ui.MainViewModel
import app.melodia.ui.components.MediaCard
import app.melodia.ui.theme.LocalIsTv

/** Главная YouTube: поиск и полки — как в музыкальном приложении. Только треки, без длинных видео. */
@Composable
fun YouTubeScreen(vm: MainViewModel) {
    val tv = LocalIsTv.current
    if (!vm.ytHasKey.value) {
        YouTubeKeySetup(vm)
        return
    }
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) {
        vm.loadYtHome()
        if (vm.ytSignedIn.value && vm.ytPlaylists.value == Load.Idle) vm.loadYtPlaylists()
    }
    val first = remember { FocusRequester() }

    LazyColumn(
        contentPadding = PaddingValues(if (tv) 32.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("YouTube", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    if (vm.ytSignedIn.value) {
                        androidx.compose.material3.TextButton(onClick = vm::googleSignOut) { Text("Выйти из Google") }
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Трек или исполнитель") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.ytSearch(query) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(first),
                )
            }
        }
        when (val r = vm.ytResults.value) {
            Load.Idle -> {}
            Load.Loading -> item { CircularProgressIndicator() }
            is Load.Err -> item { Text(r.message, color = MaterialTheme.colorScheme.error) }
            is Load.Ok -> item {
                if (r.value.isEmpty()) Text("Ничего не найдено") else VideoShelf("Результаты поиска", r.value, vm)
            }
        }
        if (vm.ytSignedIn.value) {
            (vm.ytPlaylists.value as? Load.Ok)?.value?.takeIf { it.isNotEmpty() }?.let { pls ->
                item { PlaylistShelf(pls, vm) }
            }
        }
        if (vm.ytRowsLoading.value && vm.ytRows.value.isEmpty()) item { CircularProgressIndicator() }
        vm.ytRows.value.forEach { (title, list) ->
            item(key = "yt:$title") { VideoShelf(title, list, vm) }
        }
    }
}

/** Полка каталога (треки/альбомы) с обложками релизов. */
@Composable
private fun CatalogShelf(title: String, entries: List<HomeItem>, vm: MainViewModel, all: List<app.melodia.data.Track>? = null) {
    val tv = LocalIsTv.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (all != null) {
                androidx.compose.material3.TextButton(onClick = { vm.playApple(all, 0) }) { Text("Слушать всё") }
                if (all.size > entries.size) androidx.compose.material3.TextButton(onClick = { vm.openAppleTracks(title, all) }) { Text("Все ${all.size}") }
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(10.dp)) {
            items(entries.size, key = { "$title:$it" }) { i ->
                androidx.compose.foundation.layout.Box(Modifier.width(if (tv) 190.dp else 145.dp)) {
                    when (val it = entries[i]) {
                        is HomeItem.TrackItem -> MediaCard(it.track.title, it.track.artist, it.track.coverUrl) { vm.playApple(it.queue, it.index) }
                        is HomeItem.AlbumItem -> MediaCard(it.album.title, it.album.artist, it.album.coverUrl) { vm.openAppleAlbum(it.album) }
                        is HomeItem.PlaylistItem -> {}
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistShelf(list: List<app.melodia.data.Artist>, vm: MainViewModel) {
    val tv = LocalIsTv.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Исполнители", style = MaterialTheme.typography.titleLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(10.dp)) {
            items(list.size, key = { "ar:${list[it].id}" }) { i ->
                androidx.compose.foundation.layout.Box(Modifier.width(if (tv) 160.dp else 120.dp)) {
                    MediaCard(list[i].name, "", list[i].coverUrl, round = true) { vm.openAppleArtist(list[i]) }
                }
            }
        }
    }
}

/** Список треков каталога (альбом, исполнитель, «Все 50» из чарта). */
@Composable
fun AppleListScreen(vm: MainViewModel, title: String) {
    val tv = LocalIsTv.current
    when (val s = vm.appleList.value) {
        Load.Idle, Load.Loading -> app.melodia.ui.components.Loading()
        is Load.Err -> app.melodia.ui.components.ErrorBox(s.message)
        is Load.Ok -> {
            val first = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
            LazyColumn(contentPadding = PaddingValues(if (tv) 32.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(title, style = MaterialTheme.typography.headlineSmall)
                        Button(onClick = { vm.playApple(s.value, 0) }, Modifier.focusRequester(first), enabled = s.value.isNotEmpty()) {
                            Icon(Icons.Default.PlayArrow, null); Text(" Слушать")
                        }
                    }
                }
                items(s.value.size, key = { "t$it:${s.value[it].id}" }) { i ->
                    app.melodia.ui.components.TrackRow(s.value[i], onClick = { vm.playApple(s.value, i) })
                }
            }
        }
    }
}

@Composable
private fun VideoShelf(title: String, list: List<YtVideo>, vm: MainViewModel) {
    val tv = LocalIsTv.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            androidx.compose.material3.TextButton(onClick = { vm.ytPlay(list, 0) }) { Text("Слушать всё") }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(10.dp),
        ) {
            items(list.size, key = { "$title:$it:${list[it].id}" }) { i ->
                val v = list[i]
                androidx.compose.foundation.layout.Box(Modifier.width(if (tv) 200.dp else 150.dp)) {
                    MediaCard(v.title, v.channel, v.thumbUrl) { vm.ytPlay(list, i) }
                }
            }
        }
    }
}

@Composable
private fun PlaylistShelf(list: List<YtPlaylist>, vm: MainViewModel) {
    val tv = LocalIsTv.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Мои плейлисты", style = MaterialTheme.typography.titleLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(10.dp)) {
            items(list.size, key = { "pl:${list[it].id}" }) { i ->
                val p = list[i]
                androidx.compose.foundation.layout.Box(Modifier.width(if (tv) 200.dp else 150.dp)) {
                    MediaCard(p.title, if (p.count > 0) "${p.count} треков" else "", p.thumbUrl) { vm.ytPlayPlaylist(p) }
                }
            }
        }
    }
}

/** Вход: QR-код и код на экране ТВ, подтверждение на телефоне. Ключ API — запасной вариант. */
@Composable
fun YouTubeKeySetup(vm: MainViewModel) {
    val tv = LocalIsTv.current
    var showKey by rememberSaveable { mutableStateOf(false) }
    val code = vm.googleCode.value
    val first = remember { FocusRequester() }
    LaunchedEffect(code) { runCatching { first.requestFocus() } }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(if (tv) 32.dp else 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("YouTube", style = MaterialTheme.typography.headlineSmall)
        when {
            code != null && !tv -> {
                // Телефон/планшет: QR не нужен — сразу открываем страницу Google, код уже в буфере обмена
                val context = androidx.compose.ui.platform.LocalContext.current
                LaunchedEffect(code.userCode) { openGoogleDevicePage(context, code.verificationUrl, code.userCode) }
                Text("Открыли страницу входа Google", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Text(
                    "Код уже скопирован — если он не подставился сам, нажмите на поле и выберите «Вставить», " +
                        "затем выберите аккаунт и нажмите «Разрешить». После этого просто вернитесь в приложение.",
                    textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(code.userCode, fontSize = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                CircularProgressIndicator()
                Button(onClick = { openGoogleDevicePage(context, code.verificationUrl, code.userCode) }, Modifier.focusRequester(first)) {
                    Text("Открыть страницу входа")
                }
                androidx.compose.material3.OutlinedButton(onClick = vm::cancelGoogleLogin) { Text("Отмена") }
            }
            code != null -> {
                Text("Отсканируйте QR-код телефоном и подтвердите вход в аккаунт Google", textAlign = TextAlign.Center)
                // Код вшит в ссылку QR: на телефоне страница откроется уже с ним (если Google его примет)
                QrCode(
                    android.net.Uri.parse(code.verificationUrl).buildUpon().appendQueryParameter("user_code", code.userCode).build().toString(),
                    size = if (tv) 240.dp else 200.dp,
                )
                Text("или откройте ${code.verificationUrl.removePrefix("https://")} и введите код:", textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(code.userCode, fontSize = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = 6.sp)
                androidx.compose.material3.OutlinedButton(onClick = vm::cancelGoogleLogin, Modifier.focusRequester(first)) { Text("Отмена") }
            }
            vm.googleLoginAvailable -> {
                vm.googleError.value?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(onClick = vm::startGoogleLogin, Modifier.focusRequester(first)) { Text("Войти через Google") }
                Text(
                    "На экране появится QR-код — отсканируйте его телефоном и нажмите «Разрешить».",
                    textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                androidx.compose.material3.TextButton(onClick = { showKey = !showKey }) {
                    Text(if (showKey) "Скрыть" else "Другие способы")
                }
            }
            else -> Text(
                "Вход через Google не настроен в этой сборке (см. README). Можно ввести ключ YouTube API:",
                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (code == null && (showKey || !vm.googleLoginAvailable)) KeyForm(vm)
    }
}

@Composable
private fun KeyForm(vm: MainViewModel) {
    var key by rememberSaveable { mutableStateOf("") }
    Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text("Ключ API") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { vm.setYoutubeKey(key) }),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { vm.setYoutubeKey(key) }, enabled = key.isNotBlank()) { Text("Сохранить") }
    }
}

/**
 * Экран воспроизведения YouTube в стиле режима Яндекса: большая обложка, название и кнопки.
 * Официальный плеер YouTube остаётся на экране небольшим окном (по правилам YouTube
 * его нельзя скрывать, минимум 200×200 px) — реклама показывается в нём как обычно.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubePlayerScreen(vm: MainViewModel) {
    val tv = LocalIsTv.current
    val queue = vm.ytQueue.value
    val video = queue.getOrNull(vm.ytIndex.value) ?: return
    val playing = vm.ytPlaying.value
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loadedId by remember { mutableStateOf<String?>(null) }
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { playFocus.requestFocus() } }

    // Смена трека: для треков каталога сначала находим видео на YouTube, затем грузим в плеер
    LaunchedEffect(video.id, webView) {
        val w = webView ?: return@LaunchedEffect
        val realId = vm.resolveYtId(video)
        if (realId == null) {
            vm.message.value = "Не нашли «${video.title}» на YouTube — следующий трек"
            vm.ytNext()
            return@LaunchedEffect
        }
        if (loadedId != realId) w.evaluateJavascript("loadVideo('$realId')", null)
        loadedId = realId
    }
    // Сторож: если за 12 с трек так и не заиграл — пробуем ещё раз, потом переходим дальше
    LaunchedEffect(video.id) {
        kotlinx.coroutines.delay(12_000)
        if (!vm.ytStarted.value) {
            webView?.evaluateJavascript("if(player){player.playVideo()}", null)
            kotlinx.coroutines.delay(10_000)
            if (!vm.ytStarted.value) vm.ytPlaybackFailed()
        }
    }
    // Позиция и длительность для полосы прогресса
    LaunchedEffect(webView) {
        while (true) {
            kotlinx.coroutines.delay(500)
            webView?.evaluateJavascript("progress()") { r ->
                val parts = r?.trim('"')?.split('|') ?: return@evaluateJavascript
                parts.getOrNull(0)?.toDoubleOrNull()?.let { vm.ytPositionMs.value = (it * 1000).toLong() }
                parts.getOrNull(1)?.toDoubleOrNull()?.takeIf { it > 0 }?.let { vm.ytDurationMs.value = (it * 1000).toLong() }
            }
        }
    }
    // Свернули приложение — YouTube на паузу (фоновое воспроизведение у YouTube только в Premium)
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) webView?.evaluateJavascript("if(player){player.pauseVideo()}", null)
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs); webView?.destroy() }
    }

    val js: (String) -> Unit = { code -> webView?.evaluateJavascript(code, null) }

    val playerView: @Composable (Modifier) -> Unit = { m ->
        AndroidView(
            modifier = m,
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    webChromeClient = WebChromeClient()
                    setBackgroundColor(android.graphics.Color.BLACK)
                    isFocusable = false
                    isFocusableInTouchMode = false
                    val main = Handler(Looper.getMainLooper())
                    addJavascriptInterface(object {
                        @JavascriptInterface fun state(s: Int) = main.post {
                            when (s) {
                                0 -> vm.ytNext()                                           // трек закончился
                                1 -> { vm.ytPlaying.value = true; vm.ytStarted.value = true }
                                2 -> vm.ytPlaying.value = false
                            }
                        }
                        @JavascriptInterface fun error(code: Int) = main.post {
                            if (code == 2 || code == 5) vm.ytPlaybackFailed() else vm.ytNext()
                        }
                    }, "Android")
                    loadDataWithBaseURL("https://armusic.app", playerHtml(), "text/html", "utf-8", null)
                    webView = this
                }
            },
        )
    }

    // Та же раскладка, что у плеера Яндекс Музыки
    val info: @Composable (Modifier) -> Unit = { m ->
        Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(video.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(video.channel, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            val pos = vm.ytPositionMs.value
            val dur = vm.ytDurationMs.value
            androidx.compose.material3.LinearProgressIndicator(
                progress = { if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(app.melodia.ui.components.formatTime(pos)); Text(app.melodia.ui.components.formatTime(dur))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = vm::ytPrev, modifier = Modifier.size(52.dp)) { Icon(Icons.Default.SkipPrevious, "Назад", Modifier.size(32.dp)) }
                IconButton(onClick = { js("seekBy(-10)") }, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Default.Replay10, "−10 с", Modifier.size(32.dp))
                }
                FilledIconButton(
                    onClick = { js("toggle()") },
                    modifier = Modifier.size(if (tv) 80.dp else 68.dp).focusRequester(playFocus),
                ) {
                    Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "Пауза" else "Играть", Modifier.size(40.dp))
                }
                IconButton(onClick = { js("seekBy(10)") }, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Default.Forward10, "+10 с", Modifier.size(32.dp))
                }
                IconButton(onClick = vm::ytNext, modifier = Modifier.size(52.dp)) { Icon(Icons.Default.SkipNext, "Вперёд", Modifier.size(32.dp)) }
            }
            Text(
                "Трек ${vm.ytIndex.value + 1} из ${queue.size}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Окно официального плеера — минимально допустимое по правилам YouTube
            val density = androidx.compose.ui.platform.LocalDensity.current
            val h = with(density) { 200.toDp() }.coerceAtLeast(100.dp)
            playerView(Modifier.width(h * 16f / 9f).aspectRatio(16f / 9f))
        }
    }

    if (tv) {
        Row(
            Modifier.fillMaxSize().padding(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(48.dp),
        ) {
            app.melodia.ui.components.Cover(video.thumbUrl, Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true))
            info(Modifier.weight(1f))
        }
    } else {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            app.melodia.ui.components.Cover(video.thumbUrl, Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f))
            info(Modifier.widthIn(max = 480.dp))
        }
    }
}

private fun playerHtml() = """
<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width, initial-scale=1">
<style>html,body,#p{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style></head>
<body><div id="p"></div>
<script src="https://www.youtube.com/iframe_api"></script>
<script>
var player, ready = false, pending = null;
function onYouTubeIframeAPIReady(){
  player = new YT.Player('p', {
    width:'100%', height:'100%',
    playerVars:{autoplay:1, playsinline:1, rel:0, origin:'https://armusic.app'},
    events:{
      onReady:function(e){ ready = true; if(pending){ player.loadVideoById(pending); pending = null; } },
      onStateChange:function(e){ Android.state(e.data); },
      onError:function(e){ Android.error(e.data); }
    }
  });
}
function loadVideo(id){ if(player && ready) player.loadVideoById(id); else pending = id; }
function toggle(){ if(!player || !ready) return; if(player.getPlayerState()==1) player.pauseVideo(); else player.playVideo(); }
function seekBy(s){ if(!player || !ready) return; player.seekTo(Math.max(0, player.getCurrentTime() + s), true); }
function progress(){ if(!player || !ready || !player.getCurrentTime) return "0|0"; return player.getCurrentTime() + "|" + player.getDuration(); }
</script></body></html>
""".trimIndent()

/** Копирует код в буфер обмена и открывает страницу подтверждения Google (код пробуем передать в ссылке). */
private fun openGoogleDevicePage(context: android.content.Context, verificationUrl: String, userCode: String) {
    runCatching {
        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("Код входа Google", userCode))
    }
    val url = android.net.Uri.parse(verificationUrl).buildUpon().appendQueryParameter("user_code", userCode).build()
    runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, url).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
