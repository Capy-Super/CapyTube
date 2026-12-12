package app.capytube

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.capytube.data.local.Switch
import app.capytube.ui.AppRoot
import app.capytube.ui.AppState
import app.capytube.ui.CapyTheme
import app.capytube.ui.Screen

class MainActivity : ComponentActivity() {
    private val state: AppState by viewModels()
    private var pip by mutableStateOf(false)
    private var portraitFullscreen by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent)
        addOnNewIntentListener(::handle)
        addOnPictureInPictureModeChangedListener { info ->
            pip = info.isInPictureInPictureMode
            // Leaving the small window while the app is not visible means the user closed it.
            if (!pip && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) state.player.controller?.pause()
        }
        setContent {
            val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            val full = state.watching != null && state.expanded && !pip && (portraitFullscreen || landscape)
            LaunchedEffect(full) { showSystemBars(!full) }
            // Shorts are dark in either theme, so the clock has to be light there.
            val darkPage = isSystemInDarkTheme() || (state.stack.last() is Screen.Shorts && !state.expanded)
            LaunchedEffect(darkPage) { WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !darkPage }
            LaunchedEffect(state.player.isPlaying, state.expanded, state.player.videoSize) { updatePip() }
            LaunchedEffect(state.expanded) { if (!state.expanded) setFullscreen(false) }
            val glass by state.app.settings.switches.collectAsStateWithLifecycle()
            CapyTheme(glass.getValue(Switch.Glass)) { AppRoot(state, full, pip, ::setFullscreen) }
        }
    }

    override fun onStart() {
        super.onStart()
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
    private fun updatePip() {
        val size = state.player.videoSize
        val ratio = if (size.width > 0 && size.height > 0) (size.width / size.height.toFloat()).coerceIn(0.42f, 2.38f) else 16 / 9f
        setPictureInPictureParams(
            PictureInPictureParams.Builder()
                .setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
                .setAutoEnterEnabled(state.player.isPlaying && state.expanded && state.app.tv.current.value == null)
                .setSeamlessResizeEnabled(true)
                .build(),
        )
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "open_player"
    }
}
