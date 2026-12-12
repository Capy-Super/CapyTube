package app.capytube.ui

import android.icu.text.CompactDecimalFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.capytube.R
import app.capytube.data.ChannelItem
import app.capytube.data.FeedItem
import app.capytube.data.PlaylistItem
import app.capytube.data.VideoItem
import app.capytube.data.local.Switch
import java.util.Locale
import kotlinx.coroutines.flow.distinctUntilChanged
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException

fun compact(number: Long): String =
    CompactDecimalFormat.getInstance(Locale.getDefault(), CompactDecimalFormat.CompactStyle.SHORT).format(number)

fun clockTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

@Composable
fun IconAction(
    icon: ImageVector, label: String, modifier: Modifier = Modifier,
    size: Dp = 26.dp, tint: Color = LocalContentColor.current, onClick: () -> Unit,
) {
    Box(modifier.size(46.dp).pressable(scale = 0.85f, onClick = onClick), Alignment.Center) { Icon(icon, label, Modifier.size(size), tint) }
}

/** Feed rows. [FeedItem] is sealed, so nothing but videos, channels and playlists can be drawn. */
fun LazyListScope.feed(feed: List<FeedItem>, state: AppState, compact: Boolean = false) {
    items(feed, key = { it.key }, contentType = { it::class }) { item ->
        when (item) {
            is VideoItem -> {
                val title = honestTitle(item, state)
                val menu = { state.menu = item }
                if (compact) VideoRow(item, null, menu, title) { state.open(item) }
                else VideoCard(item, title, { state.openChannel(item.channelUrl, item.channel) }, menu) { state.open(item) }
            }
            is ChannelItem -> ChannelRow(item) { state.open(item) }
            is PlaylistItem -> PlaylistRow(item) { state.open(item) }
        }
    }
}

/** The title viewers voted for, once it has arrived, if the user wants those. */
@Composable
private fun honestTitle(video: VideoItem, state: AppState): String {
    if (!state.app.settings.isOn(Switch.HonestTitles)) return video.title
    val better by produceState<String?>(null, video.id) { value = state.app.community.title(video.id) }
    return better ?: video.title
}

/** The end of a paged list: something moving, an error with a retry button, or "nothing here". */
fun <T> LazyListScope.footer(paged: Paged<T>, skeleton: Boolean = false) {
    // A list stays at the item it was showing. With one key for both cases it would stay at the
    // placeholder when the first page arrives, and open scrolled to the bottom.
    item(key = if (paged.items.isEmpty()) "placeholder" else "footer", contentType = "footer") {
        val error = paged.error
        when {
            error != null -> ErrorMessage(error, paged::retry)
            paged.loading && paged.items.isEmpty() && skeleton -> FeedSkeleton()
            paged.loading -> Loading()
            paged.items.isEmpty() -> Message(stringResource(R.string.empty))
            else -> Spacer(Modifier.height(1.dp))
        }
    }
}

/** [browsing] is a page the user opened on purpose, such as a channel: less is filtered there. */
@Composable
fun FeedList(
    paged: Paged<FeedItem>, state: AppState, padding: PaddingValues,
    compact: Boolean = false, hero: Boolean = false, browsing: Boolean = false,
    list: LazyListState = rememberLazyListState(), header: LazyListScope.() -> Unit = {},
) {
    LoadMore(list, paged)
    val filter by state.filter.collectAsStateWithLifecycle()
    val items = remember(paged.items, filter, browsing) { paged.items.filter { filter.allows(it, browsing) } }
    LazyColumn(Modifier.fillMaxSize(), list, padding) {
        header()
        val first = items.firstOrNull().takeIf { hero } as? VideoItem
        if (first != null) item(key = first.key, contentType = "hero") { HeroCard(first, honestTitle(first, state), { state.menu = first }) { state.open(first) } }
        feed(if (first != null) items.drop(1) else items, state, compact)
        footer(paged, skeleton = !compact)
    }
}

/** Pull down to load again. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Refreshable(paged: Paged<*>, padding: PaddingValues, content: @Composable () -> Unit) {
    val pull = rememberPullToRefreshState()
    val refreshing = paged.loading && paged.items.isNotEmpty() && !paged.hasMore
    PullToRefreshBox(
        refreshing, paged::refresh, Modifier.fillMaxSize(), pull,
        indicator = {
            PullToRefreshDefaults.Indicator(
                pull, refreshing, Modifier.align(Alignment.TopCenter).padding(top = padding.calculateTopPadding()),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) { content() }
}

@Composable
fun LoadMore(list: LazyListState, paged: Paged<*>) {
    LaunchedEffect(list, paged) {
        snapshotFlow {
            val last = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            // The count is part of the key, so a short page asks for the next one right away.
            (last >= list.layoutInfo.totalItemsCount - 6) to paged.items.size
        }.distinctUntilChanged().collect { (nearEnd, size) -> if (nearEnd && size > 0) paged.more() }
    }
}

@Composable
fun Loading() = Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) {
    CircularProgressIndicator(Modifier.size(26.dp), MaterialTheme.colorScheme.onSurfaceVariant, 2.5.dp)
}

@Composable
fun Message(text: String) = Text(
    text, Modifier.fillMaxWidth().padding(32.dp), MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
)

@Composable
fun ErrorMessage(error: Throwable, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
        Text(stringResource(explain(error)), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        PillButton(stringResource(R.string.retry), filled = true, onClick = onRetry)
    }
}

/** Says what went wrong in words the user can act on. */
fun explain(error: Throwable): Int {
    val causes = generateSequence(error) { it.cause }.take(8).toList()
    return when {
        causes.any { it is AgeRestrictedContentException } -> R.string.error_age
        causes.any { it is ReCaptchaException || it is SignInConfirmNotBotException } -> R.string.error_bot
        causes.any { it is PaidContentException } -> R.string.error_members
        causes.any { it is ContentNotAvailableException } -> R.string.error_unavailable
        causes.any { it is java.net.UnknownHostException || it is java.net.ConnectException } -> R.string.error_network
        causes.any { it is java.net.SocketTimeoutException } -> R.string.error_network
        else -> R.string.error_generic
    }
}
