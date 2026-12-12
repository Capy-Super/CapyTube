package app.capytube.ui

import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.util.lerp
import app.capytube.data.auth.Account
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import app.capytube.R
import app.capytube.data.VideoItem
import app.capytube.data.attempt
import app.capytube.data.extractor.best
import app.capytube.data.local.Saved
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.stream.StreamInfo

/** How much of the screen the comments take. */
private const val SheetShare = 0.6f
private val SheetShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)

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
            IconAction(Icons.Previous, stringResource(R.string.back), Modifier.padding(top = padding.calculateTopPadding() + 4.dp, start = 8.dp), 30.dp, onClick = state::back)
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
        attempt { state.player.play(video.id, 0, height = state.app.settings.quality.first()) }
        state.player.repeatOne(true)
    }
    DisposableEffect(Unit) {
        onDispose {
            state.player.repeatOne(false)
            if (state.watching == null) state.player.stop()
        }
    }
    val scope = rememberCoroutineScope()
    val talk = remember { Talk(scope) }
    val still = remember { Talk(scope) }
    BackHandler(talk.open) { talk.go(false) }
    Box(Modifier.fillMaxSize()) {
        VerticalPager(pager, Modifier.fillMaxSize(), key = { videos[it].id }, userScrollEnabled = !talk.visible) { index ->
            val active = index == pager.settledPage
            Short(videos[index], active, if (active) talk else still, state, padding)
        }
        if (talk.visible && current != null) {
            // A touch on the short itself closes them too.
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { talk.go(false) } })
            ShortComments(current.id, talk, state, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun Short(video: VideoItem, active: Boolean, talk: Talk, state: AppState, padding: PaddingValues) {
    val found by produceState<Result<StreamInfo>?>(null, video.id) { value = attempt { state.app.resolver.info(video.id) } }
    val info = found?.getOrNull()
    val playing = active && state.player.currentId == video.id
    val top = padding.calculateTopPadding()
    val covered by remember(talk) { derivedStateOf { talk.up >= 1f } }
    // The short moves up and goes on playing above its comments.
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            val scale = lerp(1f, 1f - SheetShare - 0.07f, talk.up)
            scaleX = scale
            scaleY = scale
            translationY = top.toPx() * talk.up
            transformOrigin = TransformOrigin(0.5f, 0f)
        },
    ) {
        if (playing) {
            val controller = state.player.controller
            AndroidView(
                factory = { PlayerView(it).apply { useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM; keepScreenOn = true; setEnableComposeSurfaceSyncWorkaround(true) } },
                modifier = Modifier.fillMaxSize(), update = { it.player = controller }, onRelease = { it.player = null },
            )
        }
        if (!playing || state.player.videoSize.width == 0) AsyncImage(video.thumbnail, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(
            Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(.35f), 0.14f to Color.Transparent, 0.6f to Color.Transparent, 1f to Color.Black.copy(.75f)))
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
        if (playing) Progress(state, Modifier.align(Alignment.BottomCenter).padding(bottom = padding.calculateBottomPadding()))
        found?.exceptionOrNull()?.takeIf { active && !playing }?.let {
            Text(
                stringResource(explain(it)), Modifier.align(Alignment.Center).padding(40.dp).background(Color.Black.copy(.6f), GroupShape).padding(20.dp, 14.dp),
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            )
        }
        if (!covered) info?.let { Overlay(it, video, state, { talk.go(true) }, Modifier.graphicsLayer { alpha = 1f - (talk.up * 3f).coerceAtMost(1f) }.align(Alignment.BottomStart).padding(bottom = padding.calculateBottomPadding())) }
    }
}

