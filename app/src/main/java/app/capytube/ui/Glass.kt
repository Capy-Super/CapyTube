package app.capytube.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle

/** Off in the settings turns every glass surface into a plain one. */
val LocalGlassEnabled = staticCompositionLocalOf { true }

val Pill = Capsule()
val CardShape = RoundedRectangle(18.dp)
val GroupShape = RoundedRectangle(20.dp)
val PanelShape = RoundedRectangle(30.dp)

/** Follows the finger quickly and settles with a hint of overshoot. */
fun <T> bouncy() = spring<T>(dampingRatio = 0.68f, stiffness = 420f)

/**
 * Glass that bends and blurs what is behind it. Only for things that float above a page (dock,
 * mini player, round buttons, panels), never for rows of a list: each surface costs a shader pass.
 */
@Composable
fun Modifier.glass(backdrop: Backdrop, shape: Shape, opacity: Float = 0.64f): Modifier {
    val dark = isSystemInDarkTheme()
    if (!LocalGlassEnabled.current) {
        return shadow(16.dp, shape, ambientColor = Color.Black.copy(.2f), spotColor = Color.Black.copy(.25f))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
    }
    val tint = (if (dark) Color(0xFF1B1B1E) else Color(0xFFFBFBFD)).copy(alpha = opacity)
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(10.dp.toPx())
            lens(18.dp.toPx(), 30.dp.toPx())
        },
        onDrawSurface = { drawRect(tint) },
    )
}

/** Shrinks a little under the finger and springs back, in place of Material's ripple. */
@Composable
fun Modifier.pressable(scale: Float = 0.96f, onHold: (() -> Unit)? = null, onClick: () -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val size by animateFloatAsState(if (pressed) scale else 1f, bouncy(), label = "press")
    return graphicsLayer { scaleX = size; scaleY = size }
        .combinedClickable(
            source, indication = null, role = Role.Button,
            onLongClick = onHold?.let { { haptics.performHapticFeedback(HapticFeedbackType.LongPress); it() } }, onClick = onClick,
        )
}

@Composable
fun GlassButton(icon: ImageVector, label: String, backdrop: Backdrop, modifier: Modifier = Modifier, size: Dp = 46.dp, onClick: () -> Unit) {
    Box(modifier.pressable(scale = 0.9f, onClick = onClick).size(size).glass(backdrop, Pill), Alignment.Center) {
        Icon(icon, label, Modifier.size(24.dp), MaterialTheme.colorScheme.onBackground)
    }
}

/** A grey capsule with an icon and a word. [filled] makes it the main action. */
@Composable
fun PillButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, filled: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val content = if (filled) colors.background else colors.onSurface
    Row(
        modifier.pressable(onClick = onClick).background(if (filled) colors.onBackground else colors.surfaceVariant, Pill)
            .heightIn(min = 38.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), content)
        Text(text, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1)
    }
}

/** The macOS segmented control: a raised tab that slides under the chosen word. */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    BoxWithConstraints(modifier.fillMaxWidth().height(40.dp).background(MaterialTheme.colorScheme.surfaceVariant, Pill).padding(3.dp)) {
        val width = maxWidth / options.size
        val x by animateDpAsState(width * selected, bouncy(), label = "segment")
        Box(
            Modifier.offset { androidx.compose.ui.unit.IntOffset(x.roundToPx(), 0) }.width(width).fillMaxHeight()
                .shadow(3.dp, Pill, ambientColor = Color.Black.copy(.2f), spotColor = Color.Black.copy(.2f))
                .background(if (dark) Color(0xFF636369) else Color.White, Pill),
        )
        Row {
            options.forEachIndexed { i, text ->
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .selectable(i == selected, remember { MutableInteractionSource() }, null, role = Role.Tab) { onSelect(i) },
                    Alignment.Center,
                ) { Text(text, style = MaterialTheme.typography.titleSmall, maxLines = 1) }
            }
        }
    }
}

