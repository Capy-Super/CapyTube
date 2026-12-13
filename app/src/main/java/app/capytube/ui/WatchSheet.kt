package app.capytube.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.capytube.Notice
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import app.capytube.R
import app.capytube.data.Captions
import app.capytube.data.Line
import app.capytube.data.attempt
import app.capytube.data.auth.Account
import app.capytube.data.extractor.best
import app.capytube.data.extractor.toFeed
import app.capytube.data.local.Saved
import app.capytube.data.local.Switch
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.shapes.RoundedRectangle
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.stream.Description
import org.schabi.newpipe.extractor.stream.StreamInfo

val MiniHeight = 62.dp
private val MiniInset = 9.dp
private const val DetailsFrom = 0.3f
private val Settle = spring<Float>(dampingRatio = 0.84f, stiffness = 330f)

/**
 * The player as one surface that is either the upper part of the dock or the whole screen.
 * Position, size and corners depend only on one progress value that is read during layout and
 * drawing, so dragging does not recompose anything.
 */
@Composable
fun WatchSheet(
    watching: Watching, state: AppState, details: LayerBackdrop, full: Boolean, pip: Boolean, bottomBar: Dp, onFullscreen: (Boolean) -> Unit,
) {
    val tv by state.app.tv.current.collectAsStateWithLifecycle()
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val whole = full || pip
    val window = MaterialTheme.colorScheme.background
    var view by remember { mutableStateOf<PlayerView?>(null) }
    val context = LocalContext.current
    var height by remember { mutableIntStateOf(1) }
    var options by remember { mutableStateOf<Options?>(null) }

    LaunchedEffect(state.expanded) {
        if (!state.expanded) options = null
        progress.animateTo(if (state.expanded) 1f else 0f, Settle)
    }
    PredictiveBackHandler(state.expanded && !full && options == null && state.menu == null) { events ->
        try {
            events.collect { progress.snapTo(1f - it.progress * 0.25f) }
            state.expanded = false
        } catch (e: CancellationException) {
            scope.launch { progress.animateTo(1f, Settle) }
            throw e
        }
    }

    // Where the finger has brought the sheet. Kept apart from the animation, which only catches up
    // on the next frame and would be behind when the finger lifts.
    val pulled = remember { floatArrayOf(0f) }
    fun settle(velocity: Float) {
        val open = when {
            velocity > 700 -> false
            velocity < -700 -> true
            // A short pull is enough in either direction.
            else -> pulled[0] > if (state.expanded) 0.85f else 0.15f
        }
        // The speed of the finger carries over into the spring.
        if (open == state.expanded) scope.launch { progress.animateTo(if (open) 1f else 0f, Settle, -velocity / height) } else state.expanded = open
    }
    val drag = Modifier.draggable(
        rememberDraggableState { dy ->
            pulled[0] = (pulled[0] - dy / height).coerceIn(0f, 1f)
            scope.launch { progress.snapTo(pulled[0]) }
        },
        Orientation.Vertical, enabled = !whole && options == null,
        onDragStarted = { pulled[0] = progress.value }, onDragStopped = { settle(it) },
    )

    Layout(
        // Only while open: on top of everything, it would otherwise take the page's scrolling.
        modifier = Modifier.fillMaxSize().then(if (state.expanded) drag else Modifier),
        content = {
            if (whole) {
                Box(Modifier.layoutId("back").background(Color.Black))
            } else {
                Box(
                    Modifier.layoutId("back").graphicsLayer {
                        alpha = (progress.value * 4f).coerceIn(0f, 1f)
                        shape = RoundedCornerShape(DockCorner * (1f - progress.value).coerceIn(0f, 1f))
                        clip = true
                    }.background(window),
                ) { Glow(watching) }
                Box(
                    Modifier.layoutId("details").layerBackdrop(details)
                        .graphicsLayer { alpha = ((progress.value - DetailsFrom) / (1f - DetailsFrom)).coerceIn(0f, 1f) },
                ) { Details(watching, state) { options = it } }
            }
            Box(
                Modifier.layoutId("video").graphicsLayer {
                    // Drawn smaller together with the video, so it has to start out larger.
                    val scale = lerp((MiniHeight - MiniInset * 2).toPx() * 16 / 9 / size.width, 1f, progress.value).coerceAtLeast(0.01f)
                    shape = RoundedCornerShape(if (whole) 0.dp else 15.dp * (1f - progress.value).coerceIn(0f, 1f) / scale)
                    clip = true
                }.background(Color.Black),
            ) {
                Video(state, fill = full && state.fill) { view = it }
                // Until the first picture arrives the cover stands in for it.
                if (state.player.videoSize.width == 0 || state.app.tuning.soundOnly || tv != null) AsyncImage(
                    "https://i.ytimg.com/vi/${watching.video.id}/mqdefault.jpg", null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
                )
                tv?.let { if (state.expanded && !pip) OnTv(it.name, Modifier.align(Alignment.TopCenter)) }
                if (state.expanded || pip) CaptionOverlay(watching, state, full, Modifier.align(Alignment.BottomCenter))
                if (!pip && state.expanded) PlayerControls(watching, state, full, { options = Options.Root }, onFullscreen)
                val failed = watching.error
                if (failed != null && state.expanded && !pip) {
                    Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
                        OnVideo { ErrorMessage(failed) { state.retry(watching) } }
                    }
                }
            }
            if (!state.expanded && !whole) {
                Box(Modifier.layoutId("handle").then(drag).pointerInput(Unit) { detectTapGestures { state.expanded = true } })
                Box(Modifier.layoutId("mini").graphicsLayer { alpha = (1f - progress.value * 5f).coerceIn(0f, 1f) }) { MiniBar(watching, state) }
            }
            if (state.expanded && !pip) Box(Modifier.layoutId("panel")) {
                OptionsPanel(options, watching, state, details, full, { view?.let { scope.launch { saveFrame(it, context, state) } } }) { options = it }
            }
        },
    ) { measurables, constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        height = h
        val p = if (whole) 1f else progress.value
        fun mix(mini: Int, open: Int) = lerp(mini.toFloat(), open.toFloat(), p).roundToInt()
        val mini = MiniHeight.roundToPx()
        val inset = MiniInset.roundToPx()
        val videoMini = mini - 2 * inset
        val x = mix(DockMargin.roundToPx(), 0)
        val y = mix(h - bottomBar.roundToPx() - mini, 0)
        val sheetW = (w - 2 * x).coerceAtLeast(0)
        val sheetH = mix(mini, h).coerceAtLeast(0)
        val bar = if (whole) 0 else statusBar.roundToPx()
        val videoW = if (whole) w else mix(videoMini * 16 / 9, w).coerceAtLeast(0)
        val videoH = if (whole) h else mix(videoMini, w * 9 / 16).coerceAtLeast(0)
        val videoX = x + if (whole) 0 else mix(inset, 0)
        val videoY = y + if (whole) 0 else mix(inset, bar)
        val miniX = x + 2 * inset + videoMini * 16 / 9

        // Invisible content still catches taps, and the details would lie on top of the dock.
        val shown = measurables.filter { it.layoutId != "details" || p > DetailsFrom }
        val placed = shown.map { m ->
            when (m.layoutId) {
                "back" -> Triple(m.measure(Constraints.fixed(sheetW, sheetH)), x, y)
                // Always measured at its final size, so text does not reflow while the sheet moves.
                "details" -> Triple(m.measure(Constraints.fixed(w, (h - bar - w * 9 / 16).coerceAtLeast(0))), 0, videoY + videoH)
                "mini" -> Triple(m.measure(Constraints.fixed((w - miniX - DockMargin.roundToPx()).coerceAtLeast(0), mini)), miniX, y)
                "handle" -> {
                    val margin = DockMargin.roundToPx()
                    Triple(m.measure(Constraints.fixed((w - 2 * margin).coerceAtLeast(0), mini)), margin, h - bottomBar.roundToPx() - mini)
                }
                "panel" -> Triple(m.measure(Constraints.fixed(w, h)), 0, 0)
                // Always the same size too. The video is a window of its own, which changes size a moment
                // later than everything around it; scaled while drawing, the two stay together.
                else -> Triple(m.measure(if (whole) Constraints.fixed(w, h) else Constraints.fixed(w, w * 9 / 16)), videoX, videoY)
            }
        }
        layout(w, h) {
            placed.forEachIndexed { i, (placeable, left, top) ->
                if (whole || shown[i].layoutId != "video") placeable.place(left, top)
                else placeable.placeWithLayer(left, top) {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = videoW / w.toFloat()
                    scaleY = videoH / (w * 9 / 16).toFloat()
                }
            }
        }
    }
}

