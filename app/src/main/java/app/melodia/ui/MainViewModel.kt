package app.melodia.ui

import android.app.Application
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.melodia.MelodiaApp
import app.melodia.data.Account
import app.melodia.data.Album
import app.melodia.data.Artist
import app.melodia.data.ArtistPage
import app.melodia.data.BookProgress
import app.melodia.data.BookProgressStore
import app.melodia.data.HomeItem
import app.melodia.data.HomeRow
import app.melodia.data.Source
import org.json.JSONArray
import org.json.JSONObject
import app.melodia.data.ApiException
import app.melodia.data.Playlist
import app.melodia.data.SearchResult
import app.melodia.data.youtube.GoogleAuth
import app.melodia.data.youtube.YtPlaylist
import app.melodia.data.youtube.YtVideo
import app.melodia.data.Track
import app.melodia.data.yandex.YandexAuth
import app.melodia.player.PlayerController
import app.melodia.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Load<out T> {
    data object Idle : Load<Nothing>
    data object Loading : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
    data class Err(val message: String) : Load<Nothing>
}

sealed interface Screen {
    data object Home : Screen
    data object Search : Screen
    data object Books : Screen
    data object Albums : Screen
    data object Downloads : Screen
    data object Import : Screen
    data object YouTube : Screen
    data object YouTubePlayer : Screen
    data class AppleList(val title: String) : Screen
    data object Artists : Screen
    data class Artist(val name: String) : Screen
    data object Accounts : Screen
    data object Player : Screen
    data class TrackList(val title: String) : Screen
}

sealed interface LoginState {
    data object Idle : LoginState
    data object Requesting : LoginState
    data class WaitingForUser(val code: YandexAuth.DeviceCode) : LoginState
    data class Error(val message: String) : LoginState
}

