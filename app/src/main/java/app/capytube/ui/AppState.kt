package app.capytube.ui

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.capytube.Actions
import app.capytube.App
import app.capytube.Notice
import app.capytube.R
import app.capytube.data.Captions
import app.capytube.data.ChannelItem
import app.capytube.data.FeedFilter
import app.capytube.data.FeedItem
import app.capytube.data.Line
import app.capytube.data.PlaylistItem
import app.capytube.data.VideoItem
import app.capytube.data.attempt
import app.capytube.data.auth.Account
import app.capytube.data.extractor.PageOf
import app.capytube.data.extractor.best
import app.capytube.data.extractor.toFeed
import app.capytube.data.innertube.FeedParser
import app.capytube.data.innertube.InnerTube
import app.capytube.data.local.ChannelPrefs
import app.capytube.data.local.Followed
import app.capytube.data.local.Saved
import app.capytube.data.local.Choice
import app.capytube.data.local.Switch
import app.capytube.data.thumbnailOf
import app.capytube.player.PlaybackService
import app.capytube.player.PlayerConnection
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList.YouTube
import org.schabi.newpipe.extractor.StreamingService.LinkType
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory as Filters
import org.schabi.newpipe.extractor.stream.StreamInfo

/** A list that loads page by page. Used by every screen that scrolls. */
class Paged<T>(
    private val scope: CoroutineScope,
    private val key: (T) -> Any,
    private val load: suspend (Page?) -> PageOf<T>,
) {
    var items by mutableStateOf<List<T>>(emptyList()); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<Throwable?>(null); private set
    var hasMore by mutableStateOf(true); private set
    private var next: Page? = null
    private var job: Job? = null

    /** Shows [saved] items until a refresh brings new ones. */
    fun seed(saved: List<T>) {
        if (items.isEmpty()) {
            items = saved
            hasMore = false
        }
    }

    fun more() {
        if (loading || !hasMore || error != null) return
        fetch(reset = false)
    }

    fun refresh() = fetch(reset = true)

    /** Loads anew from nothing, as YouTube does: the skeleton shows until the fresh items are in. */
    fun reload() {
        items = emptyList()
        hasMore = true
        fetch(reset = true)
    }

    fun retry() = fetch(reset = items.isEmpty())

    private fun fetch(reset: Boolean) {
        job?.cancel()
        loading = true
        error = null
        job = scope.launch {
            attempt { load(if (reset) null else next) }
                .onSuccess { page ->
                    // YouTube repeats items between pages; a list with equal keys would crash.
                    items = ((if (reset) emptyList() else items) + page.items).distinctBy(key)
                    next = page.next
                    hasMore = page.next != null
                }
                .onFailure {
                    Log.w("CapyTube", "A list did not load", it)
                    error = it
                }
            loading = false
        }
    }
}

/** A page on the back stack. It keeps its data, so going back is instant. */
sealed class Screen(parent: CoroutineScope) {
    protected val scope = parent + SupervisorJob(parent.coroutineContext[Job])
    val id = UUID.randomUUID().toString()
    fun close() = scope.cancel()

    class Home(private val app: App, parent: CoroutineScope) : Screen(parent) {
        val feed = Paged<FeedItem>(scope, FeedItem::key) { page ->
            // An account that is out of reach must not leave the page emptier than none at all.
            val signedIn = app.account.auth() != null && app.account.problem == null
            val result = app.youtube.home(app.dao.followed().first().map { it.url }, app.dao.history().first().map { it.id }, page, signedIn)
            if (page == null) app.homeCache.write(result.items.filterIsInstance<VideoItem>())
            result
        }

        /** The account's own playlists, shown on Home and in the library without searching. */
        val playlists = Paged<FeedItem>(scope, FeedItem::key) { app.youtube.feed(InnerTube.PLAYLISTS, it) }

        fun reload() {
            feed.reload()
            if (app.account.state != Account.State.SignedOut) playlists.reload()
        }

        init { reload() }
    }

    class Shorts(app: App, parent: CoroutineScope) : Screen(parent) {
        val videos = Paged(scope, VideoItem::id) { app.youtube.shorts(it) }.also { it.refresh() }
        var page = 0
    }

