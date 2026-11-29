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
import androidx.compose.ui.viewinterop.AndroidView
import app.melodia.data.youtube.YtVideo
import app.melodia.ui.Load
import app.melodia.ui.MainViewModel
import app.melodia.ui.components.MediaCard
import app.melodia.ui.theme.LocalIsTv

/** Раздел YouTube: поиск музыки и популярное через официальный YouTube Data API. */
@Composable
fun YouTubeScreen(vm: MainViewModel) {
    val tv = LocalIsTv.current
    if (!vm.ytHasKey.value) {
        YouTubeKeySetup(vm)
        return
    }
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { if (vm.ytPopular.value == Load.Idle) vm.loadYtPopular() }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (tv) 220.dp else 160.dp),
        contentPadding = PaddingValues(if (tv) 32.dp else 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("YouTube", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Поиск музыки на YouTube") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.ytSearch(query) }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        videos("Результаты поиска", vm.ytResults.value, vm)
        videos("Популярная музыка", vm.ytPopular.value, vm)
    }
}

private fun LazyGridScope.videos(title: String, state: Load<List<YtVideo>>, vm: MainViewModel) {
    if (state == Load.Idle) return
    item(span = { GridItemSpan(maxLineSpan) }) { Text(title, style = MaterialTheme.typography.titleLarge) }
    when (state) {
        Load.Loading -> item(span = { GridItemSpan(maxLineSpan) }) { CircularProgressIndicator() }
        is Load.Err -> item(span = { GridItemSpan(maxLineSpan) }) { Text(state.message, color = MaterialTheme.colorScheme.error) }
        is Load.Ok -> itemsIndexed(state.value, key = { i, v -> "$title:$i:${v.id}" }) { i, v ->
            MediaCard(v.title, v.channel, v.thumbUrl) { vm.ytPlay(state.value, i) }
        }
        Load.Idle -> {}
    }
}

@Composable
private fun YouTubeKeySetup(vm: MainViewModel) {
    val tv = LocalIsTv.current
    var key by rememberSaveable { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().padding(if (tv) 32.dp else 16.dp).widthIn(max = 640.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("YouTube", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Для поиска нужен бесплатный ключ YouTube Data API. Создайте его в Google Cloud Console " +
                "(APIs & Services → YouTube Data API v3 → Credentials → API key) и вставьте сюда — " +
                "или добавьте в Secrets репозитория как YOUTUBE_API_KEY, тогда он попадёт в сборку сам.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
 * Воспроизведение через официальный встроенный плеер YouTube (IFrame Player API).
 * Плеер всегда виден, реклама показывается так, как её показывает YouTube.
 * Управление с пульта — нативными кнопками под плеером.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubePlayerScreen(vm: MainViewModel) {
    val tv = LocalIsTv.current
    val queue = vm.ytQueue.value
    val video = queue.getOrNull(vm.ytIndex.value) ?: return
    var playing by remember { mutableStateOf(true) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loadedId by remember { mutableStateOf<String?>(null) }
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { playFocus.requestFocus() } }

    // Смена трека: загружаем новое видео в уже открытый плеер
    LaunchedEffect(video.id, webView) {
        val w = webView ?: return@LaunchedEffect
        if (loadedId != null && loadedId != video.id) w.evaluateJavascript("loadVideo('${video.id}')", null)
        loadedId = video.id
    }
    DisposableEffect(Unit) { onDispose { webView?.destroy() } }

    Column(
        Modifier.fillMaxSize().padding(if (tv) 24.dp else 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).aspectRatio(16f / 9f),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    webChromeClient = WebChromeClient()
                    // Фокус остаётся на нативных кнопках — так удобнее с пульта
                    isFocusable = false
                    isFocusableInTouchMode = false
                    val main = Handler(Looper.getMainLooper())
                    addJavascriptInterface(object {
                        @JavascriptInterface fun state(s: Int) = main.post {
                            when (s) {
                                0 -> vm.ytNext()          // видео закончилось
                                1 -> playing = true
                                2 -> playing = false
                            }
                        }
                        // 100/101/150 — видео удалено или запрещено к встраиванию: пропускаем
                        @JavascriptInterface fun error(code: Int) = main.post { vm.ytNext() }
                    }, "Android")
                    loadDataWithBaseURL("https://armusic.app", playerHtml(video.id), "text/html", "utf-8", null)
                    webView = this
                }
            },
        )
        Text(video.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(video.channel, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::ytPrev, modifier = Modifier.size(52.dp)) { Icon(Icons.Default.SkipPrevious, "Назад", Modifier.size(32.dp)) }
            FilledIconButton(
                onClick = { webView?.evaluateJavascript("toggle()", null) },
                modifier = Modifier.size(if (tv) 72.dp else 64.dp).focusRequester(playFocus),
            ) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "Пауза" else "Играть", Modifier.size(36.dp))
            }
            IconButton(onClick = vm::ytNext, modifier = Modifier.size(52.dp)) { Icon(Icons.Default.SkipNext, "Вперёд", Modifier.size(32.dp)) }
        }
        Text(
            "Трек ${vm.ytIndex.value + 1} из ${queue.size} · воспроизведение через плеер YouTube",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun playerHtml(videoId: String) = """
<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width, initial-scale=1">
<style>html,body,#p{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style></head>
<body><div id="p"></div>
<script src="https://www.youtube.com/iframe_api"></script>
<script>
var player;
function onYouTubeIframeAPIReady(){
  player = new YT.Player('p', {
    width:'100%', height:'100%', videoId:'$videoId',
    playerVars:{autoplay:1, playsinline:1, rel:0, origin:'https://armusic.app'},
    events:{
      onReady:function(e){ e.target.playVideo(); },
      onStateChange:function(e){ Android.state(e.data); },
      onError:function(e){ Android.error(e.data); }
    }
  });
}
function loadVideo(id){ if(player) player.loadVideoById(id); }
function toggle(){ if(!player) return; if(player.getPlayerState()==1) player.pauseVideo(); else player.playVideo(); }
</script></body></html>
""".trimIndent()