/**
 * The colours of the video spilling onto the page. The picture is loaded at a few pixels and
 * stretched, which looks like a very strong blur and costs nothing to draw.
 */
@Composable
private fun Glow(watching: Watching) {
    val context = LocalContext.current
    val window = MaterialTheme.colorScheme.background
    val request = remember(watching.video.id) {
        ImageRequest.Builder(context).data("https://i.ytimg.com/vi/${watching.video.id}/mqdefault.jpg").size(5, 4).allowHardware(false).crossfade(600).build()
    }
    Box(Modifier.fillMaxSize()) {
        AsyncImage(
            request, null, Modifier.fillMaxWidth().fillMaxHeight(.75f), alpha = if (isSystemInDarkTheme()) 0.5f else 0.42f,
            contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.High,
        )
        Box(Modifier.fillMaxWidth().fillMaxHeight(.76f).background(Brush.verticalGradient(0.25f to window.copy(0f), 1f to window)))
    }
}

@Composable
private fun OnTv(name: String, modifier: Modifier) = Row(modifier.padding(top = 12.dp).background(Color(0xB3141416), Pill).padding(14.dp, 7.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(Icons.Tv, null, Modifier.size(17.dp), Color.White)
    OneLine(stringResource(R.string.on_tv, name), Modifier.padding(start = 8.dp).widthIn(max = 220.dp), MaterialTheme.typography.labelMedium, Color.White)
}

@OptIn(UnstableApi::class)
@Composable
private fun Video(state: AppState, fill: Boolean, onView: (PlayerView?) -> Unit) {
    val player = state.player.controller
    val keepOn = state.player.isPlaying && state.expanded
    AndroidView(
        factory = { context ->
            PlayerView(context).apply {
                useController = false
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                setEnableComposeSurfaceSyncWorkaround(true)
                onView(this)
            }
        },
        modifier = Modifier.fillMaxSize(),
        update = {
            it.player = player
            it.keepScreenOn = keepOn
            it.resizeMode = if (fill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
        },
        onRelease = { it.player = null; onView(null) },
    )
}

@Composable
private fun MiniBar(watching: Watching, state: AppState) {
    val controller = state.player.controller
    var fraction by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(controller) {
        while (true) {
            controller?.let { if (it.duration > 0) fraction = it.currentPosition / it.duration.toFloat() }
            delay(500)
        }
    }
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxSize().padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            OneLine(watching.title, style = MaterialTheme.typography.titleSmall)
            OneLine(watching.info?.uploaderName ?: watching.video.channel, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            val wave = rememberRipple()
            Canvas(Modifier.padding(top = 1.dp, end = 8.dp).fillMaxWidth().height(9.dp)) {
                val at = size.width * fraction.coerceIn(0f, 1f)
                val thick = 3.dp.toPx()
                drawLine(colors.onBackground.copy(.16f), Offset(at.coerceAtLeast(thick / 2), size.height / 2), Offset(size.width - thick / 2, size.height / 2), thick, StrokeCap.Round)
                with(wave) { ripple(at, size.height / 2, thick, colors.primary, 2.dp.toPx(), 20.dp.toPx()) }
            }
        }
        PlayButton(state)
        IconAction(Icons.Close, stringResource(R.string.close), size = 22.dp, tint = colors.onSurfaceVariant, onClick = state::stopWatching)
    }
}

@Composable
private fun Details(watching: Watching, state: AppState, onOptions: (Options) -> Unit) {
    val info = watching.info
    val list = rememberLazyListState()
    // The tabs that are switched on, by what they hold: 0 related, 1 comments, 2 transcript.
    val switches by state.app.settings.switches.collectAsStateWithLifecycle()
    val kinds = listOfNotNull(
        0.takeUnless { switches.getValue(Switch.HideRelated) }, 1.takeUnless { switches.getValue(Switch.HideComments) },
        2.takeIf { watching.tracks.isNotEmpty() },
    )
    var picked by rememberSaveable(watching.video.id) { mutableIntStateOf(0) }
    val tab = kinds.getOrNull(picked) ?: kinds.firstOrNull() ?: -1
    val related = remember(info) { info?.relatedItems?.toFeed().orEmpty().distinctBy { it.key } }
    val filter by state.filter.collectAsStateWithLifecycle()
    var find by rememberSaveable(watching.video.id) { mutableStateOf("") }
    LaunchedEffect(tab, watching, info) {
        if (tab == 1 && watching.comments.items.isEmpty()) watching.comments.refresh()
        if (tab == 2 && info != null) watching.loadTranscript()
    }
    LaunchedEffect(watching) { list.scrollToItem(0) }
    if (tab == 1) LoadMore(list, watching.comments)

    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() + 12.dp)) {
        item(key = "title") {
            Column(Modifier.padding(20.dp, 18.dp, 20.dp, 4.dp)) {
                Text(watching.title, style = MaterialTheme.typography.headlineSmall)
                if (info != null) Text(info.facts(watching.dislikes), Modifier.padding(top = 6.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (info == null) {
            if (watching.pageless) item(key = "pageless") { Message(stringResource(R.string.pageless)) }
            else if (watching.error == null) item(key = "loading") { Loading() }
            return@LazyColumn
        }
        item(key = "channel") { ChannelLine(info, state) }
        item(key = "actions") { Actions(watching, info, state, onOptions) }
        info.description?.takeIf { it.content().isNotBlank() }?.let { item(key = "description") { DescriptionCard(it, watching.video.id, state) } }
        item(key = "tabs") {
            val names = kinds.map { stringResource(listOf(R.string.related, R.string.comments, R.string.transcript)[it]) }
            if (names.size > 1) Segmented(names, kinds.indexOf(tab).coerceAtLeast(0), { picked = it }, Modifier.padding(16.dp, 18.dp, 16.dp, 10.dp))
        }
        when (tab) {
            0 -> feed(related.filter { filter.allows(it) }, state, compact = true)
            1 -> {
                if (state.app.account.state != Account.State.SignedOut) item(key = "write") { WriteComment(watching.video.id, watching.comments, state) }
                items(watching.comments.items, key = { it.commentId ?: it.hashCode() }, contentType = { "comment" }) { Comment(it, watching.video.id, state) }
                footer(watching.comments)
            }
            2 -> transcript(watching, state, find) { find = it }
            else -> Unit
        }
    }
}

/** Everything that was said. Tapping a line goes there. */
private fun LazyListScope.transcript(watching: Watching, state: AppState, find: String, onFind: (String) -> Unit) {
    item(key = "find") { Field(find, onFind, stringResource(R.string.find_in_transcript), Modifier.padding(16.dp, 4.dp, 16.dp, 10.dp), {}) }
    val all = watching.lines.ifEmpty { watching.transcript }
    if (all == null) { item(key = "loading") { Loading() }; return }
    val found = Captions.search(all, find)
    if (found.isEmpty()) item(key = "nothing") { Message(stringResource(R.string.empty)) }
    itemsIndexed(found, contentType = { _, _ -> "line" }) { _, line ->
        Row(Modifier.fillMaxWidth().pressable(scale = 0.98f) { state.player.controller?.seekTo(line.startMs) }.padding(20.dp, 8.dp)) {
            Text(clockTime(line.startMs), Modifier.width(58.dp), MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelLarge)
            Column {
                Text(line.text, style = MaterialTheme.typography.bodyMedium)
                line.translation?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

/** Subtitles in our own style: the original, and under it the translation if there is one. */
@Composable
private fun CaptionOverlay(watching: Watching, state: AppState, full: Boolean, modifier: Modifier) {
    val lines = watching.lines
    if (lines.isEmpty()) return
    var line by remember { mutableStateOf<Line?>(null) }
    LaunchedEffect(lines, state.player.controller) {
        while (true) {
            line = state.player.controller?.let { Captions.at(lines, it.currentPosition) }
            delay(100)
        }
    }
    val now = line ?: return
    val style = if (full) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall
    Column(
        modifier.padding(16.dp, if (full) 26.dp else 10.dp).background(Color(0xA6000000), RoundedRectangle(10.dp)).padding(11.dp, 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(now.text, color = Color.White, style = style, textAlign = TextAlign.Center)
        now.translation?.let { Text(it, color = Color(0xFFF6D3B0), style = style, textAlign = TextAlign.Center) }
    }
}

@Composable
private fun Actions(watching: Watching, info: StreamInfo, state: AppState, onOptions: (Options) -> Unit) {
    val context = LocalContext.current
    val video = watching.video
    val lists by remember(video.id) { state.app.dao.listsOf(video.id) }.collectAsStateWithLifecycle(emptyList())
    val progress by state.app.offline.progress.collectAsStateWithLifecycle()
    val liked = lists.any { it.list == Saved.LIKED }
    val disliked = lists.any { it.list == Saved.DISLIKED }
    val later = lists.any { it.list == Saved.LATER }
    val download = progress[video.id]
    fun rate(like: Boolean?) { state.app.background.launch { state.app.actions.rate(video, like) } }

    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(16.dp, 12.dp), Arrangement.spacedBy(9.dp)) {
        PillButton(if (info.likeCount >= 0) compact(info.likeCount) else stringResource(R.string.like), icon = if (liked) Icons.LikeSolid else Icons.Like) { rate(if (liked) null else true) }
        PillButton(watching.dislikes?.let(::compact) ?: stringResource(R.string.dislike), icon = if (disliked) Icons.DislikeSolid else Icons.Dislike) { rate(if (disliked) null else false) }
        PillButton(stringResource(R.string.share), icon = Icons.Share) { share(context, info.id) }
        PillButton(stringResource(R.string.share_here), icon = Icons.Share) { share(context, info.id, state.player.controller?.currentPosition ?: 0) }
        PillButton(stringResource(if (later) R.string.saved else R.string.save), icon = if (later) Icons.Check else Icons.Clock) { state.saveForLater(video, !later) }
        when {
            state.player.isLive -> Unit
            download == null || download == -1f -> PillButton(stringResource(R.string.download), icon = Icons.Download) { onOptions(Options.Download) }
            download == 1f -> PillButton(stringResource(R.string.downloaded), icon = Icons.Check) { state.openMine(Saved.DOWNLOADED, R.string.downloads) }
            else -> PillButton("${(download * 100).toInt()}%", icon = Icons.Download) { state.openMine(Saved.DOWNLOADED, R.string.downloads) }
        }
        PillButton(speedLabel(state.player.speed), icon = Icons.Speed) { onOptions(Options.Speed) }
        if (watching.tracks.isNotEmpty()) PillButton(stringResource(R.string.subtitles), icon = Icons.Captions) { onOptions(Options.Subtitles) }
    }
}

@Composable
private fun DescriptionCard(text: Description, id: String, state: AppState) {
    var open by rememberSaveable(id) { mutableStateOf(false) }
    Group(Modifier.pressable(scale = 0.985f) { open = !open }) {
        Column(Modifier.animateContentSize(spring(0.9f, 400f)).padding(16.dp, 13.dp)) {
            RichText(text, state, maxLines = if (open) Int.MAX_VALUE else 3)
            Text(
                stringResource(if (open) R.string.less else R.string.more), Modifier.padding(top = 6.dp), MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun StreamInfo.facts(dislikes: Long?): String = listOfNotNull(
    if (viewCount >= 0) stringResource(R.string.views, compact(viewCount)) else null,
    if (dislikes != null && likeCount + dislikes > 0) stringResource(R.string.liked_by, 100 * likeCount.coerceAtLeast(0) / (likeCount.coerceAtLeast(0) + dislikes)) else null,
    uploadDate?.let { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(it.localDateTime) } ?: textualUploadDate,
).joinToString(" · ")

@Composable
private fun ChannelLine(info: StreamInfo, state: AppState) {
    val avatar = info.uploaderAvatars.best(100)
    Row(Modifier.padding(20.dp, 12.dp, 16.dp, 0.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).pressable { state.openChannel(info.uploaderUrl, info.uploaderName.orEmpty()) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(avatar, 42.dp)
            Column(Modifier.padding(horizontal = 12.dp)) {
                OneLine(info.uploaderName.orEmpty(), style = MaterialTheme.typography.titleSmall)
                if (info.uploaderSubscriberCount >= 0) {
                    OneLine(
                        stringResource(R.string.subscribers, compact(info.uploaderSubscriberCount)),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        info.uploaderUrl?.let { FollowButton(state, it, info.uploaderName.orEmpty(), avatar) }
    }
}

@Composable
fun WriteComment(videoId: String, comments: Paged<CommentsInfoItem>, state: AppState) {
    val scope = rememberCoroutineScope()
    var text by rememberSaveable(videoId) { mutableStateOf("") }
    fun send() {
        val written = text.trim()
        if (written.isEmpty()) return
        scope.launch {
            attempt { state.app.innerTube.comment(videoId, written) }
                .onSuccess { text = ""; comments.refresh() }
                .onFailure { state.app.notices.emit(Notice.Text(R.string.comment_failed)) }
        }
    }
    Field(text, { text = it }, stringResource(R.string.write_comment), Modifier.padding(16.dp, 4.dp, 16.dp, 10.dp), ::send) {
        if (text.isNotBlank()) IconAction(Icons.Send, stringResource(R.string.send), size = 21.dp, tint = MaterialTheme.colorScheme.primary, onClick = ::send)
    }
}

@Composable
fun Comment(comment: CommentsInfoItem, videoId: String, state: AppState, nested: Boolean = false) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    var replies by remember(comment) { mutableStateOf<List<CommentsInfoItem>?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = if (nested) 66.dp else 20.dp, end = 20.dp, top = 11.dp, bottom = 11.dp)) {
            Avatar(comment.uploaderAvatars.best(80), if (nested) 26.dp else 34.dp)
            Column(Modifier.padding(start = 13.dp)) {
                Text(
                    listOfNotNull(comment.uploaderName?.ifEmpty { null }, comment.textualUploadDate).joinToString(" · "),
                    color = if (comment.isChannelOwner) MaterialTheme.colorScheme.secondary else secondary, style = MaterialTheme.typography.labelMedium,
                )
                RichText(comment.commentText, state, Modifier.padding(top = 3.dp))
                Row(Modifier.padding(top = 7.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                    if (comment.likeCount > 0) {
                        Icon(Icons.Like, null, Modifier.size(13.dp), secondary)
                        Text(compact(comment.likeCount.toLong()), Modifier.padding(end = 12.dp), secondary, style = MaterialTheme.typography.labelMedium)
                    }
                    if (comment.replyCount > 0 && replies == null) Text(
                        stringResource(R.string.replies, compact(comment.replyCount.toLong())),
                        Modifier.pressable { scope.launch { replies = attempt { state.app.youtube.comments(videoId, comment.replies).items }.getOrNull() } },
                        MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
        replies?.forEach { Comment(it, videoId, state, nested = true) }
    }
}

/** Saves what is on screen right now to the gallery. */
@OptIn(UnstableApi::class)
private suspend fun saveFrame(view: PlayerView, context: Context, state: AppState) {
    val surface = view.videoSurfaceView as? SurfaceView ?: return
    val picture = createBitmap(surface.width, surface.height)
    val copied = suspendCancellableCoroutine { next ->
        PixelCopy.request(surface, picture, { next.resume(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
    }
    val saved = copied && withContext(Dispatchers.IO) {
        attempt {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "CapyTube_${System.currentTimeMillis()}.png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/CapyTube")
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
            context.contentResolver.openOutputStream(uri)!!.use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.isSuccess
    }
    state.app.notices.emit(Notice.Text(if (saved) R.string.screenshot_saved else R.string.screenshot_failed))
}

/** Text from YouTube. Links to videos and timestamps open inside the app. */
@Composable
private fun RichText(text: Description, state: AppState, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    val uriHandler = LocalUriHandler.current
    val color = MaterialTheme.colorScheme.secondary
    val content = remember(text, color) {
        if (text.type() != Description.Type.HTML) {
            AnnotatedString(text.content())
        } else {
            AnnotatedString.fromHtml(text.content(), TextLinkStyles(SpanStyle(color = color))) { link ->
                val url = (link as? LinkAnnotation.Url)?.url
                if (url != null && !state.openLink(url)) uriHandler.openUri(url)
            }
        }
    }
    Text(content, modifier, style = MaterialTheme.typography.bodyMedium, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}
