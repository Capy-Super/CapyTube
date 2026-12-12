package app.capytube.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.capytube.R
import app.capytube.data.local.Switch
import app.capytube.player.TrackOption
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.max

/** The pages of the playback menu. [Root] lists the others. */
enum class Options(val title: Int, val icon: ImageVector) {
    Root(R.string.options, Icons.Tune),
    Quality(R.string.quality, Icons.Tune),
    Speed(R.string.speed, Icons.Speed),
    Subtitles(R.string.subtitles, Icons.Captions),
    Audio(R.string.audio, Icons.Sound),
    Sleep(R.string.sleep_timer, Icons.Moon),
    Queue(R.string.queue, Icons.Queue),
    Download(R.string.download, Icons.Download),
}

private val Speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)

fun speedLabel(speed: Float) = "${if (speed % 1f == 0f) speed.toInt().toString() else speed.toString()}x"

@Composable
fun OptionsPanel(open: Options?, watching: Watching, state: AppState, page: Backdrop, full: Boolean, onScreenshot: () -> Unit, onOpen: (Options?) -> Unit) {
    // Keeps showing the last page while the panel moves out.
    var shown by remember { mutableStateOf(Options.Root) }
    if (open != null) shown = open
    BackHandler(open != null) { onOpen(if (shown == Options.Root) null else Options.Root) }

    Panel(open != null, page, full, { onOpen(null) }) {
        AnimatedContent(
            shown,
            transitionSpec = {
                val sign = if (targetState == Options.Root) -1 else 1
                val move = spring<IntOffset>(0.9f, 450f)
                (fadeIn() + slideInHorizontally(move) { sign * it / 4 }) togetherWith (fadeOut() + slideOutHorizontally(move) { -sign * it / 4 })
            },
            label = "options",
        ) { target ->
            Column(Modifier.fillMaxWidth().heightIn(max = if (full) 340.dp else 520.dp).verticalScroll(rememberScrollState()).padding(vertical = 10.dp)) {
                when (target) {
                    Options.Root -> RootPage(watching, state, onScreenshot, onOpen)
                    Options.Queue -> QueuePage(state, onOpen)
                    else -> ListPage(target, watching, state, onOpen)
                }
            }
        }
    }
}

@Composable
private fun RootPage(watching: Watching, state: AppState, onScreenshot: () -> Unit, onOpen: (Options?) -> Unit) {
    val scope = rememberCoroutineScope()
    val tuning = state.app.tuning
    val switches by state.app.settings.switches.collectAsStateWithLifecycle()
    fun flip(s: Switch) { scope.launch { state.app.settings.set(s, !switches.getValue(s)) } }

    for (page in listOf(Options.Quality, Options.Speed, Options.Subtitles, Options.Audio, Options.Sleep, Options.Queue)) {
        val value = if (page == Options.Queue) state.player.queue.size.takeIf { it > 0 }?.toString() ?: continue
        else choices(page, watching, state).takeIf { it.size > 1 }?.firstOrNull { it.selected }?.label ?: continue
        PanelItem(page.icon, page.title, value, opens = true) { onOpen(page) }
    }
    if (!state.player.isLive) {
        val step = when {
            tuning.loopStart == null -> stringResource(R.string.loop_set_start)
            tuning.loopEnd == null -> stringResource(R.string.loop_set_end)
            else -> "${clockTime(tuning.loopStart!!)} – ${clockTime(tuning.loopEnd!!)}"
        }
        PanelItem(Icons.Loop, R.string.loop, step) { tuning.nextLoopStep(state.player.controller?.currentPosition ?: 0) }
    }
    PanelItem(Icons.Headphones, R.string.sound_only, checked = tuning.soundOnly) {
        tuning.soundOnly = !tuning.soundOnly
        state.player.setSoundOnly(tuning.soundOnly)
    }
    PanelItem(Icons.Skip, R.string.skip_silence, checked = switches.getValue(Switch.SkipSilence)) { flip(Switch.SkipSilence) }
    PanelItem(Icons.Sound, R.string.even_volume, checked = switches.getValue(Switch.EvenVolume)) { flip(Switch.EvenVolume) }
    if (!tuning.soundOnly) PanelItem(Icons.Camera, R.string.screenshot) { onOpen(null); onScreenshot() }
}