@Composable
private fun Overlay(info: StreamInfo, video: VideoItem, state: AppState, onComments: () -> Unit, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val item = remember(info) { info.asItem(video) }
    val lists by remember(info.id) { state.app.dao.listsOf(info.id) }.collectAsStateWithLifecycle(emptyList())
    val liked = lists.any { it.list == Saved.LIKED }
    val disliked = lists.any { it.list == Saved.DISLIKED }
    val later = lists.any { it.list == Saved.LATER }
    val avatar = info.uploaderAvatars.best(100)
    val name = info.uploaderName.orEmpty()
    fun rate(like: Boolean?) { scope.launch { state.app.actions.rate(item, like) } }

    Row(modifier.padding(start = 16.dp, end = 6.dp, bottom = 14.dp), Arrangement.spacedBy(10.dp), Alignment.Bottom) {
        Column(Modifier.weight(1f).padding(bottom = 4.dp), Arrangement.spacedBy(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f, fill = false).pressable { state.openChannel(info.uploaderUrl, name) }, verticalAlignment = Alignment.CenterVertically) {
                    Avatar(avatar, 38.dp)
                    OneLine(name, Modifier.padding(horizontal = 10.dp), MaterialTheme.typography.titleSmall)
                }
                info.uploaderUrl?.let { Follow(state, it, name, avatar) }
            }
            Text(info.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            SideButton(Icons.LikeSolid, if (info.likeCount >= 0) compact(info.likeCount) else stringResource(R.string.like), liked) { rate(if (liked) null else true) }
            SideButton(Icons.DislikeSolid, stringResource(R.string.dislike), disliked) { rate(if (disliked) null else false) }
            SideButton(Icons.CommentSolid, stringResource(R.string.comments), onClick = onComments)
            SideButton(Icons.SaveSolid, stringResource(if (later) R.string.saved else R.string.save), later) { state.saveForLater(item, !later) }
            SideButton(Icons.ShareSolid, stringResource(R.string.share)) { share(context, info.id) }
        }
    }
}

/**
 * Where the comments are, from 0, out of sight, to 1, open. The finger, the sheet and the short all go
 * by this one number, so they move together and nothing waits for something else to finish.
 */
private class Talk(private val scope: CoroutineScope) {
    var up by mutableFloatStateOf(0f); private set
    var open by mutableStateOf(false); private set
    val visible by derivedStateOf { open || up > 0f }
    private var moving: Job? = null

    fun go(to: Boolean, velocity: Float = 0f) {
        open = to
        moving?.cancel()
        moving = scope.launch {
            animate(up, if (to) 1f else 0f, velocity, spring(if (to) 0.9f else 1f, if (to) 480f else 620f)) { value, _ -> up = value.coerceIn(0f, 1f) }
        }
    }

    /** [dy] and [height] in pixels. Returns what was used of it. */
    fun drag(dy: Float, height: Float): Float {
        moving?.cancel()
        val before = up
        up = (up - dy / height).coerceIn(0f, 1f)
        return (before - up) * height
    }

    fun settle(velocity: Float, height: Float) = go(velocity < 800 && (up > 0.72f || velocity < -800), -velocity / height)
}

