package app.capytube.ui

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.capytube.R
import app.capytube.data.VideoItem
import app.capytube.data.local.Saved
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.launch

/** What can be done with a video without opening it. Shown by holding a card. */
@Composable
fun VideoMenu(state: AppState, page: Backdrop) {
    val open = state.menu
    var shown by remember { mutableStateOf(open) }
    if (open != null) shown = open
    BackHandler(open != null) { state.menu = null }
    Panel(open != null, page, full = false, onClose = { state.menu = null }) { shown?.let { Content(it, state) } }
}

@Composable
private fun Content(video: VideoItem, state: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lists by remember(video.id) { state.app.dao.listsOf(video.id) }.collectAsStateWithLifecycle(emptyList())
    val later = lists.any { it.list == Saved.LATER }
    val progress by state.app.offline.progress.collectAsStateWithLifecycle()
    val downloaded = lists.any { it.list == Saved.DOWNLOADED }
    fun done(action: () -> Unit) { state.menu = null; action() }
    var choosing by remember(video.id) { mutableStateOf(false) }
    if (choosing) return ChoosePlaylist(video, lists, state)

    Column(Modifier.padding(vertical = 12.dp)) {
        Row(Modifier.padding(20.dp, 8.dp, 20.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(video.thumbnail, Modifier.width(108.dp))
            Column(Modifier.padding(start = 13.dp)) {
                Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                OneLine(video.channel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (state.watching != null) {
            PanelItem(Icons.PlayNext, R.string.play_next) { done { state.enqueue(video, next = true) } }
            PanelItem(Icons.Queue, R.string.add_to_queue) { done { state.enqueue(video, next = false) } }
        }
        PanelItem(Icons.Clock, if (later) R.string.remove_later else R.string.save_later) { done { state.saveForLater(video, !later) } }
        PanelItem(Icons.PlaylistAdd, R.string.add_to_playlist, opens = true) { choosing = true }
        if (downloaded && progress[video.id] == 1f) PanelItem(Icons.SaveToPhone, R.string.save_to_phone) { done { state.saveToPhone(video) } }
        if (downloaded) PanelItem(Icons.Delete, R.string.delete_download) { done { state.app.background.launch { state.app.offline.remove(video.id) } } }
        else PanelItem(Icons.Download, R.string.download) { done { state.download(video, 1080) } }
        PanelItem(Icons.Share, R.string.share) { done { share(context, video.id) } }
        if (video.id in LocalSeen.current) PanelItem(Icons.History, R.string.forget) { done { state.app.background.launch { state.app.dao.forget(video.id) } } }
        video.channelUrl?.let { channel ->
            PanelItem(Icons.Block, R.string.block_channel) { done { scope.launch { state.app.actions.blockChannel(channel, video.channel) } } }
        }
    }
}

@Composable
private fun ChoosePlaylist(video: VideoItem, lists: List<Saved>, state: AppState) {
    val playlists by remember { state.app.dao.playlists() }.collectAsStateWithLifecycle(emptyList())
    var name by remember { mutableStateOf("") }
    fun add(to: String) { if (to.isNotBlank()) { state.menu = null; state.addToPlaylist(video, to) } }
    Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
        Field(name, { name = it }, stringResource(R.string.new_playlist), Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp), { add(name) }) {
            if (name.isNotBlank()) IconAction(Icons.Check, stringResource(R.string.add), size = 21.dp, tint = MaterialTheme.colorScheme.primary) { add(name) }
        }
        playlists.forEach { list ->
            val inside = lists.any { it.list == list.name }
            PanelLine({ if (inside) state.app.background.launch { state.app.dao.unsave(list.name, video.id) } else add(list.title) }) {
                Icon(Icons.Queue, null, Modifier.size(22.dp))
                OneLine(list.title, Modifier.weight(1f).padding(start = 15.dp), MaterialTheme.typography.bodyLarge)
                if (inside) Icon(Icons.Check, null, Modifier.size(21.dp), MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** [atMs] makes the link start where the viewer is now. */
fun share(context: Context, videoId: String, atMs: Long = 0) {
    val start = if (atMs >= 1000) "?t=${atMs / 1000}" else ""
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "https://youtu.be/$videoId$start")
    context.startActivity(Intent.createChooser(send, null))
}