/** A white card that holds rows, like a section in System Settings. */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(GroupShape).background(MaterialTheme.colorScheme.surface), content = content)

@Composable
fun RowDivider(start: Dp = 60.dp) = HorizontalDivider(Modifier.padding(start = start), 0.5.dp, MaterialTheme.colorScheme.outlineVariant)

/** One line in a [Group]: a coloured tile, a title with an explanation, and something at the end. */
@Composable
fun SettingRow(
    icon: ImageVector, tile: Color, title: String, modifier: Modifier = Modifier, detail: String? = null,
    titleColor: Color = LocalContentColor.current, end: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(14.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).background(tile, RoundedRectangle(9.dp)), Alignment.Center) { Icon(icon, null, Modifier.size(19.dp), Color.White) }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        end()
    }
}

/** Part of a [SettingRow] that is itself the switch, so the whole row can be tapped. */
@Composable
fun SwitchRow(icon: ImageVector, tile: Color, title: String, detail: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    val x by animateDpAsState(if (on) 22.dp else 2.dp, bouncy(), label = "switch")
    val track by androidx.compose.animation.animateColorAsState(
        if (on) Color(0xFF34C759) else MaterialTheme.colorScheme.surfaceContainerHighest, label = "track",
    )
    SettingRow(
        icon, tile, title, Modifier.toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = onChange), detail,
    ) {
        Box(Modifier.size(50.dp, 30.dp).background(track, Pill)) {
            Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(x.roundToPx(), 2.dp.roundToPx()) }.size(26.dp).shadow(3.dp, Pill).background(Color.White, Pill))
        }
    }
}

/**
 * A thin line that grows while held. The whole height reacts, so it is easy to hit, and dragging
 * anywhere on it moves from where the finger went down.
 */
@Composable
fun SeekBar(
    value: Float, buffered: Float, label: String, modifier: Modifier = Modifier, marks: List<Float> = emptyList(),
    onChange: (Float) -> Unit, onDone: (Float) -> Unit,
) {
    var held by remember { mutableStateOf(false) }
    val thickness by animateDpAsState(if (held) 11.dp else 5.dp, bouncy(), label = "seek")
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    Box(
        modifier.fillMaxWidth().height(36.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                setProgress { done(it.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    held = true
                    var at = (down.position.x / size.width).coerceIn(0f, 1f)
                    change(at)
                    drag(down.id) {
                        it.consume()
                        at = (it.position.x / size.width).coerceIn(0f, 1f)
                        change(at)
                    }
                    held = false
                    done(at)
                }
            }
            .drawBehind {
                val h = thickness.toPx()
                val top = Offset(0f, (size.height - h) / 2)
                val round = CornerRadius(h / 2)
                drawRoundRect(Color.White.copy(.28f), top, Size(size.width, h), round)
                drawRoundRect(Color.White.copy(.3f), top, Size(size.width * buffered.coerceIn(0f, 1f), h), round)
                drawRoundRect(Color.White, top, Size(size.width * value.coerceIn(0f, 1f), h), round)
                // Where a chapter starts, the line is cut.
                for (mark in marks) if (mark > 0.005f && mark < 0.995f) {
                    drawRect(Color.Black.copy(.75f), Offset(size.width * mark - 1.dp.toPx(), top.y), Size(2.dp.toPx(), h))
                }
            },
    )
}

/** Hairline that keeps pictures from melting into a background of the same colour. */
@Composable
fun Modifier.hairline(shape: Shape) = border(0.5.dp, if (isSystemInDarkTheme()) Color.White.copy(.10f) else Color.Black.copy(.07f), shape)

/** White text and icons, for use on top of video. */
@Composable
fun OnVideo(content: @Composable () -> Unit) = CompositionLocalProvider(LocalContentColor provides Color.White, content = content)

@Composable
fun OneLine(text: String, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium, color: Color = Color.Unspecified) =
    Text(text, modifier, color, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
