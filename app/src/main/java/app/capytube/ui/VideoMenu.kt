package app.capytube.ui

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
    val downloaded = lists.any { it.list == Saved.DOWNLOADED }
    fun done(action: () -> Unit) { state.menu = null; action() }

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
        if (downloaded) PanelItem(Icons.Delete, R.string.delete_download) { done { state.app.background.launch { state.app.offline.remove(video.id) } } }
        else PanelItem(Icons.Download, R.string.download) { done { state.download(video, 1080) } }
        PanelItem(Icons.Share, R.string.share) { done { share(context, video.id) } }
        video.channelUrl?.let { channel ->
            PanelItem(Icons.Block, R.string.block_channel) { done { scope.launch { state.app.actions.blockChannel(channel, video.channel) } } }
        }
    }
}

fun share(context: Context, videoId: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "https://youtu.be/$videoId")
    context.startActivity(Intent.createChooser(send, null))
}