    class Following(app: App, parent: CoroutineScope) : Screen(parent) {
        val feed = Paged<FeedItem>(scope, FeedItem::key) { page ->
            // The account's own feed if it answers, otherwise the channels followed on this phone.
            val own = if (app.account.state == Account.State.SignedOut) null
            else attempt { app.youtube.feed(InnerTube.SUBSCRIPTIONS, page) }.getOrNull()?.takeIf { it.items.isNotEmpty() || page != null }
            own ?: PageOf(app.youtube.following(app.dao.followed().first().map { it.url }), null)
        }.also { it.refresh() }
    }

    class Search(private val app: App, parent: CoroutineScope) : Screen(parent) {
        var query by mutableStateOf(""); private set
        var suggestions by mutableStateOf<List<String>>(emptyList()); private set
        var results by mutableStateOf<Paged<FeedItem>?>(null); private set
        private var typing: Job? = null

        fun type(text: String) {
            query = text
            results = null
            typing?.cancel()
            typing = scope.launch {
                delay(180)
                suggestions = if (text.isBlank()) emptyList() else attempt { app.youtube.suggestions(text) }.getOrDefault(emptyList())
            }
        }

        /** What to look for: everything, or only videos, channels or playlists. */
        var kind by mutableStateOf(KINDS.first()); private set

        fun submit(text: String, only: String = kind) {
            if (text.isBlank()) return
            typing?.cancel()
            query = text.trim()
            kind = only
            suggestions = emptyList()
            if (!app.settings.isOn(Switch.Incognito)) app.background.launch { app.settings.addSearch(query) }
            results = Paged(scope, FeedItem::key) { app.youtube.search(query, only, it) }.also { it.refresh() }
        }

        companion object {
            val KINDS = listOf(Filters.ALL, Filters.VIDEOS, Filters.CHANNELS, Filters.PLAYLISTS)
        }
    }

    class Channel(private val app: App, parent: CoroutineScope, val item: ChannelItem) : Screen(parent) {
        var info by mutableStateOf<ChannelInfo?>(null); private set
        var error by mutableStateOf<Throwable?>(null); private set
        var tab by mutableIntStateOf(0); private set
        var tabs by mutableStateOf<List<Pair<String, Paged<FeedItem>>>>(emptyList()); private set

        init { load() }

        fun load() {
            error = null
            scope.launch {
                attempt { app.youtube.channel(item.url) }.onSuccess { channel ->
                    tabs = channel.tabs.map { handler ->
                        handler.contentFilters.first() to Paged(scope, FeedItem::key) { app.youtube.channelTab(handler, it) }
                    }
                    info = channel
                    select(0)
                }.onFailure { error = it }
            }
        }

        fun select(index: Int) {
            tab = index
            tabs.getOrNull(index)?.second?.run { if (items.isEmpty()) refresh() }
        }
    }

    /** A list that comes from YouTube: a playlist, or one of the account's own feeds. */
    class Playlist(app: App, parent: CoroutineScope, val title: String, url: String?, browseId: String?) : Screen(parent) {
        val videos = Paged<FeedItem>(scope, FeedItem::key) { page ->
            url?.let { app.youtube.mix(it, page) }?.let { return@Paged it }
            val id = browseId ?: url?.substringAfter("list=", "")?.substringBefore('&')
            val own = browseId != null || (id != null && app.account.state != Account.State.SignedOut && !id.startsWith("UU") && !FeedParser.isMix(id))
            // Private playlists open only with the account; public ones work either way. An empty
            // first page from the account is how YouTube says "not one of yours".
            if (browseId == null && !own) app.youtube.playlist(url!!, page)
            else {
                val answer = attempt { app.youtube.feed(browseId ?: "VL$id", page) }
                if (url == null) answer.getOrThrow()
                else answer.getOrNull()?.takeIf { it.items.isNotEmpty() || page != null } ?: app.youtube.playlist(url, page)
            }
        }.also { it.refresh() }
    }

    /** One of the lists kept on this phone, see [Saved]. "history" is the watch history. */
    class Mine(parent: CoroutineScope, val list: String, val title: String) : Screen(parent)

    class Library(parent: CoroutineScope) : Screen(parent)
    class Settings(parent: CoroutineScope) : Screen(parent)
    class CapySettings(parent: CoroutineScope) : Screen(parent)
    class Blocked(parent: CoroutineScope) : Screen(parent)
    class WebSignIn(parent: CoroutineScope) : Screen(parent)
}

/** A language the video has subtitles in. */
data class CaptionTrack(val label: String, val language: String, val url: String, val automatic: Boolean)

