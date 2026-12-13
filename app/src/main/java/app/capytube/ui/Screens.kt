package app.capytube.ui

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.capytube.Notice
import app.capytube.R
import app.capytube.data.FeedItem
import app.capytube.data.PlaylistItem
import app.capytube.data.VideoItem
import app.capytube.data.attempt
import app.capytube.data.extractor.best
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(20.dp, 22.dp, 20.dp, 10.dp), style = MaterialTheme.typography.headlineSmall)

@Composable
fun HomeScreen(screen: Screen.Home, state: AppState, padding: PaddingValues) {
    val context = LocalContext.current
    Refreshable(screen.feed, padding) {
        FeedList(screen.feed, state, padding, hero = true) {
            item(key = "title") { Brand(screen.feed.loading, screen::reload) }
            item(key = "hints") {
                Column {
                    AccountProblem(state)
                    if (state.cutOff) HintCard(Icons.Headphones, stringResource(R.string.cut_off), { state.cutOff = false }) {
                        PillButton(stringResource(R.string.open_settings), filled = true) { state.cutOff = false; openAppSettings(context, context.packageName) }
                    }
                }
            }
            item(key = "playlists") { AccountPlaylists(screen.playlists, state) }
        }
    }
}

/** The account's playlists in a row, there without searching for them. Nothing when signed out. */
@Composable
fun AccountPlaylists(playlists: Paged<FeedItem>, state: AppState) {
    if (state.app.account.state == app.capytube.data.auth.Account.State.SignedOut) return
    val lists = playlists.items.filterIsInstance<PlaylistItem>()
    if (lists.isEmpty() && !playlists.loading) return
    Column(Modifier.padding(bottom = 18.dp)) {
        Text(stringResource(R.string.my_playlists), Modifier.padding(20.dp, 4.dp, 20.dp, 10.dp), style = MaterialTheme.typography.titleLarge)
        if (lists.isEmpty()) CardsSkeleton()
        else androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(lists, key = { it.key }) { list -> PlaylistCard(list) { state.open(list) } }
        }
    }
}

/** The app's own mark and name, where other pages have their title. Tapping it loads Home anew. */
@Composable
private fun Brand(loading: Boolean, reload: () -> Unit) {
    // The head nods while Home is loading.
    val turn = androidx.compose.animation.core.rememberInfiniteTransition(label = "brand")
        .animateFloat(-8f, 8f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(420), androidx.compose.animation.core.RepeatMode.Reverse), label = "nod")
    val tilt by animateFloatAsState(if (loading) turn.value else 0f, label = "tilt")
    Row(Modifier.padding(18.dp, 12.dp, 20.dp, 12.dp).height(44.dp).pressable(onClick = reload), verticalAlignment = Alignment.CenterVertically) {
        // The drawing has wide margins because launchers cut it to shape; here only the head counts.
        Image(painterResource(R.drawable.ic_capy), stringResource(R.string.home), Modifier.size(40.dp).scale(1.95f).rotate(tilt))
        Text(stringResource(R.string.app_name), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.headlineLarge.copy(fontSize = 28.sp))
    }
}

/** Lies over the blurred page: a field at the top, and under it suggestions or results. */
@Composable
fun SearchScreen(screen: Screen.Search, state: AppState, padding: PaddingValues) {
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun submit(text: String) { focusManager.clearFocus(); keyboard?.hide(); screen.submit(text) }
    LaunchedEffect(screen) { if (screen.results == null) focus.requestFocus() }

    val searches by state.app.settings.searches.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    val listen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { heard ->
        heard.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(::submit)
    }
    // Results have pictures and small text of their own, so there the page steps back further.
    val veil by animateFloatAsState(if (screen.results != null) 0.86f else 0.66f, label = "veil")
    Column(
        Modifier.fillMaxSize().background(colors.background.copy(veil))
            // An empty spot closes the search, like clicking beside a window.
            .pointerInput(Unit) { detectTapGestures { state.back() } }.padding(top = padding.calculateTopPadding() + 8.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).height(50.dp).shadow(14.dp, Pill, ambientColor = Color.Black.copy(.12f), spotColor = Color.Black.copy(.2f))
                    .background(colors.surfaceContainerHigh, Pill).padding(start = 15.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Search, null, Modifier.size(21.dp), colors.primary)
                BasicTextField(
                    screen.query, screen::type, Modifier.weight(1f).padding(start = 10.dp).focusRequester(focus), singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions { submit(screen.query) },
                    decorationBox = { field ->
                        if (screen.query.isEmpty()) OneLine(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                        field()
                    },
                )
                if (screen.query.isEmpty()) {
                    IconAction(Icons.Mic, stringResource(R.string.voice_search), size = 20.dp, tint = colors.onSurfaceVariant) {
                        // Not every phone has something that listens.
                        attempt { listen.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)) }
                            .onFailure { state.app.notices.tryEmit(Notice.Text(R.string.voice_missing)) }
                    }
                } else {
                    IconAction(Icons.Close, stringResource(R.string.clear), size = 18.dp, tint = colors.onSurfaceVariant) { screen.type(""); focus.requestFocus() }
                }
            }
            Text(
                stringResource(R.string.close), Modifier.pressable(onClick = state::back).padding(14.dp, 13.dp), colors.secondary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
        val bottom = PaddingValues(top = 4.dp, bottom = padding.calculateBottomPadding())
        val results = screen.results
        if (results != null) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(16.dp, 0.dp, 16.dp, 8.dp), Arrangement.spacedBy(8.dp)) {
                Screen.Search.KINDS.zip(listOf(R.string.kind_all, R.string.tab_videos, R.string.kind_channels, R.string.tab_playlists)).forEach { (kind, name) ->
                    PillButton(stringResource(name), filled = kind == screen.kind) { screen.submit(screen.query, kind) }
                }
            }
            FeedList(results, state, bottom, browsing = true)
        } else LazyColumn(Modifier.fillMaxSize(), contentPadding = bottom) {
            // Before anything is typed, what was searched before.
            val past = screen.query.isEmpty()
            items(if (past) searches else screen.suggestions) { text ->
                Row(Modifier.fillMaxWidth().pressable { submit(text) }.padding(start = 31.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (past) Icons.History else Icons.Search, null, Modifier.size(18.dp), colors.onSurfaceVariant)
                    OneLine(text, Modifier.weight(1f).padding(start = 16.dp, top = 12.dp, bottom = 12.dp), MaterialTheme.typography.titleMedium)
                    if (past) IconAction(Icons.Close, stringResource(R.string.remove), size = 16.dp, tint = colors.onSurfaceVariant) { scope.launch { state.app.settings.removeSearch(text) } }
                }
            }
        }
    }
}