/** What others say, over the lower part of the short. */
@Composable
private fun ShortComments(id: String, talk: Talk, state: AppState, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val comments = remember(id) { Paged<CommentsInfoItem>(scope, { it.commentId ?: it }) { state.app.youtube.comments(id, it) }.also { it.refresh() } }
    val list = rememberLazyListState()
    LoadMore(list, comments)
    val colors = MaterialTheme.colorScheme
    var height by remember { mutableFloatStateOf(1f) }
    // At its top the list hands the finger over to the sheet, and takes it back on the way up.
    val hand = remember(talk) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource) =
                if (available.y < 0 && talk.up < 1f && source == NestedScrollSource.UserInput) Offset(0f, talk.drag(available.y, height)) else Offset.Zero
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0 && source == NestedScrollSource.UserInput) talk.drag(available.y, height)
                return available // nothing is left over for the pager behind
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (talk.up >= 1f) return Velocity.Zero
                talk.settle(available.y, height)
                return available
            }
            override suspend fun onPostFling(consumed: Velocity, available: Velocity) = available
        }
    }
    CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
        Column(
            modifier.fillMaxWidth().fillMaxHeight(SheetShare).onSizeChanged { height = it.height.toFloat().coerceAtLeast(1f) }
                .graphicsLayer { translationY = size.height * (1f - talk.up); shape = SheetShape; clip = true }
                .background(colors.background).nestedScroll(hand).imePadding(),
        ) {
            Column(
                Modifier.fillMaxWidth().draggable(
                    rememberDraggableState { talk.drag(it, height) }, Orientation.Vertical, onDragStopped = { talk.settle(it, height) },
                ),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).background(colors.onSurfaceVariant.copy(.4f), Pill))
                Row(Modifier.padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.comments), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconAction(Icons.Close, stringResource(R.string.close), size = 21.dp, tint = colors.onSurfaceVariant) { talk.go(false) }
                }
            }
            if (state.app.account.state != Account.State.SignedOut) WriteComment(id, comments, state)
            LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(top = 4.dp, bottom = 24.dp)) {
                items(comments.items, key = { it.commentId ?: it.hashCode() }, contentType = { "comment" }) { Comment(it, id, state) }
                footer(comments)
            }
        }
    }
}

@Composable
private fun Follow(state: AppState, url: String, name: String, avatar: String?) {
    val followed by remember(url) { state.app.dao.isFollowed(url) }.collectAsStateWithLifecycle(false)
    Text(
        stringResource(if (followed) R.string.following else R.string.follow),
        Modifier.pressable { state.toggleFollow(url, name, avatar, followed) }
            .background(if (followed) Color.White.copy(.22f) else Color.White, Pill).padding(13.dp, 7.dp),
        if (followed) Color.White else Color.Black, style = MaterialTheme.typography.labelLarge, maxLines = 1,
    )
}

/**
 * A solid icon straight on the picture, with a soft shadow so it also shows on white. Once chosen
 * it turns tangerine and gives a little jump.
 */
@Composable
private fun SideButton(icon: ImageVector, label: String, chosen: Boolean = false, onClick: () -> Unit) {
    val color by animateColorAsState(if (chosen) Tangerine else Color.White, label = "side")
    val jump = remember { Animatable(1f) }
    var before by remember { mutableStateOf(chosen) }
    LaunchedEffect(chosen) {
        if (chosen && !before) {
            jump.snapTo(0.6f)
            jump.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 420f))
        }
        before = chosen
    }
    Column(Modifier.width(64.dp).pressable(scale = 0.82f, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.graphicsLayer { scaleX = jump.value; scaleY = jump.value }) {
            Icon(icon, null, Modifier.size(32.dp).offset(y = 1.dp).blur(3.dp, BlurredEdgeTreatment.Unbounded), Color.Black.copy(.45f))
            Icon(icon, null, Modifier.size(32.dp), color)
        }
        Text(
            label, Modifier.padding(top = 5.dp), maxLines = 1,
            style = MaterialTheme.typography.labelMedium.copy(shadow = Shadow(Color.Black.copy(.6f), Offset(0f, 1f), 6f)),
        )
    }
}

/** How far the short is, as a thin line on the very edge. */
@Composable
private fun Progress(state: AppState, modifier: Modifier) {
    var part by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.player.controller) {
        while (true) {
            state.player.controller?.let { part = if (it.duration > 0) (it.currentPosition / it.duration.toFloat()).coerceIn(0f, 1f) else 0f }
            delay(50)
        }
    }
    Box(modifier.fillMaxWidth().height(2.5.dp).drawBehind {
        drawRect(Color.White.copy(.25f))
        drawRect(Tangerine, size = Size(size.width * part, size.height))
    })
}

private fun StreamInfo.asItem(video: VideoItem) = video.copy(
    title = name, channel = uploaderName.orEmpty(), channelUrl = uploaderUrl, channelAvatar = uploaderAvatars.best(100), durationSec = duration, isShort = true,
)