@Composable
private fun ListPage(page: Options, watching: Watching, state: AppState, onOpen: (Options?) -> Unit) {
    Header(page, onOpen)
    if (page == Options.Subtitles) {
        val scope = rememberCoroutineScope()
        val switches by state.app.settings.switches.collectAsStateWithLifecycle()
        val on = switches.getValue(Switch.TranslateCaptions)
        PanelItem(Icons.Translate, R.string.translate_captions, checked = on) {
            scope.launch {
                state.app.settings.set(Switch.TranslateCaptions, !on)
                // Load again, now with or without the second language.
                state.app.settings.switches.first { it.getValue(Switch.TranslateCaptions) != on }
                watching.captions?.let { watching.showCaptions(it, state.player.controller?.currentPosition ?: 0) }
            }
        }
    }
    choices(page, watching, state).forEach { choice ->
        PanelLine({ choice.select(); onOpen(null) }) {
            OneLine(choice.label, Modifier.weight(1f).padding(start = 32.dp), MaterialTheme.typography.bodyLarge)
            if (choice.selected) Icon(Icons.Check, null, Modifier.size(21.dp), MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun QueuePage(state: AppState, onOpen: (Options?) -> Unit) {
    Header(Options.Queue, onOpen)
    state.player.queue.forEach { queued ->
        PanelLine({ state.player.jumpTo(queued); onOpen(null) }) {
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                OneLine(queued.title.ifEmpty { queued.id }, style = MaterialTheme.typography.titleSmall)
                OneLine(queued.channel, style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(.6f))
            }
            IconAction(Icons.Close, stringResource(R.string.remove), size = 18.dp) { state.player.dropFromQueue(queued) }
        }
    }
}

@Composable
private fun Header(page: Options, onOpen: (Options?) -> Unit) = PanelLine({ onOpen(Options.Root) }) {
    Icon(Icons.Previous, stringResource(R.string.back), Modifier.size(22.dp))
    OneLine(stringResource(page.title), Modifier.padding(start = 10.dp), MaterialTheme.typography.titleMedium)
}

@Composable
private fun choices(page: Options, watching: Watching, state: AppState): List<TrackOption> {
    val player = state.player
    val tuning = state.app.tuning
    return when (page) {
        Options.Root, Options.Queue -> emptyList()
        Options.Quality -> player.qualities(stringResource(R.string.auto)).map { o -> o.copy(select = { o.select(); state.remember { copy(height = player.height) } }) }
        Options.Speed -> Speeds.map { s ->
            TrackOption(speedLabel(s), s == player.speed) { player.controller?.setPlaybackSpeed(s); state.remember { copy(speed = s) } }
        }
        Options.Subtitles -> {
            val automatic = stringResource(R.string.automatic)
            listOf(TrackOption(stringResource(R.string.off), watching.captions == null) { watching.showCaptions(null); state.remember { copy(captions = null) } }) +
                watching.tracks.map { t ->
                    TrackOption(t.label + if (t.automatic) " ($automatic)" else "", t == watching.captions) {
                        watching.showCaptions(t, player.controller?.currentPosition ?: 0)
                        state.remember { copy(captions = t.language) }
                    }
                }
        }
        Options.Audio -> player.audioTracks()
        Options.Sleep -> {
            val left = max(0, (tuning.sleepAt - System.currentTimeMillis()) / 60_000 + 1)
            fun set(minutes: Int) { tuning.stopAfterVideo = false; tuning.sleepAt = if (minutes == 0) 0 else System.currentTimeMillis() + minutes * 60_000L }
            listOf(TrackOption(stringResource(R.string.off), tuning.sleepAt == 0L && !tuning.stopAfterVideo) { set(0) }) +
                (if (tuning.sleepAt > 0) listOf(TrackOption(stringResource(R.string.minutes_left, left), true) {}) else emptyList()) +
                listOf(15, 30, 45, 60, 90).map { m -> TrackOption(stringResource(R.string.minutes, m), false) { set(m) } } +
                TrackOption(stringResource(R.string.end_of_video), tuning.stopAfterVideo) { set(0); tuning.stopAfterVideo = true }
        }
        Options.Download -> player.heights().filter { it >= 144 }.map { h -> TrackOption("${h}p", false) { state.download(watching.video, h) } } +
            TrackOption(stringResource(R.string.sound_only), false) { state.download(watching.video, 0) }
    }
}
