package app.capytube.ui

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.capytube.R
import app.capytube.data.VideoItem
import app.capytube.data.attempt
import app.capytube.data.extractor.best
import app.capytube.data.local.Saved
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.stream.StreamInfo

/** Shorts, one per page. A single player moves along with the page that is in view. */
@Composable
fun ShortsScreen(screen: Screen.Shorts, state: AppState, padding: PaddingValues) {
    val videos = screen.videos
    val error = videos.error
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        OnVideo {
            when {
                videos.items.isNotEmpty() -> Pages(screen, state, padding)
                error != null -> Box(Modifier.fillMaxSize(), Alignment.Center) { ErrorMessage(error, videos::retry) }
                else -> Box(Modifier.fillMaxSize(), Alignment.Center) { Loading() }
            }
        }
    }
}

@Composable
private fun Pages(screen: Screen.Shorts, state: AppState, padding: PaddingValues) {
    val videos = screen.videos.items
    val pager = rememberPagerState(screen.page.coerceAtMost(videos.lastIndex)) { videos.size }
    val current = videos.getOrNull(pager.settledPage)

    LaunchedEffect(current?.id) {
        val video = current ?: return@LaunchedEffect
        screen.page = pager.settledPage
        if (pager.settledPage >= videos.size - 4) screen.videos.more()
        // Looking the next one up now is what makes the swipe feel instant.
        videos.getOrNull(pager.settledPage + 1)?.let { next -> launch { attempt { state.app.resolver.info(next.id) } } }
        attempt { state.player.play(video.id, 0) }
        state.player.repeatOne(true)
    }
    DisposableEffect(Unit) {
        onDispose {
            state.player.repeatOne(false)
            if (state.watching == null) state.player.stop()
        }
    }
    VerticalPager(pager, Modifier.fillMaxSize(), key = { videos[it].id }) { index -> Short(videos[index], index == pager.settledPage, state, padding) }
}

@OptIn(UnstableApi::class)
@Composable
private fun Short(video: VideoItem, active: Boolean, state: AppState, padding: PaddingValues) {
    val info by produceState<StreamInfo?>(null, video.id) { value = attempt { state.app.resolver.info(video.id) }.getOrNull() }
    val playing = active && state.player.currentId == video.id
    Box(Modifier.fillMaxSize()) {
        if (playing) {
            val controller = state.player.controller
            AndroidView(
                factory = { PlayerView(it).apply { useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM; keepScreenOn = true; setEnableComposeSurfaceSyncWorkaround(true) } },
                modifier = Modifier.fillMaxSize(), update = { it.player = controller }, onRelease = { it.player = null },
            )
        }
        if (!playing || state.player.videoSize.width == 0) AsyncImage(video.thumbnail, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(
            Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(.75f)))
                .pointerInput(playing) {
                    detectTapGestures(
                        onTap = { if (playing) state.player.togglePlay() },
                        onLongPress = { state.menu = info?.asItem(video) ?: video },
                    )
                },
        )
        if (playing && !state.player.isPlaying && !state.player.isBuffering) {
            Icon(Icons.Play, null, Modifier.align(Alignment.Center).background(Color.Black.copy(.4f), Pill).padding(20.dp).size(40.dp), Color.White)
        }
        info?.let { Overlay(it, video, state, Modifier.align(Alignment.BottomStart).padding(bottom = padding.calculateBottomPadding())) }
    }
}

@Composable
private fun Overlay(info: StreamInfo, video: VideoItem, state: AppState, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val item = remember(info) { info.asItem(video) }
    val lists by remember(info.id) { state.app.dao.listsOf(info.id) }.collectAsStateWithLifecycle(emptyList())
    val liked = lists.any { it.list == Saved.LIKED }
    val later = lists.any { it.list == Saved.LATER }
    val avatar = info.uploaderAvatars.best(100)
    Row(modifier.padding(start = 18.dp, end = 10.dp), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
        Column(Modifier.weight(1f).padding(bottom = 10.dp), Arrangement.spacedBy(9.dp)) {
            Row(Modifier.pressable { state.openChannel(info.uploaderUrl, info.uploaderName.orEmpty()) }, verticalAlignment = Alignment.CenterVertically) {
                Avatar(avatar, 36.dp)
                OneLine(info.uploaderName.orEmpty(), Modifier.padding(start = 10.dp), MaterialTheme.typography.titleSmall)
            }
            Text(info.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SideButton(if (liked) Icons.LikeSolid else Icons.Like, R.string.like, if (info.likeCount >= 0) compact(info.likeCount) else null) {
                scope.launch { state.app.actions.rate(item, if (liked) null else true) }
            }
            SideButton(Icons.Comment, R.string.comments, null) { state.watch(item) }
            SideButton(if (later) Icons.Check else Icons.Clock, R.string.save_later, null) { state.saveForLater(item, !later) }
            SideButton(Icons.Share, R.string.share, null) { share(context, info.id) }
        }
    }
}

@Composable
private fun SideButton(icon: ImageVector, label: Int, text: String?, onClick: () -> Unit) {
    Column(Modifier.pressable(scale = 0.85f, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).background(Color(0x73141416), Pill), Alignment.Center) { Icon(icon, stringResource(label), Modifier.size(24.dp), Color.White) }
        if (text != null) Text(text, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.labelMedium)
    }
}

private fun StreamInfo.asItem(video: VideoItem) = video.copy(
    title = name, channel = uploaderName.orEmpty(), channelUrl = uploaderUrl, channelAvatar = uploaderAvatars.best(100), durationSec = duration, isShort = true,
)