data class HomeData(val account: Account, val playlists: List<Playlist>)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val melodia = app as MelodiaApp
    private val yandex = melodia.yandex

    val player = PlayerController(app)

    val loggedIn = mutableStateOf(melodia.tokens.yandexToken != null)
    val login = mutableStateOf<LoginState>(LoginState.Idle)
    /** Какой вход сейчас открыт поверх приложения: "yandex", "youtube" или null. */
    val loginTarget = mutableStateOf<String?>(null)
    val stack = mutableStateListOf<Screen>(Screen.Home)

    val home = mutableStateOf<Load<HomeData>>(Load.Idle)
    val trackList = mutableStateOf<Load<List<Track>>>(Load.Idle)
    val searchResults = mutableStateOf<Load<SearchResult>>(Load.Idle)
    /** Трек, для которого открыто меню действий (долгое нажатие / «⋮»). */
    val importStatus = mutableStateOf<String?>(null)
    val importRunning = mutableStateOf(false)
    // ---------- аудиокниги ----------
    private val books = BookProgressStore(app)
    /** Книга, открытая списком глав (null — обычный список треков). */
    val listBook = mutableStateOf<Album?>(null)
    /** Книга, которая сейчас играет — для неё сохраняется место и доступна скорость. */
    val playingBook = mutableStateOf<Album?>(null)
    val bookProgress = mutableStateOf<List<BookProgress>>(emptyList())
    // ---------- YouTube (официальный API + официальный плеер с рекламой) ----------
    val ytHasKey = mutableStateOf(melodia.youtube.hasKey)
    val ytResults = mutableStateOf<Load<List<YtVideo>>>(Load.Idle)
    val ytPopular = mutableStateOf<Load<List<YtVideo>>>(Load.Idle)
    val ytSignedIn = mutableStateOf(melodia.googleAuth.isSignedIn)
    val googleLoginAvailable get() = melodia.googleAuth.isConfigured
    val googleCode = mutableStateOf<GoogleAuth.DeviceCode?>(null)
    val googleError = mutableStateOf<String?>(null)
    val ytPlaylists = mutableStateOf<Load<List<YtPlaylist>>>(Load.Idle)
    private var googleJob: Job? = null
    /** «Толчок» проверки входа — когда пользователь вернулся в приложение со страницы Google. */
    private val googlePoke = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)

    fun pollGoogleNow() { if (googleCode.value != null) googlePoke.trySend(Unit) }
    /** Полки главной YouTube: (заголовок, ролики). */
    val ytRows = mutableStateOf<List<Pair<String, List<YtVideo>>>>(emptyList())
    val ytRowsLoading = mutableStateOf(false)
    val unblockStatus = mutableStateOf("не проверялось")
    // ---------- каталог Apple для режима YouTube ----------
    private val appleCountry = "ru"
    val appleRows = mutableStateOf<List<HomeRow>>(emptyList())
    val appleRowsLoading = mutableStateOf(false)
    val appleSearch = mutableStateOf<Load<SearchResult>>(Load.Idle)
    val appleList = mutableStateOf<Load<List<Track>>>(Load.Idle)
    /** Треки Apple в очереди YouTube: "apple:<id>" → описание трека. */
    private val appleQueueTracks = HashMap<String, Track>()
    // Состояние плеера YouTube — во ViewModel, чтобы колбэки плеера всегда меняли актуальные значения
    val ytPlaying = mutableStateOf(false)
    val ytStarted = mutableStateOf(false)
    val ytPositionMs = mutableStateOf(0L)
    val ytDurationMs = mutableStateOf(0L)
    val ytQueue = mutableStateOf<List<YtVideo>>(emptyList())
    val ytIndex = mutableStateOf(0)
    val menuTrack = mutableStateOf<Track?>(null)
    private var currentQueue: List<Track> = emptyList()
    val message = mutableStateOf<String?>(null)
    val rows = mutableStateOf<List<HomeRow>>(emptyList())
    private val recent = mutableStateOf<List<Track>>(emptyList())
    val likedIds = mutableStateOf<Set<String>>(emptySet())
    val albums = mutableStateOf<Load<List<Album>>>(Load.Idle)
    val artists = mutableStateOf<Load<List<Artist>>>(Load.Idle)
    val artistPage = mutableStateOf<Load<ArtistPage>>(Load.Idle)
    val offlineTracks = mutableStateOf<List<Track>>(emptyList())
    val downloading = mutableStateOf<String?>(null)
    private var downloadJob: Job? = null
    val myBooks = mutableStateOf<Load<List<Album>>>(Load.Idle)
    val bookResults = mutableStateOf<Load<List<Album>>>(Load.Idle)

    val deviceLoginAvailable get() = melodia.yandexAuth.isConfigured

    private val settings = app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
    val theme = mutableStateOf(
        runCatching { AppTheme.valueOf(settings.getString("theme", null)!!) }.getOrDefault(AppTheme.OCEAN)
    )

    fun setTheme(t: AppTheme) {
        theme.value = t
        settings.edit().putString("theme", t.name).apply()
    }

    private var loginJob: Job? = null

    init {
        offlineTracks.value = melodia.offline.tracks()
        recent.value = loadRecent()
        bookProgress.value = books.all()
        // Обход замедления YouTube — автоматически в фоне, если YouTube подключён
        if (melodia.youtube.hasKey) startUnblocker()
        // Раз в 5 секунд запоминаем место в играющей книге
        viewModelScope.launch {
            while (true) {
                delay(5_000)
                saveBookProgress()
            }
        }
        if (loggedIn.value) loadHome()
    }

    // ---------- навигация ----------

    val current: Screen get() = stack.last()

    fun openTab(screen: Screen) {
        stack.clear()
        stack.add(screen)
    }

    fun open(screen: Screen) {
        stack.add(screen)
    }

    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    // ---------- вход ----------

    fun startDeviceLogin() {
        loginJob?.cancel()
        loginJob = viewModelScope.launch {
            login.value = LoginState.Requesting
            try {
                val code = io { melodia.yandexAuth.requestCode() }
                login.value = LoginState.WaitingForUser(code)
                val deadline = System.currentTimeMillis() + code.expiresInSec * 1000L
                while (System.currentTimeMillis() < deadline) {
                    delay(code.intervalSec * 1000L)
                    val token = io { melodia.yandexAuth.poll(code) }
                    if (token != null) {
                        saveToken(token)
                        return@launch
                    }
                }
                login.value = LoginState.Error("Код истёк. Попробуйте ещё раз.")
            } catch (e: Exception) {
                login.value = LoginState.Error(e.readable())
            }
        }
    }

    fun saveToken(token: String) {
        val t = token.trim()
        if (t.isEmpty()) return
        melodia.tokens.yandexToken = t
        yandex.resetSession()
        login.value = LoginState.Idle
        loginTarget.value = null
        loggedIn.value = true
        openTab(Screen.Home)
        loadHome()
    }

    fun logout() {
        loginJob?.cancel()
        melodia.tokens.yandexToken = null
        yandex.resetSession()
        // Сбрасываем сессию страницы входа, чтобы можно было войти в другой аккаунт
        runCatching { android.webkit.CookieManager.getInstance().removeAllCookies(null) }
        clearDownloads()
        home.value = Load.Idle
        loggedIn.value = false
    }

    // ---------- данные ----------

    fun loadHome() = viewModelScope.launch {
        home.value = Load.Loading
        home.value = try {
            Load.Ok(io { HomeData(yandex.account(), yandex.playlists()) }).also {
                refreshLikes()
                loadRows()
                // Подписка закончилась — скачанное больше недоступно, как в официальном приложении
                if (!it.value.account.hasSubscription) clearDownloads()
            }
        } catch (e: Exception) {
            if (e is ApiException && e.code == 401) logout()
            Load.Err(e.readable())
        }
    }

    fun openLiked() = openList("Мои треки") { yandex.likedTracks() }

    /** Полки главной: каждая грузится независимо, сбой одной не ломает остальные. */
    fun loadRows() = viewModelScope.launch {
        val loaded = io {
            listOf(
                { yandex.personalPlaylists() },
                { yandex.newReleases() },
                { yandex.chart() },
                { yandex.newPlaylists() },
            ).mapNotNull { f -> runCatching { f() }.getOrNull() }
        }
        rows.value = loaded
    }

    /** Полки + «Вы недавно слушали» (история ведётся на устройстве). */
    fun homeRows(): List<HomeRow> {
        val r = recent.value
        val recentRow = if (r.isEmpty()) null
        else HomeRow("Вы недавно слушали", r.mapIndexed { i, t -> HomeItem.TrackItem(t, r, i) })
        val base = rows.value
        return if (recentRow == null) base
        else base.take(1) + recentRow + base.drop(1)
    }

    fun openTracks(title: String, tracks: List<Track>) {
        open(Screen.TrackList(title))
        trackList.value = Load.Ok(tracks)
    }

    private fun rememberPlayed(t: Track) {
        recent.value = (listOf(t) + recent.value.filterNot { it.id == t.id }).take(20)
        val arr = JSONArray()
        recent.value.forEach {
            arr.put(JSONObject().put("id", it.id).put("title", it.title).put("artist", it.artist)
                .put("cover", it.coverUrl ?: "").put("duration", it.durationMs))
        }
        settings.edit().putString("recent", arr.toString()).apply()
    }

    private fun loadRecent(): List<Track> = runCatching {
        val arr = JSONArray(settings.getString("recent", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Track(o.getString("id"), o.optString("title"), o.optString("artist"),
                o.optString("cover").ifBlank { null }, o.optLong("duration"), true, Source.YANDEX)
        }
    }.getOrDefault(emptyList())

    fun refreshLikes() = viewModelScope.launch {
        runCatching { io { yandex.likedTrackIds() } }.onSuccess { likedIds.value = it }
    }

    /** Сердечко: сразу меняем в интерфейсе, при ошибке откатываем. */
    fun toggleLike(trackId: String) {
        val like = trackId !in likedIds.value
        likedIds.value = if (like) likedIds.value + trackId else likedIds.value - trackId
        viewModelScope.launch {
            try {
                io { yandex.setLiked(trackId, like) }
            } catch (e: Exception) {
                likedIds.value = if (like) likedIds.value - trackId else likedIds.value + trackId
                message.value = "Не удалось сохранить: ${e.readable()}"
            }
        }
    }

    fun openAlbums() {
        open(Screen.Albums)
        viewModelScope.launch {
            albums.value = Load.Loading
            albums.value = try { Load.Ok(io { yandex.likedAlbums() }) } catch (e: Exception) { Load.Err(e.readable()) }
        }
    }

    fun openArtists() {
        open(Screen.Artists)
        viewModelScope.launch {
            artists.value = Load.Loading
            artists.value = try { Load.Ok(io { yandex.likedArtists() }) } catch (e: Exception) { Load.Err(e.readable()) }
        }
    }

    fun openArtist(a: Artist) {
        open(Screen.Artist(a.name))
        viewModelScope.launch {
            artistPage.value = Load.Loading
            artistPage.value = try { Load.Ok(io { yandex.artistPage(a.id) }) } catch (e: Exception) { Load.Err(e.readable()) }
        }
    }

    val hasSubscription: Boolean
        get() = (home.value as? Load.Ok)?.value?.account?.hasSubscription == true

    fun download(tracks: List<Track>) {
        if (!hasSubscription) {
            message.value = "Офлайн доступен только с подпиской Плюс"
            return
        }
        if (downloadJob?.isActive == true) {
            message.value = "Уже идёт загрузка"
            return
        }
        val todo = tracks.filter { it.available && offlineTracks.value.none { o -> o.id == it.id } }
        if (todo.isEmpty()) {
            message.value = "Всё уже загружено"
            return
        }
        downloadJob = viewModelScope.launch {
            var ok = 0
            todo.forEachIndexed { i, t ->
                downloading.value = "Загружаю ${i + 1} из ${todo.size}: ${t.title}"
                runCatching { io { melodia.offline.download(t) } }.onSuccess { ok++ }
                offlineTracks.value = melodia.offline.tracks()
            }
            downloading.value = null
            message.value = "Загружено: $ok из ${todo.size}"
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloading.value = null
    }

    fun removeDownload(id: String) = viewModelScope.launch {
        io { melodia.offline.remove(id) }
        offlineTracks.value = melodia.offline.tracks()
    }

    fun clearDownloads() {
        downloadJob?.cancel()
        downloading.value = null
        viewModelScope.launch {
            io { melodia.offline.clear() }
            offlineTracks.value = emptyList()
        }
    }

    fun openDownloads() = open(Screen.Downloads)

    fun setYoutubeKey(key: String) {
        melodia.tokens.youtubeKey = key
        ytHasKey.value = melodia.youtube.hasKey
        ytPopular.value = Load.Idle
        if (ytHasKey.value) {
            loginTarget.value = null
            if (!loggedIn.value) openTab(Screen.YouTube)
            loadYtHome(force = true)
            startUnblocker()
        }
    }

    /** Вход через Google: QR-код на экране, подтверждение на телефоне. */
    fun startGoogleLogin() {
        googleJob?.cancel()
        googleError.value = null
        googleJob = viewModelScope.launch {
            try {
                val code = io { melodia.googleAuth.requestCode() }
                googleCode.value = code
                val deadline = System.currentTimeMillis() + code.expiresInSec * 1000L
                while (System.currentTimeMillis() < deadline) {
                    // ждём интервал или возвращения в приложение — что раньше
                    kotlinx.coroutines.withTimeoutOrNull(code.intervalSec * 1000L) { googlePoke.receive() }
                    if (io { melodia.googleAuth.poll(code) }) {
                        googleCode.value = null
                        ytSignedIn.value = true
                        ytHasKey.value = true
                        loginTarget.value = null
                        if (!loggedIn.value) openTab(Screen.YouTube)
                        startUnblocker()
                        loadYtPopular(); loadYtPlaylists()
                        return@launch
                    }
                }
                googleError.value = "Код истёк, попробуйте ещё раз"
            } catch (e: Exception) {
                googleError.value = e.readable()
            }
            googleCode.value = null
        }
    }

    fun cancelGoogleLogin() { googleJob?.cancel(); googleCode.value = null }

    fun googleSignOut() {
        melodia.googleAuth.signOut()
        ytSignedIn.value = false
        ytHasKey.value = melodia.youtube.hasKey
        ytPlaylists.value = Load.Idle
    }

    fun loadYtPlaylists() = viewModelScope.launch {
        ytPlaylists.value = Load.Loading
        ytPlaylists.value = try { Load.Ok(io { melodia.youtube.myPlaylists() }) } catch (e: Exception) { Load.Err(e.readable()) }
    }

    fun ytPlayPlaylist(p: YtPlaylist) = viewModelScope.launch {
        try {
            val videos = io { melodia.youtube.playlistVideos(p.id) }
            if (videos.isEmpty()) message.value = "Плейлист пуст" else ytPlay(videos, 0)
        } catch (e: Exception) {
            message.value = e.readable()
        }
    }

    /**
     * Главная YouTube: Топ России, Новинки, Топ мира. Новинки — дорогой поиск по квоте,
     * поэтому кэшируются на 12 часов.
     */
    fun loadYtHome(force: Boolean = false) = viewModelScope.launch {
        if (ytRowsLoading.value || (!force && ytRows.value.isNotEmpty())) return@launch
        ytRowsLoading.value = true
        val rows = io {
            val yt = melodia.youtube
            listOfNotNull(
                // Официальные чарты YouTube Music — уже готовые списки треков, без сопоставления
                runCatching { "Топ России" to chart("ru", "Top 100 Songs Russia", listOf("top", "russia")) }.getOrNull(),
                runCatching { "Новинки" to cachedNewReleases() }.getOrNull(),
                runCatching { "Топ мира" to chart("global", "Top 100 Songs Global", listOf("top", "global")) }.getOrNull(),
            ).map { (t, l) -> t to l.ifEmpty { if (t == "Топ России") yt.popular("RU") else if (t == "Топ мира") yt.popular("US") else l } }
                .filter { it.second.isNotEmpty() }
        }
        ytRows.value = rows.map { (t, l) -> t to withCachedCovers(l) }
        ytRowsLoading.value = false
        if (rows.isEmpty()) message.value = "Не удалось загрузить YouTube. Проверьте вход и интернет."
        resolveCovers(rows.flatMap { it.second })
    }

    /** Треки чарт-плейлиста; id плейлиста ищется раз в неделю. */
    private fun chart(key: String, query: String, mustContain: List<String>): List<YtVideo> {
        val pk = "chart_${key}_id"; val tk = "chart_${key}_ts"
        var id = settings.getString(pk, null)
        if (id == null || System.currentTimeMillis() - settings.getLong(tk, 0) > 7 * 24 * 3600 * 1000L) {
            id = melodia.youtube.findChartPlaylist(query, mustContain) ?: id
            if (id != null) settings.edit().putString(pk, id).putLong(tk, System.currentTimeMillis()).apply()
        }
        return id?.let { melodia.youtube.playlistVideos(it).take(100) }.orEmpty()
    }

    /** Подставляет уже найденные обложки релизов вместо кадров из клипов. */
    private fun withCachedCovers(list: List<YtVideo>): List<YtVideo> =
        list.map { v ->
            melodia.covers.cached(v.id)?.let { m ->
                v.copy(
                    thumbUrl = m.cover ?: v.thumbUrl,
                    title = m.title ?: v.title,
                    channel = m.artist ?: v.channel,
                )
            } ?: v
        }

    private var coverJob: Job? = null

    /** В фоне ищет обложки для клипов и обновляет полки, поиск и очередь по мере нахождения. */
    private fun resolveCovers(list: List<YtVideo>) {
        val todo = list.filter { !it.id.startsWith("apple:") && !melodia.covers.isKnown(it.id) }.distinctBy { it.id }
        if (todo.isEmpty()) return
        coverJob?.cancel()
        coverJob = viewModelScope.launch {
            todo.forEachIndexed { i, v ->
                io { melodia.covers.resolve(v) }
                if (i % 8 == 7 || i == todo.lastIndex) refreshCovers()
                delay(250) // бережно к лимиту каталога
            }
        }
    }

    private fun refreshCovers() {
        ytRows.value = ytRows.value.map { (t, l) -> t to withCachedCovers(l) }
        (ytResults.value as? Load.Ok)?.let { ytResults.value = Load.Ok(withCachedCovers(it.value)) }
        ytQueue.value = withCachedCovers(ytQueue.value)
    }

    private fun cachedNewReleases(): List<YtVideo> {
        val ts = settings.getLong("yt_new_ts", 0)
        if (System.currentTimeMillis() - ts < 12 * 3600 * 1000L) {
            runCatching {
                val arr = JSONArray(settings.getString("yt_new", "[]"))
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    YtVideo(o.getString("id"), o.optString("t"), o.optString("c"), o.optString("p").ifBlank { null }, o.optInt("d"))
                }
                if (list.isNotEmpty()) return list
            }
        }
        val fresh = melodia.youtube.newReleases()
        val arr = JSONArray()
        fresh.forEach { arr.put(JSONObject().put("id", it.id).put("t", it.title).put("c", it.channel).put("p", it.thumbUrl ?: "").put("d", it.durationSec)) }
        settings.edit().putString("yt_new", arr.toString()).putLong("yt_new_ts", System.currentTimeMillis()).apply()
        return fresh
    }

    fun startUnblocker() = viewModelScope.launch {
        io { runCatching { melodia.unblocker.restoreAndCheck() } }
        unblockStatus.value = melodia.unblocker.status
    }

    /** Видео не загрузилось — возможно, сменились блокировки: подбираем способ заново. */
    fun ytPlaybackFailed() {
        melodia.unblocker.reportFailure()
        ytNext()
    }

    /** Главная режима YouTube: чарты и альбомы из каталога Apple. */
    fun loadAppleHome(force: Boolean = false) = viewModelScope.launch {
        if (appleRowsLoading.value || (!force && appleRows.value.isNotEmpty())) return@launch
        appleRowsLoading.value = true
        val a = melodia.apple
        val rows = io {
            listOfNotNull(
                runCatching { a.topSongs(appleCountry) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { t ->
                    HomeRow("Топ России", t.take(20).mapIndexed { i, x -> HomeItem.TrackItem(x, t, i) }, allTracks = t)
                },
                runCatching { a.topAlbums(appleCountry) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { al ->
                    HomeRow("Популярные альбомы", al.map { HomeItem.AlbumItem(it) })
                },
                runCatching { a.topSongs("us") }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { t ->
                    HomeRow("Топ мира", t.take(20).mapIndexed { i, x -> HomeItem.TrackItem(x, t, i) }, allTracks = t)
                },
            )
        }
        appleRows.value = rows
        appleRowsLoading.value = false
        if (rows.isEmpty()) message.value = "Не удалось загрузить каталог. Проверьте интернет."
    }

    fun searchApple(q: String) {
        if (q.isBlank()) return
        viewModelScope.launch {
            appleSearch.value = Load.Loading
            appleSearch.value = try { Load.Ok(io { melodia.apple.search(q, appleCountry) }) } catch (e: Exception) { Load.Err(e.readable()) }
        }
    }

    private fun openAppleList(title: String, loader: () -> List<Track>) {
        open(Screen.AppleList(title))
        viewModelScope.launch {
            appleList.value = Load.Loading
            appleList.value = try { Load.Ok(io(loader)) } catch (e: Exception) { Load.Err(e.readable()) }
        }
    }

    fun openAppleAlbum(a: Album) = openAppleList(a.title) { melodia.apple.albumTracks(a.id, appleCountry) }
    fun openAppleArtist(a: Artist) = openAppleList(a.name) { melodia.apple.artistSongs(a.id, appleCountry) }
    fun openAppleTracks(title: String, tracks: List<Track>) { open(Screen.AppleList(title)); appleList.value = Load.Ok(tracks) }

    /** Играть треки из каталога Apple: звук ищется на YouTube в момент запуска. */
    fun playApple(tracks: List<Track>, index: Int) {
        tracks.forEach { appleQueueTracks["apple:${it.id}"] = it }
        ytPlay(tracks.map { t ->
            YtVideo("apple:${t.id}", t.title, t.artist, t.coverUrl, (t.durationMs / 1000).toInt(), isArtTrack = true)
        }, index)
    }

    /** Настоящий id видео YouTube для элемента очереди (для треков Apple — поиск с кэшем). */
    suspend fun resolveYtId(v: YtVideo): String? {
        if (!v.id.startsWith("apple:")) return v.id
        val t = appleQueueTracks[v.id] ?: return null
        return runCatching { io { melodia.ytMatcher.resolve(t) } }.onFailure { message.value = it.message }.getOrNull()
    }

    fun loadYtPopular() = viewModelScope.launch {
        ytPopular.value = Load.Loading
        ytPopular.value = try { Load.Ok(io { melodia.youtube.popular() }) } catch (e: Exception) { Load.Err(e.readable()) }
    }

    fun ytSearch(q: String) {
        if (q.isBlank()) return
        viewModelScope.launch {
            ytResults.value = Load.Loading
            ytResults.value = try {
                val found = io { melodia.youtube.search(q) }
                resolveCovers(found)
                Load.Ok(withCachedCovers(found))
            } catch (e: Exception) { Load.Err(e.readable()) }
        }
    }

    fun ytPlay(list: List<YtVideo>, index: Int) {
        player.pause() // музыка Яндекса не должна играть поверх
        ytQueue.value = list
        ytIndex.value = index
        resetYtProgress()
        if (current != Screen.YouTubePlayer) open(Screen.YouTubePlayer)
    }

    fun ytNext() { if (ytIndex.value < ytQueue.value.lastIndex) { ytIndex.value++; resetYtProgress() } }
    fun ytPrev() { if (ytIndex.value > 0) { ytIndex.value--; resetYtProgress() } }

    private fun resetYtProgress() {
        ytStarted.value = false
        ytPositionMs.value = 0
        ytDurationMs.value = 0
    }

    fun openImport() { importStatus.value = null; open(Screen.Import) }

    /**
     * Импорт: каждая строка списка ищется в Яндекс Музыке, найденные треки
     * складываются в новый плейлист вашего аккаунта (порядок сохраняется).
     */
    fun importPlaylist(title: String, text: String) {
        val lines = text.lines()
            .map { it.trim().trimStart('-', '•', '*', ' ').replace(Regex("^\\d+[.)]\\s*"), "") }
            .filter { it.length >= 2 }
            .distinct()
        if (lines.isEmpty()) { importStatus.value = "Список пуст"; return }
        if (importRunning.value) return
        importRunning.value = true
        viewModelScope.launch {
            val found = mutableListOf<Track>()
            val missed = mutableListOf<String>()
            lines.forEachIndexed { i, line ->
                importStatus.value = "Ищу ${i + 1} из ${lines.size}: $line"
                val t = runCatching { io { yandex.findTrack(line) } }.getOrNull()
                if (t != null && found.none { it.id == t.id }) found += t else if (t == null) missed += line
            }
            importStatus.value = if (found.isEmpty()) {
                "Ничего не найдено"
            } else try {
                // в API треки вставляются в начало, поэтому передаём в обратном порядке
                io { yandex.createPlaylistWith(title.ifBlank { "Импорт" }, found.reversed()) }
                loadHome()
                buildString {
                    append("Готово: плейлист «${title.ifBlank { "Импорт" }}», найдено ${found.size} из ${lines.size}.")
                    if (missed.isNotEmpty()) append("\nНе найдено: ").append(missed.take(10).joinToString("; "))
                    if (missed.size > 10) append(" и ещё ${missed.size - 10}")
                }
            } catch (e: Exception) {
                "Не удалось создать плейлист: ${e.readable()}"
            }
            importRunning.value = false
        }
    }

    fun currentTrack(): Track? = player.state.value.mediaId?.let { id ->
        currentQueue.find { it.id == id } ?: offlineTracks.value.find { it.id == id }
    }

    fun showMenu(t: Track?) { menuTrack.value = t }

    fun openArtistById(id: String, name: String) = openArtist(Artist(id, name, null))

    fun openAlbumById(id: String, title: String) = openList(title) { yandex.albumTracks(id) }

    fun openAlbum(a: Album) = openList(a.title) { yandex.albumTracks(a.id) }

    fun openPlaylist(p: Playlist) = openList(p.title) { yandex.playlistTracks(p) }

    private fun openList(title: String, loader: () -> List<Track>) {
        listBook.value = null
        open(Screen.TrackList(title))
        viewModelScope.launch {
            trackList.value = Load.Loading
            trackList.value = try { Load.Ok(io(loader)) } catch (e: Exception) { Load.Err(e.readable()) }
        }
    }

    fun loadMyBooks() = viewModelScope.launch {
        myBooks.value = Load.Loading
        myBooks.value = try { Load.Ok(io { yandex.likedAudiobooks() }) } catch (e: Exception) { Load.Err(e.readable()) }
    }

    fun searchBooks(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            bookResults.value = Load.Loading
            bookResults.value = try { Load.Ok(io { yandex.searchAudiobooks(query) }) } catch (e: Exception) { Load.Err(e.readable()) }
        }
    }

    fun openBook(a: Album) {
        openList(a.title) { yandex.albumTracks(a.id) }
        listBook.value = a
    }

    fun progressFor(albumId: String): BookProgress? = bookProgress.value.find { it.albumId == albumId }

    /** Запуск главы книги: с сохранённой скоростью, место будет запоминаться. */
    fun playBook(book: Album, chapters: List<Track>, index: Int, positionMs: Long = 0) {
        val speed = progressFor(book.id)?.speed ?: 1f
        playingBook.value = book
        currentQueue = chapters
        player.play(chapters, index, positionMs, speed)
        open(Screen.Player)
    }

    /** «Продолжить»: та же глава и минута, где остановились. */
    fun resumeBook(p: BookProgress) = viewModelScope.launch {
        try {
            val chapters = io { yandex.albumTracks(p.albumId) }
            val book = Album(p.albumId, p.title, p.author, p.coverUrl, chapters.size)
            playBook(book, chapters, p.chapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0)), p.positionMs)
        } catch (e: Exception) {
            message.value = e.readable()
        }
    }

    fun forgetBook(albumId: String) {
        books.remove(albumId)
        bookProgress.value = books.all()
    }

    fun cycleSpeed() {
        val steps = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
        val cur = player.state.value.speed
        val next = steps.firstOrNull { it > cur + 0.01f } ?: steps.first()
        player.setSpeed(next)
        player.refresh()
        saveBookProgress(speedOverride = next)
    }

    private fun saveBookProgress(speedOverride: Float? = null) {
        val book = playingBook.value ?: return
        val s = player.state.value
        val id = s.mediaId ?: return
        val index = currentQueue.indexOfFirst { it.id == id }
        if (index < 0) return
        books.save(
            BookProgress(
                albumId = book.id, title = book.title, author = book.artist, coverUrl = book.coverUrl,
                chapterIndex = index, chapterCount = currentQueue.size, positionMs = s.positionMs,
                speed = speedOverride ?: s.speed, updatedAt = System.currentTimeMillis(),
            )
        )
        bookProgress.value = books.all()
    }

    fun search(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            searchResults.value = Load.Loading
            searchResults.value = try { Load.Ok(io { yandex.searchAll(query) }) } catch (e: Exception) { Load.Err(e.readable()) }
        }
    }

    fun playWave() = viewModelScope.launch {
        try {
            val tracks = io { yandex.myWave() }
            saveBookProgress()
            playingBook.value = null
            currentQueue = tracks
            player.play(tracks)
            open(Screen.Player)
        } catch (e: Exception) {
            message.value = e.readable()
        }
    }

    fun play(tracks: List<Track>, index: Int, shuffle: Boolean = false) {
        val queue = if (shuffle) tracks.shuffled() else tracks
        val start = if (shuffle) 0 else index
        queue.getOrNull(start)?.let(::rememberPlayed)
        saveBookProgress()
        playingBook.value = null
        currentQueue = queue
        player.play(queue, start)
        open(Screen.Player)
    }

    override fun onCleared() {
        player.release()
        super.onCleared()
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    private fun Exception.readable(): String = when {
        this is ApiException && code == 401 -> "Сессия истекла, войдите заново"
        this is java.net.UnknownHostException -> "Нет подключения к интернету"
        else -> message ?: javaClass.simpleName
    }
}
