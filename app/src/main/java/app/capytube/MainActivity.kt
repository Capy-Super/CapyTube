package app.capytube

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.capytube.data.attempt
import app.capytube.data.local.Switch
import app.capytube.ui.AppRoot
import app.capytube.ui.AppState
import app.capytube.ui.CapyTheme
import app.capytube.ui.Screen
import app.capytube.ui.inAppLanguage

class MainActivity : ComponentActivity() {
    private val state: AppState by viewModels()
    private var pip by mutableStateOf(false)
    private var portraitFullscreen by mutableStateOf(false)

    /** The user chose to only listen: the small window goes away, the sound stays. */
    private var listening = false
    private val askToNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    // Before Android 13 notifications need no asking.
    private fun mayNotify() = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private val smallWindow = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val player = state.player.controller ?: return
            when (intent.action) {
                LISTEN -> {
                    listening = true
                    state.app.tuning.listening = true
                    player.play()
                    moveTaskToBack(true)
                    // Some phones show no controls outside the app without this.
                    if (!mayNotify()) Toast.makeText(this@MainActivity, R.string.allow_notifications, Toast.LENGTH_LONG).show()
                }
                TOGGLE -> state.player.togglePlay()
                FORWARD -> player.seekForward()
            }
        }
    }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.inAppLanguage())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent)
        addOnNewIntentListener(::handle)
        ContextCompat.registerReceiver(this, smallWindow, IntentFilter().apply { listOf(LISTEN, TOGGLE, FORWARD).forEach(::addAction) }, ContextCompat.RECEIVER_NOT_EXPORTED)
        addOnPictureInPictureModeChangedListener { info ->
            pip = info.isInPictureInPictureMode
            // Leaving the small window while the app is not visible means the user closed it.
            if (!pip && !listening && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) state.player.controller?.pause()
        }
        val fresh = savedInstanceState == null && intent?.action == android.content.Intent.ACTION_MAIN && !app.capytube.player.PlaybackService.running
        setContent { NightBefore12 {
            val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            val full = state.watching != null && state.expanded && !pip && (portraitFullscreen || landscape)
            LaunchedEffect(full) { showSystemBars(!full) }
            // Shorts are dark in either theme, so the clock has to be light there.
            val darkPage = isSystemInDarkTheme() || (state.stack.last() is Screen.Shorts && !state.expanded)
            LaunchedEffect(darkPage) { WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !darkPage }
            LaunchedEffect(state.player.isPlaying, state.expanded, state.player.videoSize, state.app.tuning.soundOnly, full) { updatePip(full) }
            LaunchedEffect(state.expanded) { if (!state.expanded) setFullscreen(false) }
            LaunchedEffect(state.player.hasEnded) { if (state.player.hasEnded && full && state.app.settings.isOn(Switch.ExitFullscreenAtEnd)) setFullscreen(false) }
            LaunchedEffect(state.player.isPlaying) {
                // Asked for when it becomes useful: something plays that could be controlled from outside.
                if (state.player.isPlaying && !mayNotify() && state.app.settings.firstAskForNotifications()) askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            val glass by state.app.settings.switches.collectAsStateWithLifecycle()
            // The splash only greets a fresh start from the launcher, not a return to something playing.
            var splash by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(fresh) }
            CapyTheme(glass.getValue(Switch.Glass), glass.getValue(Switch.PureBlack)) {
                AppRoot(state, full, pip, ::setFullscreen)
                if (splash) app.capytube.ui.Splash { splash = false }
            }
        } }
    }

    /**
     * Android 11 cannot keep an app's own light or dark, so the screen is told here which the app
     * chose. From Android 12 Android does it, and this passes straight through.
     */
    @androidx.compose.runtime.Composable
    private fun NightBefore12(content: @androidx.compose.runtime.Composable () -> Unit) {
        val mode by state.app.settings.night.collectAsStateWithLifecycle(android.app.UiModeManager.MODE_NIGHT_AUTO)
        val config = LocalConfiguration.current
        if (Build.VERSION.SDK_INT >= 31 || mode == android.app.UiModeManager.MODE_NIGHT_AUTO) return content()
        val night = if (mode == android.app.UiModeManager.MODE_NIGHT_YES) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        val chosen = Configuration(config).apply { uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night }
        CompositionLocalProvider(LocalConfiguration provides chosen, content = content)
    }

    /** Android 12 opens the small window itself on leaving; Android 11 is asked to here. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && autoPip()) attempt { enterPictureInPictureMode(pipParams(false)) }
    }

    private fun autoPip() = state.player.isPlaying && state.expanded && !state.app.tuning.soundOnly && state.app.tv.current.value == null

    override fun onDestroy() {
        unregisterReceiver(smallWindow)
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        listening = false
        state.app.tuning.listening = false
        state.player.setOnScreen(true)
        state.app.account.inFront = true
        state.onVisible()
    }

    override fun onStop() {
        super.onStop()
        state.app.account.inFront = false
        state.player.setOnScreen(false)
    }

    private fun handle(intent: Intent) {
        val link = when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        }
        if (link != null) {
            if (!state.openLink(link)) Toast.makeText(this, R.string.error_link, Toast.LENGTH_SHORT).show()
        } else if (intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false) && state.watching != null) {
            state.expanded = true
        }
    }

    private fun isTall() = state.player.videoSize.run { width in 1..<height }

    private fun setFullscreen(on: Boolean) {
        portraitFullscreen = on && isTall()
        requestedOrientation = when {
            on && !isTall() -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            !on && state.expanded && resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ->
                ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    private fun showSystemBars(show: Boolean) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (show) bars.show(WindowInsetsCompat.Type.systemBars()) else bars.hide(WindowInsetsCompat.Type.systemBars())
    }

    /** Android itself opens the small window when the user leaves while a video is playing. */
    private fun updatePip(full: Boolean) = setPictureInPictureParams(pipParams(full))

    private fun pipParams(full: Boolean): PictureInPictureParams {
        val size = state.player.videoSize
        val ratio = if (size.width > 0 && size.height > 0) (size.width / size.height.toFloat()).coerceIn(0.42f, 2.38f) else 16 / 9f
        return PictureInPictureParams.Builder()
                .setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
                // Nothing to look at when only the sound is wanted or the picture is on the TV.
                .apply { if (Build.VERSION.SDK_INT >= 31) setAutoEnterEnabled(autoPip()).setSeamlessResizeEnabled(true) }
                .setSourceRectHint(if (full) null else videoPlace(ratio))
                .setActions(
                    listOf(
                        action(R.drawable.ic_headphones, R.string.listen_only, LISTEN),
                        if (state.player.isPlaying) action(R.drawable.ic_pause, R.string.pause, TOGGLE) else action(R.drawable.ic_play, R.string.play, TOGGLE),
                        action(R.drawable.ic_forward, R.string.seek_forward, FORWARD),
                    ),
                )
                .build()
    }

    /** Where the picture is, so that it shrinks straight into the small window instead of jumping there. */
    private fun videoPlace(ratio: Float): Rect {
        val window = windowManager.currentWindowMetrics
        val top = window.windowInsets.getInsets(android.view.WindowInsets.Type.statusBars()).top
        val width = window.bounds.width()
        val height = width * 9 / 16
        val w = minOf(width, (height * ratio).toInt())
        val h = minOf(height, (width / ratio).toInt())
        return Rect((width - w) / 2, top + (height - h) / 2, (width + w) / 2, top + (height + h) / 2)
    }

    private fun action(icon: Int, label: Int, action: String) = getString(label).let { text ->
        RemoteAction(Icon.createWithResource(this, icon), text, text, PendingIntent.getBroadcast(this, 0, Intent(action).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE))
    }

    companion object {
        private const val LISTEN = "app.capytube.LISTEN"
        private const val TOGGLE = "app.capytube.TOGGLE"
        private const val FORWARD = "app.capytube.FORWARD"
        const val EXTRA_OPEN_PLAYER = "open_player"
    }
}
