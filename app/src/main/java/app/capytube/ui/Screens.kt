package app.capytube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.capytube.R
import app.capytube.data.extractor.best
import coil3.compose.AsyncImage
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs

@Composable
fun LargeTitle(text: String) =
    Text(text, Modifier.padding(20.dp, 14.dp, 20.dp, 12.dp), style = MaterialTheme.typography.headlineLarge)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(20.dp, 22.dp, 20.dp, 10.dp), style = MaterialTheme.typography.headlineSmall)

@Composable
fun HomeScreen(screen: Screen.Home, state: AppState, padding: PaddingValues) {
    val context = LocalContext.current
    Refreshable(screen.feed, padding) {
        FeedList(screen.feed, state, padding, hero = true) {
            item(key = "title") { LargeTitle(stringResource(R.string.home)) }
            item(key = "hints") {
                Column {
                    UpdateCard(state)
                    AccountProblem(state)
                    if (state.cutOff) HintCard(Icons.Headphones, stringResource(R.string.cut_off), { state.cutOff = false }) {
                        PillButton(stringResource(R.string.open_settings), filled = true) { state.cutOff = false; openAppSettings(context, context.packageName) }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchScreen(screen: Screen.Search, state: AppState, padding: PaddingValues) {
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun submit(text: String) { focusManager.clearFocus(); keyboard?.hide(); screen.submit(text) }
    LaunchedEffect(Unit) { if (screen.results == null) focus.requestFocus() }

    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        LargeTitle(stringResource(R.string.search))
        Row(
            Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 12.dp).height(48.dp).background(colors.surfaceVariant, Pill).padding(start = 15.dp, end = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Search, null, Modifier.size(22.dp), colors.onSurfaceVariant)
            Spacer(Modifier.width(9.dp))
            BasicTextField(
                screen.query, screen::type, Modifier.weight(1f).focusRequester(focus), singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions { submit(screen.query) },
                decorationBox = { field ->
                    if (screen.query.isEmpty()) OneLine(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                    field()
                },
            )
            if (screen.query.isNotEmpty()) {
                IconAction(Icons.Close, stringResource(R.string.clear), size = 20.dp, tint = colors.onSurfaceVariant) { screen.type(""); focus.requestFocus() }
            }
        }
        val bottom = PaddingValues(bottom = padding.calculateBottomPadding())
        val results = screen.results
        when {
            results != null -> FeedList(results, state, PaddingValues(top = 4.dp, bottom = bottom.calculateBottomPadding()), browsing = true)
            screen.suggestions.isEmpty() -> Message(stringResource(R.string.search_start))
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = bottom) {
                item {
                    Group {
                        screen.suggestions.forEachIndexed { i, text ->
                            if (i > 0) RowDivider(50.dp)
                            Row(Modifier.fillMaxWidth().pressable { submit(text) }.padding(16.dp, 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Search, null, Modifier.size(19.dp), colors.onSurfaceVariant)
                                OneLine(text, Modifier.padding(start = 15.dp), MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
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
    }
}
