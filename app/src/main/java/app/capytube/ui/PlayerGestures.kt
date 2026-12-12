package app.capytube.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.res.Resources
import android.media.AudioManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.capytube.R
import app.capytube.data.attempt
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import com.kyant.shapes.RoundedRectangle
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.schabi.newpipe.extractor.stream.Frameset

/** What a finger moving over the video changes. */
enum class Swipe { Volume, Brightness, Seek }

/**
 * Which one it is, from where the finger went down (0 to 1 across) and how it moved. In full
 * screen each half of the picture has its own. On the page the middle is left alone, because
 * pulling the video down there makes it small. Null leaves the movement to others.
 */
fun swipeOf(x: Float, dx: Float, dy: Float, full: Boolean, canSeek: Boolean): Swipe? = when {
    abs(dx) > abs(dy) -> if (canSeek) Swipe.Seek else null
    x < if (full) 0.5f else 0.3f -> Swipe.Brightness
    x >= if (full) 0.5f else 0.7f -> Swipe.Volume
    else -> null
}

/** Time covered by a drag across the whole picture: fine for short videos, farther in long ones. */
fun seekSpan(durationMs: Long): Long = (durationMs / 10).coerceIn(90_000L, 300_000L).coerceAtMost(durationMs)

/** What the gestures are doing at the moment, for the display on top of the video. */
class PlayerGestures(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val window = (context as? Activity)?.window

    var active by mutableStateOf<Swipe?>(null); private set
    var level by mutableFloatStateOf(0f); private set
    var seekFrom by mutableLongStateOf(0); private set
    var seekTo by mutableLongStateOf(0); private set

    /** Seconds jumped by double taps in a row, negative to the left. */
    var skipped by mutableIntStateOf(0); private set
    var skips by mutableIntStateOf(0); private set
    private var lastSkip = 0L

    fun begin(swipe: Swipe, position: Long) {
        active = swipe
        when (swipe) {
            Swipe.Volume -> level = audio.getStreamVolume(AudioManager.STREAM_MUSIC) / maxVolume().toFloat()
            Swipe.Brightness -> level = brightness()
            Swipe.Seek -> { seekFrom = position; seekTo = position }
        }
    }

    /** [part] is the share of the picture's height that the finger went up since the last call. */
    fun changeLevel(part: Float) {
        val before = step(level)
        level = (level + part).coerceIn(0f, 1f)
        when {
            active != Swipe.Volume -> setBrightness(level.coerceAtLeast(0.01f))
            // Do Not Disturb may forbid changing the volume; that is the user's choice.
            step(level) != before -> attempt { audio.setStreamVolume(AudioManager.STREAM_MUSIC, step(level), 0) }
        }
    }

    fun moveSeek(by: Long, duration: Long) { seekTo = (seekFrom + by).coerceIn(0, duration) }
    fun end() { active = null }

    fun skip(seconds: Int) {
        val now = System.currentTimeMillis()
        skipped = if (now - lastSkip < 900 && (skipped > 0) == (seconds > 0)) skipped + seconds else seconds
        lastSkip = now
        skips++
    }

    /** Away from the video the screen goes back to what the phone is set to. */
    fun release() = setBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)

    /** Phones count the volume in a few steps. */
    private fun step(level: Float) = (level * maxVolume()).roundToInt()
    private fun maxVolume() = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

    private fun setBrightness(value: Float) {
        window?.run { attributes = attributes.apply { screenBrightness = value } }
    }

    /** Our own value if we set one, otherwise the phone's. Makers count it up to different numbers. */
    @SuppressLint("DiscouragedApi")
    private fun brightness(): Float {
        window?.attributes?.screenBrightness?.takeIf { it >= 0 }?.let { return it }
        val most = attempt {
            Resources.getSystem().run { getInteger(getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android")) }
        }.getOrDefault(255).coerceAtLeast(1)
        val now = attempt { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(most / 2)
        return (now / most.toFloat()).coerceIn(0f, 1f)
    }
}

/** Up and down for volume and brightness, sideways to move through the video. Taps pass through. */
fun Modifier.playerSwipes(
    gestures: PlayerGestures, full: Boolean, position: () -> Long, duration: () -> Long, onStart: () -> Unit, onSeek: (Long) -> Unit,
): Modifier = pointerInput(gestures, full) {
    val edge = 28.dp.toPx()
    val travel = size.height.toFloat().coerceAtLeast(240.dp.toPx()) * 0.8f
    awaitEachGesture {
        val down = awaitFirstDown()
        // In full screen the top and bottom edges belong to the system bars.
        if (full && (down.position.y < edge || down.position.y > size.height - edge)) return@awaitEachGesture
        val length = duration()
        var swipe: Swipe? = null
        val first = awaitTouchSlopOrCancellation(down.id) { change, _ ->
            val moved = change.position - down.position
            swipe = swipeOf(down.position.x / size.width, moved.x, moved.y, full, canSeek = length > 0)
            if (swipe != null) change.consume()
        } ?: return@awaitEachGesture
        val kind = swipe ?: return@awaitEachGesture
        onStart()
        gestures.begin(kind, position())
        // Measured from here, so nothing jumps by the distance it took to recognise the gesture.
        val startX = first.position.x
        val finished = drag(first.id) { change ->
            if (kind == Swipe.Seek) gestures.moveSeek(((change.position.x - startX) / size.width * seekSpan(length)).toLong(), length)
            else gestures.changeLevel(-change.positionChange().y / travel)
            change.consume()
        }
        if (finished && kind == Swipe.Seek) onSeek(gestures.seekTo)
        gestures.end()
    }
}

private val Dim = Color(0xB3141416)

/** A capsule with a level, like the one macOS shows, the time while seeking, and the jumps. */
@Composable
fun BoxScope.GestureDisplay(gestures: PlayerGestures, frames: Frameset?) {
    val active = gestures.active
    AnimatedVisibility(
        active == Swipe.Volume || active == Swipe.Brightness, Modifier.align(Alignment.TopCenter).padding(top = 14.dp),
        enter = fadeIn() + slideInVertically(bouncy()) { -it } + scaleIn(bouncy(), 0.85f), exit = fadeOut() + slideOutVertically { -it / 2 },
    ) {
        // Remembers which one it was while it fades out.
        val volume = remember { active == Swipe.Volume }
        Row(Modifier.background(Dim, Pill).padding(16.dp, 11.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(if (!volume) Icons.Sun else if (gestures.level < 0.01f) Icons.Muted else Icons.Volume, stringResource(if (volume) R.string.volume else R.string.brightness), Modifier.size(20.dp), Color.White)
            Box(Modifier.width(130.dp).height(6.dp).background(Color.White.copy(.28f), Pill)) {
                Box(Modifier.fillMaxWidth(gestures.level).height(6.dp).background(Tangerine, Pill))
            }
            Text("${(gestures.level * 100).roundToInt()}", Modifier.width(28.dp), Color.White, style = MaterialTheme.typography.labelLarge)
        }
    }
    AnimatedVisibility(active == Swipe.Seek, Modifier.align(Alignment.Center), enter = fadeIn() + scaleIn(bouncy(), 0.85f), exit = fadeOut()) {
        Column(Modifier.background(Dim, RoundedRectangle(20.dp)).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val change = gestures.seekTo - gestures.seekFrom
            FramePreview(frames, gestures.seekTo)
            Row(Modifier.padding(12.dp, 5.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                Text(clockTime(gestures.seekTo), color = Color.White, style = MaterialTheme.typography.titleLarge)
                Text((if (change < 0) "−" else "+") + clockTime(abs(change)), color = Color.White.copy(.7f), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
    SkipDisplay(gestures)
}

@Composable
private fun BoxScope.SkipDisplay(gestures: PlayerGestures) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(gestures.skips) {
        if (gestures.skips == 0) return@LaunchedEffect
        visible = true
        delay(650)
        visible = false
    }
    val right = gestures.skipped > 0
    // A bulge of light from the side that was tapped.
    val round = if (right) RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50) else RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50)
    AnimatedVisibility(visible, Modifier.align(if (right) Alignment.CenterEnd else Alignment.CenterStart), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(0.36f).background(Color.White.copy(.16f), round), Alignment.Center) {
            // Dark behind the words, or they vanish in a bright scene.
            Column(
                Modifier.background(Dim, RoundedRectangle(20.dp)).padding(18.dp, 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(if (right) Icons.Skip else Icons.SkipBack, null, Modifier.size(30.dp), Color.White)
                Text(stringResource(R.string.seconds, abs(gestures.skipped)), color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Two fingers apart fill the screen, two fingers together show the whole picture again. */
fun Modifier.pinch(onFill: (Boolean) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var zoom = 1f
        do {
            val event = awaitPointerEvent()
            if (event.changes.count { it.pressed } >= 2) {
                zoom *= event.calculateZoom()
                event.changes.forEach { it.consume() }
                if (zoom > 1.15f) onFill(true) else if (zoom < 0.87f) onFill(false)
            }
        } while (event.changes.any { it.pressed })
    }
}

/** The picture at [ms], cut from the sheets of small pictures YouTube keeps for this. */
@Composable
fun FramePreview(frames: Frameset?, ms: Long) {
    if (frames == null || frames.durationPerFrame <= 0 || frames.urls.isEmpty()) return
    val context = LocalContext.current
    val (page, left, top) = frames.getFrameBoundsAt(ms)
    val url = frames.urls.getOrNull(page) ?: return
    // Keeps the last sheet while the next one loads, so dragging fast does not flicker.
    var sheet by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        val loaded = SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url).size(Size.ORIGINAL).allowHardware(false).build())
        loaded.image?.let { sheet = it.toBitmap().asImageBitmap() }
    }
    Canvas(Modifier.size(176.dp, 176.dp * frames.frameHeight / frames.frameWidth).clip(RoundedRectangle(13.dp)).background(Color.White.copy(.08f))) {
        val image = sheet ?: return@Canvas
        // The last sheet can be smaller than the others.
        if (left + frames.frameWidth > image.width || top + frames.frameHeight > image.height) return@Canvas
        drawImage(
            image, IntOffset(left, top), IntSize(frames.frameWidth, frames.frameHeight),
            dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.High,
        )
    }
}

/** Nothing reacts to touch until the lock that appears on a tap is pressed. */
@Composable
fun LockedScreen(onUnlock: () -> Unit) {
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(visible) { if (visible) { delay(2500); visible = false } }
    BackHandler { visible = true }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { visible = true } }) {
        AnimatedVisibility(visible, Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp), enter = fadeIn() + scaleIn(bouncy(), 0.85f), exit = fadeOut()) {
            Row(Modifier.pressable(onClick = onUnlock).background(Dim, Pill).padding(20.dp, 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Icon(Icons.Unlock, null, Modifier.size(20.dp), Color.White)
                Text(stringResource(R.string.unlock), color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