@Composable
fun ChannelScreen(screen: Screen.Channel, state: AppState, padding: PaddingValues) {
    val info = screen.info
    val error = screen.error
    val below = Modifier.padding(top = padding.calculateTopPadding() + 60.dp)
    when {
        error != null -> Box(below) { ErrorMessage(error, screen::load) }
        info == null -> Box(below) { Loading() }
        else -> {
            val bottom = PaddingValues(bottom = padding.calculateBottomPadding())
            val header: LazyListScope.() -> Unit = { item(key = "header") { ChannelHeader(screen, info, state) } }
            val current = screen.tabs.getOrNull(screen.tab)
            if (current != null) FeedList(current.second, state, bottom, browsing = true, header = header)
            else LazyColumn(contentPadding = bottom) { header(); item { Message(stringResource(R.string.empty)) } }
        }
    }
}

@Composable
private fun ChannelHeader(screen: Screen.Channel, info: ChannelInfo, state: AppState) {
    val colors = MaterialTheme.colorScheme
    val avatar = info.avatars.best(300)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(190.dp)) {
            AsyncImage(info.banners.best(1000) ?: avatar, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to colors.background)))
        }
        Column(Modifier.offset(y = (-46).dp).padding(horizontal = 20.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            Box(Modifier.background(colors.background, Pill).padding(4.dp)) { Avatar(avatar, 92.dp) }
            Text(info.name, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            if (info.subscriberCount >= 0) {
                Text(stringResource(R.string.subscribers, compact(info.subscriberCount)), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            FollowButton(state, info.url, info.name, avatar, Modifier.padding(top = 10.dp))
        }
        Row(
            Modifier.offset(y = (-26).dp).fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            Arrangement.spacedBy(8.dp),
        ) {
            screen.tabs.forEachIndexed { i, (name, _) -> PillButton(stringResource(tabName(name)), filled = i == screen.tab) { screen.select(i) } }
        }
    }
}

private fun tabName(id: String) = when (id) {
    ChannelTabs.VIDEOS -> R.string.tab_videos
    ChannelTabs.SHORTS -> R.string.tab_shorts
    ChannelTabs.LIVESTREAMS -> R.string.tab_livestreams
    ChannelTabs.PLAYLISTS -> R.string.tab_playlists
    else -> R.string.tab_other
}

@Composable
fun FollowButton(state: AppState, url: String, name: String, avatar: String?, modifier: Modifier = Modifier) {
    val followed by remember(url) { state.app.dao.isFollowed(url) }.collectAsStateWithLifecycle(false)
    PillButton(stringResource(if (followed) R.string.following else R.string.follow), modifier, filled = !followed) {
        state.toggleFollow(url, name, avatar, followed)
    }
}

@Composable
fun PlaylistScreen(screen: Screen.Playlist, state: AppState, padding: PaddingValues) {
    FeedList(
        screen.videos, state, PaddingValues(top = padding.calculateTopPadding() + 56.dp, bottom = padding.calculateBottomPadding()),
        compact = true, browsing = true,
    ) {
        item(key = "title") { LargeTitle(screen.title) }
        val videos = screen.videos.items.filterIsInstance<VideoItem>()
        if (videos.size > 1) item(key = "play") { PlayAll(videos, state) }
    }
}

@Composable
fun PlayAll(videos: List<VideoItem>, state: AppState) {
    Row(Modifier.padding(16.dp, 0.dp, 16.dp, 12.dp), Arrangement.spacedBy(9.dp)) {
        PillButton(stringResource(R.string.play_all), icon = Icons.Play, filled = true) { state.playAll(videos) }
        PillButton(stringResource(R.string.shuffle), icon = Icons.Shuffle) { state.playAll(videos, shuffled = true) }
    }
}
