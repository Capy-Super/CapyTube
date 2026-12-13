package app.capytube.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.capytube.R
import app.capytube.data.auth.Account
import app.capytube.data.innertube.InnerTube
import app.capytube.data.local.Followed
import app.capytube.data.local.Saved
import kotlinx.coroutines.launch

const val HISTORY = "history"

@Composable
fun LibraryScreen(state: AppState, padding: PaddingValues) {
    val history by remember { state.app.dao.history() }.collectAsStateWithLifecycle(emptyList())
    val later by remember { state.app.dao.saved(Saved.LATER) }.collectAsStateWithLifecycle(emptyList())
    val liked by remember { state.app.dao.saved(Saved.LIKED) }.collectAsStateWithLifecycle(emptyList())
    val downloaded by remember { state.app.dao.saved(Saved.DOWNLOADED) }.collectAsStateWithLifecycle(emptyList())
    val signedIn = state.app.account.state != Account.State.SignedOut
    val unfinished = remember(history) { history.filter { it.durationSec > 0 && it.positionMs in 10_000..it.durationSec * 950 }.take(12) }
    val mine by remember { state.app.dao.playlists() }.collectAsStateWithLifecycle(emptyList())

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item {
            Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { LargeTitle(stringResource(R.string.library)) }
                IconAction(Icons.Settings, stringResource(R.string.settings), onClick = state::openSettings)
            }
        }
        if (signedIn) item { ProfileCard(state, Modifier.padding(bottom = 14.dp)) }
        item {
            Group {
                Entry(Icons.Clock, R.string.watch_later, later.size) { state.openMine(Saved.LATER, R.string.watch_later) }
                RowDivider()
                Entry(Icons.Like, R.string.liked, liked.size) { state.openMine(Saved.LIKED, R.string.liked) }
                RowDivider()
                Entry(Icons.Download, R.string.downloads, downloaded.size) { state.openMine(Saved.DOWNLOADED, R.string.downloads) }
                RowDivider()
                Entry(Icons.History, R.string.history, history.size) { state.openMine(HISTORY, R.string.history) }
            }
        }
        if (signedIn) {
            item { SectionTitle(stringResource(R.string.youtube_account)) }
            item {
                Group {
                    val feeds = listOf(
                        Triple(Icons.Queue, R.string.my_playlists, InnerTube.PLAYLISTS), Triple(Icons.Clock, R.string.watch_later, InnerTube.LATER),
                        Triple(Icons.Like, R.string.liked, InnerTube.LIKED), Triple(Icons.History, R.string.history, InnerTube.HISTORY),
                    )
                    feeds.forEachIndexed { i, (icon, title, id) ->
                        if (i > 0) RowDivider()
                        val name = stringResource(title)
                        Entry(icon, title, 0) { state.openAccountFeed(id, name) }
                    }
                }
            }
        }
        if (signedIn) item { AccountPlaylists((state.stack.first() as Screen.Home).playlists, state) }
        if (mine.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.my_playlists)) }
            item {
                Group {
                    mine.forEachIndexed { i, list ->
                        if (i > 0) RowDivider()
                        SettingRow(Icons.Queue, list.title, Modifier.pressable(scale = 0.98f) { state.openMine(list.name, list.title) }) { Count(list.count) }
                    }
                }
            }
        }
        if (unfinished.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.continue_watching)) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(unfinished, key = { it.id }) { v ->
                        ResumeCard(remember(v) { v.toItem() }, v.positionMs / (v.durationSec * 1000f), { state.menu = v.toItem() }) { state.open(v.toItem()) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Entry(icon: ImageVector, title: Int, count: Int, onClick: () -> Unit) =
    SettingRow(icon, stringResource(title), Modifier.pressable(scale = 0.98f, onClick = onClick)) { Count(count) }

@Composable
private fun Count(count: Int) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    if (count > 0) Text("$count", Modifier.padding(end = 6.dp), secondary, style = MaterialTheme.typography.bodyMedium)
    Icon(Icons.Next, null, Modifier.size(19.dp), secondary)
}

/** One of the lists kept on this phone. */
@Composable
fun MineScreen(screen: Screen.Mine, state: AppState, padding: PaddingValues) {
    val scope = rememberCoroutineScope()
    val inside = PaddingValues(top = padding.calculateTopPadding() + 56.dp, bottom = padding.calculateBottomPadding())
    val progress by state.app.offline.progress.collectAsStateWithLifecycle()
    val videos by remember {
        if (screen.list == HISTORY) kotlinx.coroutines.flow.flow { state.app.dao.history().collect { l -> emit(l.map { it.toItem() }) } }
        else kotlinx.coroutines.flow.flow { state.app.dao.saved(screen.list).collect { l -> emit(l.map { it.toItem() }) } }
    }.collectAsStateWithLifecycle(null)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = inside) {
        item { LargeTitle(screen.title) }
        val list = videos ?: return@LazyColumn
        if (list.size > 1) item { PlayAll(list, state) }
        if (list.isEmpty()) item { Message(stringResource(if (screen.list == Saved.DOWNLOADED) R.string.empty_downloads else R.string.empty)) }
        items(list, key = { it.id }) { video ->
            val done = progress[video.id]
            val note = when {
                screen.list != Saved.DOWNLOADED || done == 1f -> null
                done == -1f -> stringResource(R.string.download_failed)
                else -> stringResource(R.string.downloading, ((done ?: 0f) * 100).toInt())
            }
            VideoRow(video, note, { state.menu = video }) {
                // Tapping a failed download tries again.
                if (done == -1f && screen.list == Saved.DOWNLOADED) scope.launch { state.download(video, 1080) } else state.open(video)
            }
        }
        if (screen.list.startsWith(Saved.PLAYLIST) && list.isNotEmpty()) item {
            Group(Modifier.padding(top = 18.dp)) {
                SettingRow(
                    Icons.Delete, stringResource(R.string.delete_playlist),
                    Modifier.pressable(scale = 0.98f) { state.app.background.launch { state.app.dao.dropList(screen.list) }; state.back() },
                    titleColor = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
fun FollowingScreen(screen: Screen.Following, state: AppState, padding: PaddingValues) {
    val followed by remember { state.app.dao.followed() }.collectAsStateWithLifecycle(emptyList())
    Refreshable(screen.feed, padding) {
        FeedList(screen.feed, state, padding) {
            item(key = "title") { LargeTitle(stringResource(R.string.following_tab)) }
            if (followed.isNotEmpty()) item(key = "channels") { ChannelStrip(followed, state) }
            if (followed.isEmpty() && state.app.account.state == Account.State.SignedOut) item(key = "hint") { Message(stringResource(R.string.empty_following)) }
        }
    }
}

@Composable
private fun ChannelStrip(followed: List<Followed>, state: AppState) {
    LazyRow(Modifier.padding(bottom = 14.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
        items(followed, key = { it.url }) { channel ->
            Column(
                Modifier.width(80.dp).pressable(scale = 0.92f) { state.open(channel.toItem()) }.padding(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Avatar(channel.avatar, 58.dp)
                Text(
                    channel.name, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelSmall,
                    maxLines = 1, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