/** The video being watched, independent of which screen is behind it. */
class Watching(private val app: App, parent: CoroutineScope, first: VideoItem) {
    private val scope = parent + SupervisorJob(parent.coroutineContext[Job])
    var video by mutableStateOf(first); private set
    var info by mutableStateOf<StreamInfo?>(null); private set
    var error by mutableStateOf<Throwable?>(null); private set
    /** It plays, but there is nothing to show about it. */
    var pageless by mutableStateOf(false); private set
    var dislikes by mutableStateOf<Long?>(null); private set
    var honestTitle by mutableStateOf<String?>(null); private set
    var tracks by mutableStateOf<List<CaptionTrack>>(emptyList()); private set
    var captions by mutableStateOf<CaptionTrack?>(null); private set
    var lines by mutableStateOf<List<Line>>(emptyList()); private set
    var transcript by mutableStateOf<List<Line>?>(null); private set
    var replayed by mutableStateOf<List<Float>?>(null); private set
    val comments = Paged<CommentsInfoItem>(scope, { it.commentId ?: it }) { app.youtube.comments(video.id, it) }
    val title get() = honestTitle ?: info?.name ?: video.title

    init { load() }

    fun load() {
        error = null
        scope.launch {
            attempt { app.resolver.info(video.id) }.onSuccess { i ->
                info = i
                video = video.copy(
                    title = i.name, channel = i.uploaderName.orEmpty(), channelUrl = i.uploaderUrl, channelAvatar = i.uploaderAvatars.best(100),
                    thumbnail = i.thumbnails.best(480) ?: thumbnailOf(i.id), durationSec = i.duration.coerceAtLeast(0), isShort = i.isShortFormContent,
                )
                tracks = i.subtitles.filter { it.isUrl }.map { CaptionTrack(it.displayLanguageName, it.languageTag, it.content, it.isAutoGenerated) }
                    .sortedBy { it.automatic }
            }.onFailure {
                // Downloads, and videos only the second source can open, play without their page.
                val known = if (app.dao.savedOne(Saved.DOWNLOADED, video.id) != null) video else attempt { app.resolver.backup(video.id).video }.getOrNull()
                if (known != null) { video = known; pageless = true } else error = it
            }
        }
        if (app.settings.isOn(Switch.Dislikes)) scope.launch { dislikes = app.community.dislikes(video.id) }
        if (app.settings.isOn(Switch.HonestTitles)) scope.launch { honestTitle = app.community.title(video.id) }
    }

    /** Only asked for once the seek bar is on screen: the answer is large. */
    fun loadReplayed() {
        if (replayed != null) return
        replayed = emptyList()
        scope.launch { attempt { app.innerTube.mostReplayed(video.id) }.onSuccess { replayed = it } }
    }

    private var captionJob: Job? = null

    /** [from] is where the viewer is, so the translation starts there. */
    fun showCaptions(track: CaptionTrack?, from: Long = 0) {
        captions = track
        lines = emptyList()
        transcript = null
        captionJob?.cancel()
        if (track != null) captionJob = scope.launch { read(track, from) { lines = it } }
    }

    fun showCaptions(language: String) {
        tracks.firstOrNull { it.language == language }?.let(::showCaptions)
    }

    /** What was said: the subtitles on screen, or else the first ones the video has. */
    fun loadTranscript() {
        if (captions != null || transcript != null) return
        val track = tracks.firstOrNull() ?: run { transcript = emptyList(); return }
        scope.launch { read(track, 0) { transcript = it } }
    }

    /** Shows the lines as soon as they are there, then again each time some more are translated. */
    private suspend fun read(track: CaptionTrack, from: Long, show: (List<Line>) -> Unit) {
        var all = attempt { app.captions.load(track.url) }.getOrElse { return show(emptyList()) }
        show(all)
        val mine = Locale.getDefault().language
        if (!app.settings.isOn(Switch.TranslateCaptions) || track.language.startsWith(mine)) return
        tracks.firstOrNull { !it.automatic && it.language.startsWith(mine) }?.let { own ->
            attempt { app.captions.load(own.url) }.onSuccess { return show(Captions.pair(all, it)) }
        }
        val start = all.indexOfFirst { it.endMs >= from }.coerceAtLeast(0) / CHUNK
        val chunks = all.indices.chunked(CHUNK)
        for (i in chunks.indices.map { (it + start) % chunks.size }) {
            val part = attempt { app.captions.translate(all.slice(chunks[i]), mine) }.getOrElse { return }
            all = all.toMutableList().apply { part.forEachIndexed { k, line -> set(chunks[i].first() + k, line) } }
            show(all)
        }
    }

