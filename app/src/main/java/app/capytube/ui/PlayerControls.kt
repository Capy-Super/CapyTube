package app.capytube.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capytube.R
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.delay

private val Shade = Brush.verticalGradient(listOf(Color.Black.copy(.5f), Color.Black.copy(.18f), Color.Black.copy(.62f)))

/** Dark see-through discs: the video is a separate surface that a glass effect cannot sample. */
private val Disc = Color(0x73141416)

@Composable
fun PlayerControls(watching: Watching, state: AppState, full: Boolean, onOptions: () -> Unit, onFullscreen: (Boolean) -> Unit) {
    val player = state.player
    val haptics = LocalHapticFeedback.current
    var visible by remember { mutableStateOf(false) }
    var touched by remember { mutableIntStateOf(0) }
    var boosted by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0) }
    var duration by remember { mutableLongStateOf(0) }
    var buffered by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(visible, touched, player.isPlaying, dragging != null) {
        if (visible && player.isPlaying && dragging == null) {
            delay(3200)
            visible = false
        }
    }
    LaunchedEffect(visible, player.controller) {
        while (visible) {
            player.controller?.let {
                position = it.currentPosition
                duration = it.duration.coerceAtLeast(0)
                buffered = it.bufferedPercentage / 100f
            }
            delay(200)
        }
    }
    fun skip(forward: Boolean) {
        player.controller?.run { if (forward) seekForward() else seekBack() }
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        touched++
    }

    OnVideo {
        Box(
            Modifier.fillMaxSize().pointerInput(player) {
                detectTapGestures(
                    onTap = { visible = !visible },
                    onDoubleTap = { at ->
                        when {
                            at.x < size.width * 0.35f -> skip(forward = false)
                            at.x > size.width * 0.65f -> skip(forward = true)
                            else -> player.togglePlay()
                        }
                    },
                    onLongPress = {
                        if (player.isPlaying) {
                            boosted = true
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    },
                    onPress = {
                        tryAwaitRelease()
                        boosted = false
                    },
                )
            },
        ) {
            if (boosted) BoostSpeed(state)
            AnimatedVisibility(visible, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxSize().background(Shade).padding(if (full) 14.dp else 6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (full) {
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                OneLine(watching.title, style = MaterialTheme.typography.titleMedium)
                                OneLine(watching.info?.uploaderName.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(.7f))
                            }
                        } else {
                            IconAction(Icons.Down, stringResource(R.string.collapse), size = 30.dp) { state.expanded = false }
                            Spacer(Modifier.weight(1f))
                        }
                        IconAction(Icons.Tune, stringResource(R.string.options), onClick = onOptions)
                    }
                    AnimatedVisibility(
                        dragging == null && !player.isBuffering, Modifier.align(Alignment.Center),
                        enter = fadeIn() + scaleIn(bouncy(), 0.8f), exit = fadeOut() + scaleOut(targetScale = 0.8f),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(if (full) 44.dp else 26.dp), verticalAlignment = Alignment.CenterVertically) {
                            SkipButton(Icons.Replay, R.string.seek_back) { skip(forward = false) }
                            PlayButton(state, Modifier.background(Disc, Pill), 68.dp, 34.dp)
                            SkipButton(Icons.Forward, R.string.seek_forward) { skip(forward = true) }
                        }
                    }
                    Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp)) {
                        val shown = dragging?.let { (it * duration).toLong() } ?: position
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val chapter = watching.info?.streamSegments?.lastOrNull { it.startTimeSeconds * 1000L <= shown }?.title
                            OneLine(
                                if (player.isLive) stringResource(R.string.live)
                                else "${clockTime(shown)}  /  ${clockTime(duration)}" + if (chapter != null) "  ·  $chapter" else "",
                                Modifier.weight(1f), MaterialTheme.typography.labelMedium,
                            )
                            IconAction(
                                if (full) Icons.FullscreenExit else Icons.Fullscreen,
                                stringResource(if (full) R.string.fullscreen_exit else R.string.fullscreen),
                            ) { onFullscreen(!full); touched++ }
                        }
                        if (duration > 0 && !player.isLive) {
                            SeekBar(
                                dragging ?: (position / duration.toFloat()), buffered, stringResource(R.string.seek),
                                marks = remember(watching.info, duration) { watching.info?.streamSegments.orEmpty().map { it.startTimeSeconds * 1000f / duration } },
                                onChange = { dragging = it },
                                onDone = {
                                    position = (it * duration).toLong()
                                    player.controller?.seekTo(position)
                                    dragging = null
                                },
                            )
                        }
                    }
                    dragging?.let {
                        Text(
                            clockTime((it * duration).toLong()), Modifier.align(Alignment.Center).background(Disc, RoundedRectangle(16.dp)).padding(18.dp, 10.dp),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                    }
                }
            }
            if (player.isBuffering) Spinner(Modifier.align(Alignment.Center))
            PlayerError(state, Modifier.align(Alignment.Center))
        }
    }
}

@Composable
fun PlayButton(state: AppState, modifier: Modifier = Modifier, size: Dp = 46.dp, icon: Dp = 24.dp) {
    val player = state.player
    val (picture, label) = when {
        player.hasEnded -> Icons.Replay to R.string.replay
        player.isPlaying -> Icons.Pause to R.string.pause
        else -> Icons.Play to R.string.play
    }
    Box(Modifier.pressable(scale = 0.86f, onClick = player::togglePlay).then(modifier).size(size), Alignment.Center) {
        androidx.compose.animation.AnimatedContent(
            picture,
            transitionSpec = {
                androidx.compose.animation.ContentTransform(fadeIn() + scaleIn(bouncy(), 0.5f), fadeOut(spring(stiffness = 900f)) + scaleOut(targetScale = 0.5f))
            },
            label = "play",
        ) { Icon(it, stringResource(label), Modifier.size(icon)) }
    }
}

@Composable
private fun SkipButton(icon: ImageVector, label: Int, onClick: () -> Unit) {
    Box(Modifier.pressable(scale = 0.84f, onClick = onClick).background(Disc, Pill).size(48.dp), Alignment.Center) {
        Icon(icon, stringResource(label), Modifier.size(28.dp))
        Text("10", fontSize = 9.sp, lineHeight = 9.sp, style = MaterialTheme.typography.labelSmall)
    }
}

/** Twice the speed for as long as the finger is down. */
@Composable
private fun BoostSpeed(state: AppState) {
    DisposableEffect(Unit) {
        val before = state.player.speed
        state.player.controller?.setPlaybackSpeed(2f)
        onDispose { state.player.controller?.setPlaybackSpeed(before) }
    }
    Box(Modifier.fillMaxWidth().padding(top = 14.dp), Alignment.Center) { Notice("2x") }
}

@Composable
private fun Notice(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.background(Color(0xB3141416), Pill).padding(16.dp, 8.dp), Color.White, style = MaterialTheme.typography.labelLarge)

@Composable
private fun Spinner(modifier: Modifier) = CircularProgressIndicator(modifier.size(42.dp), Color.White, 3.dp)

/** A spinner while recovery is still trying, then a message with a retry button. */
@Composable
private fun PlayerError(state: AppState, modifier: Modifier) {
    val error = state.player.error ?: return
    var waited by remember(error) { mutableStateOf(false) }
    LaunchedEffect(error) { delay(6000); waited = true }
    if (waited) Column(modifier.background(Color.Black.copy(.8f), GroupShape)) { ErrorMessage(error) { state.player.togglePlay() } }
    else Spinner(modifier)
}
