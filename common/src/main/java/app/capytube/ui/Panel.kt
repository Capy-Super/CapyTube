package app.capytube.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop

/**
 * A floating menu. Over a page it is glass; in full screen there is only video behind it, which
 * glass cannot sample, so there it is a dark surface at the side.
 */
@Composable
fun Panel(open: Boolean, page: Backdrop, full: Boolean, onClose: () -> Unit, content: @Composable () -> Unit) {
    val focus = LocalFocusManager.current
    // The keyboard must not outlive the field it was opened for.
    LaunchedEffect(open) { if (!open) focus.clearFocus() }
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(open, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(.28f)).pointerInput(Unit) { detectTapGestures { onClose() } })
        }
        val origin = if (full) TransformOrigin(1f, 0.5f) else TransformOrigin(0.5f, 1f)
        AnimatedVisibility(
            open, Modifier.align(if (full) Alignment.CenterEnd else Alignment.BottomCenter),
            enter = fadeIn() + scaleIn(bouncy(), 0.86f, origin) + if (full) slideInHorizontally(bouncy()) { it / 3 } else slideInVertically(bouncy()) { it / 3 },
            exit = fadeOut() + scaleOut(targetScale = 0.9f, transformOrigin = origin) + if (full) slideOutHorizontally { it / 3 } else slideOutVertically { it / 3 },
        ) {
            val surface = if (full) Modifier.background(Color(0xF21E1E21), PanelShape) else Modifier.glass(page, PanelShape, opacity = 0.7f)
            CompositionLocalProvider(LocalContentColor provides if (full) Color.White else MaterialTheme.colorScheme.onSurface) {
                Box(
                    Modifier.imePadding().navigationBarsPadding().padding(12.dp).widthIn(max = if (full) 340.dp else 520.dp).fillMaxWidth().then(surface).clip(PanelShape)
                        .pointerInput(Unit) { detectTapGestures { } }.animateContentSize(spring(0.85f, 420f)),
                ) { content() }
            }
        }
    }
}

@Composable
fun PanelLine(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().pressable(onClick = onClick).padding(20.dp, 13.dp), verticalAlignment = Alignment.CenterVertically, content = content)

/** An icon, a word, and at the end the current value with an arrow or a check mark. */
@Composable
fun PanelItem(icon: ImageVector, text: Int, value: String? = null, opens: Boolean = false, checked: Boolean = false, onClick: () -> Unit) =
    PanelLine(onClick) {
        Icon(icon, null, Modifier.size(22.dp))
        OneLine(stringResource(text), Modifier.weight(1f).padding(start = 15.dp), MaterialTheme.typography.bodyLarge)
        if (value != null) OneLine(value, Modifier.widthIn(max = 150.dp), color = LocalContentColor.current.copy(.6f))
        if (opens) Icon(Icons.Next, null, Modifier.size(20.dp), LocalContentColor.current.copy(.4f))
        if (checked) Icon(Icons.Check, null, Modifier.size(21.dp), MaterialTheme.colorScheme.primary)
    }