    fun close() = scope.cancel()

    private companion object {
        const val CHUNK = 40
    }
}

class AppState(application: Application) : AndroidViewModel(application) {
    val app = application as App
    val player = PlayerConnection(app)

    /** For work that outlives the button that started it, such as an update. */
    val viewScope get() = viewModelScope

    // ponytail: the stack lives in memory; after Android kills the process the app opens at Home.
    val stack = mutableStateListOf<Screen>(Screen.Home(app, viewModelScope))
    var watching by mutableStateOf<Watching?>(null); private set
    var expanded by mutableStateOf(false)

    /** The signed-in account's name and picture, once YouTube has said them. */
    var profile by mutableStateOf<app.capytube.data.innertube.Profile?>(null); private set

    private fun loadProfile() {
        if (app.account.state == Account.State.SignedOut) { profile = null; return }
        viewModelScope.launch { attempt { app.innerTube.profile() }.onSuccess { profile = it } }
    }

    /** The video whose menu is open. */
    var menu by mutableStateOf<VideoItem?>(null)

    /** The system ended the app while it was playing. */
    var cutOff by mutableStateOf(false)

    val filter: StateFlow<FeedFilter> = combine(app.dao.blocked(), app.settings.switches, app.dao.history()) { blocked, switches, history ->
        val watched = if (switches.getValue(Switch.HideWatched)) {
            history.filter { it.durationSec > 0 && it.positionMs > it.durationSec * 800 }.mapTo(HashSet()) { it.id }
        } else emptySet()
        FeedFilter.of(blocked, switches.getValue(Switch.HideShorts), watched)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, FeedFilter())

    /** By video id, how much of it has been watched, for the line on its cover. */
    val seen: StateFlow<Map<String, Float>> = app.dao.history().map { list ->
        list.filter { it.durationSec > 0 }.associate { it.id to (it.positionMs / (it.durationSec * 1000f)).coerceIn(0f, 1f) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** The picture covers the whole screen in full screen, even if its edges are lost. */
    var fill by mutableStateOf(false)

    init {
        viewModelScope.launch { cutOff = app.wasCutOff() }
        loadProfile()
        // The page the app opens at, unless something else was opened first.
        viewModelScope.launch {
            val start = app.settings.read(Choice.StartPage)
            if (stack.size == 1 && watching == null) when (start) {
                1 -> openShorts()
                2 -> openFollowing()
                3 -> openLibrary()
            }
        }
        // The screen was thrown away while the sound went on: pick up what is playing.
        if (PlaybackService.running) viewModelScope.launch {
            val item = attempt { player.connect() }.getOrNull()?.currentMediaItem ?: return@launch
            if (watching == null) show(VideoItem(item.mediaId, item.mediaMetadata.title?.toString().orEmpty(), item.mediaMetadata.artist?.toString().orEmpty()))
        }
    }

    fun open(screen: Screen) {
        expanded = false
        stack += screen
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex).close()
    }

    private fun openTab(make: () -> Screen, same: (Screen) -> Boolean) {
        expanded = false
        if (same(stack.last())) return
        while (stack.size > 1) stack.removeAt(stack.lastIndex).close()
        if (!same(stack.last())) stack += make()
    }

    /** Home again when already there loads it anew, as the logo on it does. */
    fun openHome() {
        if (stack.size == 1 && !expanded) (stack.first() as Screen.Home).reload()
        openTab({ error("Home is always at the bottom") }) { it is Screen.Home }
    }
    fun openShorts() = openTab({ stopWatching(); Screen.Shorts(app, viewModelScope) }) { it is Screen.Shorts }
    fun openFollowing() = openTab({ Screen.Following(app, viewModelScope) }) { it is Screen.Following }
    fun openSearch() = open(Screen.Search(app, viewModelScope))
    fun openLibrary() = openTab({ Screen.Library(viewModelScope) }) { it is Screen.Library }

    fun openSettings() = open(Screen.Settings(viewModelScope))
    fun openBlocked() = open(Screen.Blocked(viewModelScope))
    fun openCapySettings() = open(Screen.CapySettings(viewModelScope))
    fun openWebSignIn() = open(Screen.WebSignIn(viewModelScope))
    fun openMine(list: String, title: Int) = openMine(list, app.getString(title))
    fun openMine(list: String, title: String) = open(Screen.Mine(viewModelScope, list, title))
    fun openAccountFeed(browseId: String, title: String) = open(Screen.Playlist(app, viewModelScope, title, null, browseId))

    fun open(item: FeedItem) {
        when (item) {
            is VideoItem -> watch(item)
            is ChannelItem -> open(Screen.Channel(app, viewModelScope, item))
            is PlaylistItem -> open(Screen.Playlist(app, viewModelScope, item.title, item.url, null))
        }
    }

    fun openChannel(url: String?, name: String) {
        if (url != null) open(ChannelItem(url, name, null))
    }

    fun playAll(videos: List<VideoItem>, shuffled: Boolean = false) {
        val list = (if (shuffled) videos.shuffled() else videos).filterNot { it.isLive }.take(200)
        val first = list.firstOrNull() ?: return
        // Started anew even if its first video is the one playing.
        watching?.close()
        watching = null
        watch(first, startMs = 0, next = list.drop(1))
    }

    fun watch(video: VideoItem, startMs: Long? = null, next: List<VideoItem>? = null) {
        if (stack.last() is Screen.Shorts) back()
        expanded = true
        if (watching?.video?.id == video.id) {
            if (startMs != null) player.controller?.seekTo(startMs)
            return
        }
        show(video)
        viewModelScope.launch {
            val saved = app.dao.watched(video.id)
            val resume = saved?.positionMs?.takeIf { it < saved.durationSec * 950 } ?: 0
            val prefs = prefsOf(video.channelUrl)
            // A second tap may have come in while we were reading.
            val speed = prefs?.speed ?: (app.settings.read(Choice.Speed) / 100f)
            if (watching?.video?.id == video.id) player.play(video.id, startMs ?: resume, speed, prefs?.height?.takeIf { it > 0 } ?: app.settings.quality.first(), next)
        }
    }

    private fun show(video: VideoItem) {
        watching?.close()
        val now = Watching(app, viewModelScope, video)
        watching = now
        viewModelScope.launch {
            // Subtitles are known only once the page has loaded.
            androidx.compose.runtime.snapshotFlow { now.info }.first { it != null }
            val kept = prefsOf(now.video.channelUrl)?.captions
            if (kept != null) now.showCaptions(kept)
            else if (app.settings.isOn(Switch.CaptionsAlways)) {
                // Subtitles in the phone's language if there are some, otherwise the first ones.
                val mine = Locale.getDefault().language
                (now.tracks.firstOrNull { !it.automatic && it.language.startsWith(mine) } ?: now.tracks.firstOrNull { it.language.startsWith(mine) } ?: now.tracks.firstOrNull())?.let(now::showCaptions)
            }
        }
    }

    /** The player went on by itself, through the queue. */
    fun onPlayerMoved(id: String) {
        val now = watching ?: return
        if (now.video.id == id) return
        val queued = player.controller?.currentMediaItem?.mediaMetadata
        show(VideoItem(id, queued?.title?.toString().orEmpty(), queued?.artist?.toString().orEmpty()))
    }

    fun onEnded() {
        val now = watching ?: return
        if (!app.settings.isOn(Switch.Autoplay) || app.tuning.stopAfterVideo) return
        val candidates = now.info?.relatedItems?.toFeed().orEmpty().filterIsInstance<VideoItem>()
            .filter { filter.value.allows(it) && !it.isShort && !it.isLive }.take(8)
        viewModelScope.launch {
            // Some videos cannot be played, and nobody may be looking: take the first that can.
            val next = candidates.firstOrNull { attempt { app.resolver.playable(it.id) }.isSuccess } ?: return@launch
            if (watching !== now || !player.hasEnded) return@launch
            val open = expanded
            watch(next)
            expanded = open
        }
    }

    fun enqueue(video: VideoItem, next: Boolean) {
        if (watching == null) return watch(video)
        viewModelScope.launch {
            attempt { player.enqueue(video, next) }
            app.notices.emit(Notice.Text(R.string.queued))
        }
    }

    private suspend fun prefsOf(channel: String?): ChannelPrefs? =
        if (channel == null || !app.settings.isOn(Switch.RememberChannel)) null else app.dao.prefs(channel)

    /** Keeps a choice for the next video of the same channel. */
    fun remember(change: ChannelPrefs.() -> ChannelPrefs) {
        val channel = watching?.video?.channelUrl ?: return
        if (!app.settings.isOn(Switch.RememberChannel)) return
        app.background.launch { app.dao.setPrefs((app.dao.prefs(channel) ?: ChannelPrefs(channel)).change()) }
    }

    fun retry(failed: Watching) {
        failed.load()
        viewModelScope.launch { player.play(failed.video.id, 0) }
    }

    fun stopWatching() {
        player.stop()
        watching?.close()
        watching = null
        expanded = false
        app.tuning.clearLoop()
    }

    fun download(video: VideoItem, height: Int) {
        app.background.launch {
            attempt { app.offline.download(video, height) }
                .onSuccess { app.notices.emit(Notice.Text(R.string.download_started)) }
                .onFailure {
                    Log.w("CapyTube", "Download failed", it)
                    app.notices.emit(Notice.Text(R.string.download_failed))
                }
        }
    }

    /** Leaves a normal file in the phone's gallery. */
    fun saveToPhone(video: VideoItem) {
        app.background.launch {
            app.notices.emit(Notice.Text(R.string.saving_to_phone))
            attempt { app.offline.saveToPhone(video) }
                .onSuccess { app.notices.emit(Notice.Text(R.string.saved_to_phone)) }
                .onFailure {
                    Log.w("CapyTube", "Not saved to the phone", it)
                    app.notices.emit(Notice.Text(R.string.save_to_phone_failed))
                }
        }
    }

    fun addToPlaylist(video: VideoItem, name: String) {
        app.background.launch {
            app.dao.save(Saved.of(Saved.PLAYLIST + name.trim(), video))
            app.notices.emit(Notice.Text(R.string.added_to_playlist))
        }
    }

    fun saveForLater(video: VideoItem, on: Boolean) {
        app.background.launch {
            app.actions.saveForLater(video, on)
            if (on && app.settings.isOn(Switch.AutoDownload)) attempt { app.offline.download(video, 720, onlyOnWifi = true) }
            app.notices.emit(Notice.Text(if (on) R.string.saved_later else R.string.removed_later))
        }
    }

    /** Opens a YouTube link or the text another app shared. Returns false if there is none. */
    fun openLink(text: String): Boolean {
        val url = Regex("https?://\\S+").find(text)?.value ?: return false
        return attempt {
            when (YouTube.getLinkTypeByUrl(url)) {
                LinkType.STREAM -> {
                    val start = Regex("[?&#](?:t|start)=(\\d+)").find(url)?.groupValues?.get(1)?.toLong()
                    watch(VideoItem(YouTube.streamLHFactory.getId(url), title = ""), start?.times(1000))
                }
                LinkType.CHANNEL -> open(ChannelItem(url, "", null))
                LinkType.PLAYLIST -> open(PlaylistItem(url, "", null, null))
                else -> error("Not a YouTube link")
            }
        }.isSuccess
    }

    fun toggleFollow(url: String, name: String, avatar: String?, followed: Boolean) {
        app.background.launch { app.actions.follow(Followed(url, name, avatar), on = !followed) }
    }

    /** Back on screen: the moment to renew the token and to send what had to wait. */
    fun onVisible() {
        if (app.account.state == Account.State.SignedOut) return
        viewModelScope.launch {
            attempt { app.actions.flush() }
            if (!synced) syncChannels()
        }
    }

    private var synced = false

    /** Channels subscribed to elsewhere appear here as well. */
    private suspend fun syncChannels() {
        // Something still waiting to be sent may be the end of a subscription. Do not bring it back.
        if (app.dao.pending().isNotEmpty()) return
        attempt { app.innerTube.subscriptions() }.onSuccess { theirs ->
            synced = true
            val ours = app.dao.followed().first().mapTo(HashSet()) { it.url }
            app.dao.followAll(theirs.filter { it.url !in ours })
        }
    }

    /** After signing in or out the personal pages are no longer right. */
    fun onAccountChanged() {
        synced = false
        loadProfile()
        if (app.account.state is Account.State.Web) viewModelScope.launch { attempt { app.innerTube.accountName() }.getOrNull()?.let { app.account.named(it) } }
        (stack.first() as Screen.Home).reload()
        onVisible()
    }
}
