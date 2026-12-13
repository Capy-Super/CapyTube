package app.capytube.ui

import kotlin.math.sin
import kotlin.math.PI
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.FloatState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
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
fun Modifier.glass(backdrop: Backdrop, shape: Shape, opacity: Float = 0.5f): Modifier {
    val dark = isSystemInDarkTheme()
    if (!LocalGlassEnabled.current) {
        return shadow(16.dp, shape, ambientColor = Color.Black.copy(.2f), spotColor = Color.Black.copy(.25f))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
    }
    val tint = (if (dark) Color(0xFF1D1A18) else Color(0xFFFFFCFA)).copy(alpha = opacity)
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            // Wide enough that colours run into each other and no outline of what is behind remains.
            blur(22.dp.toPx())
            lens(20.dp.toPx(), 36.dp.toPx())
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
    val content = if (filled) colors.onPrimaryContainer else colors.onSurface
    Row(
        modifier.pressable(onClick = onClick).background(if (filled) colors.primaryContainer else colors.surfaceVariant, Pill)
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
fun RowDivider(start: Dp = 59.dp) = HorizontalDivider(Modifier.padding(start = start), 0.5.dp, MaterialTheme.colorScheme.outlineVariant)

/** One line in a [Group]: an icon in the accent, a title with an explanation, and something at the end. */
@Composable
fun SettingRow(
    icon: ImageVector, title: String, modifier: Modifier = Modifier, detail: String? = null,
    titleColor: Color = Color.Unspecified, end: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(14.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.padding(horizontal = 4.dp).size(23.dp), if (titleColor.isSpecified) titleColor else MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        end()
    }
}

/** Part of a [SettingRow] that is itself the switch, so the whole row can be tapped. */
@Composable
fun SwitchRow(icon: ImageVector, title: String, detail: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    val x by animateDpAsState(if (on) 22.dp else 2.dp, bouncy(), label = "switch")
    val track by androidx.compose.animation.animateColorAsState(
        if (on) (if (isSystemInDarkTheme()) Color(0xFFB98A60) else Color(0xFFE6B48A)) else MaterialTheme.colorScheme.surfaceContainerHighest, label = "track",
    )
    SettingRow(
        icon, title, Modifier.toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = onChange), detail,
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
    value: Float, buffered: Float, label: String, modifier: Modifier = Modifier, marks: List<Float> = emptyList(), peaks: List<Float> = emptyList(), playing: Boolean = false,
    onChange: (Float) -> Unit, onDone: (Float) -> Unit,
) {
    var held by remember { mutableStateOf(false) }
    val thickness by animateDpAsState(if (held) 11.dp else 5.dp, bouncy(), label = "seek")
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val wave = rememberRipple(playing && !held)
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
                // The parts people watch again rise out of the line.
                if (peaks.size > 1) {
                    val rise = top.y - 1.dp.toPx()
                    val hills = Path().apply {
                        moveTo(0f, top.y)
                        var before = Offset(0f, top.y - rise * peaks[0])
                        lineTo(before.x, before.y)
                        for (i in 1 until peaks.size) {
                            val next = Offset(size.width * i / (peaks.size - 1), top.y - rise * peaks[i])
                            val middle = (before.x + next.x) / 2
                            cubicTo(middle, before.y, middle, next.y, next.x, next.y)
                            before = next
                        }
                        lineTo(size.width, top.y)
                        close()
                    }
                    drawPath(hills, Color.White.copy(.26f))
                }
                val at = size.width * value.coerceIn(0f, 1f)
                fun rest(to: Float, alpha: Float) { if (to > at) drawRoundRect(Color.White.copy(alpha), Offset(at, top.y), Size(to - at, h), round) }
                rest(size.width, .28f)
                rest(size.width * buffered.coerceIn(0f, 1f), .3f)
                with(wave) { ripple(at, size.height / 2, h, Tangerine, 3.2.dp.toPx(), 30.dp.toPx()) }
                val knob = 18.dp.toPx()
                drawRoundRect(Tangerine, Offset((at - 2.dp.toPx()).coerceIn(0f, size.width - 4.dp.toPx()), (size.height - knob) / 2), Size(4.dp.toPx(), knob), CornerRadius(2.dp.toPx()))
                // Where a chapter starts, the line is cut.
                for (mark in marks) if (mark > 0.005f && mark < 0.995f && size.width * mark > at) {
                    drawRect(Color.Black.copy(.75f), Offset(size.width * mark - 1.dp.toPx(), top.y), Size(2.dp.toPx(), h))
                }
            },
    )
}

/** The ripple of a line that shows something playing: it runs while there is sound and calms down with it. */
class Ripple(private val strength: State<Float>, private val phase: FloatState) {
    /** Draws the part from the left edge to [end], around the height [y]. */
    fun DrawScope.ripple(end: Float, y: Float, thickness: Float, color: Color, height: Float, length: Float) {
        val swing = height * strength.value
        val start = thickness / 2
        if (end <= start) return
        val path = Path().apply {
            var x = start
            // It runs out towards the end, where the line has to meet the rest of itself.
            fun at(x: Float) = y + swing * ((end - x) / (length * 0.7f)).coerceIn(0f, 1f) * sin((x / length - phase.floatValue) * 2 * PI.toFloat())
            moveTo(x, at(x))
            while (x < end) { x = minOf(x + 3f, end); lineTo(x, at(x)) }
        }
        drawPath(path, color, style = Stroke(thickness, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun rememberRipple(moving: Boolean): Ripple {
    val strength = animateFloatAsState(if (moving) 1f else 0f, spring(1f, 160f), label = "ripple")
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(moving) {
        var before = 0L
        while (moving) withFrameNanos { now ->
            if (before != 0L) phase.floatValue = (phase.floatValue + (now - before) / 1.5e9f) % 1f
            before = now
        }
    }
    return remember { Ripple(strength, phase) }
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

/** Soft light that runs across the window behind everything, like colour in water. */
@Composable
fun Modifier.ambience(): Modifier {
    val strength = if (isSystemInDarkTheme()) 0.13f else 0.30f
    return drawBehind {
        fun drop(x: Float, y: Float, radius: Float, color: Color, alpha: Float) {
            val center = Offset(size.width * x, size.height * y)
            drawRect(Brush.radialGradient(listOf(color.copy(alpha), color.copy(alpha * .45f), Color.Transparent), center, size.width * radius))
        }
        drop(0.95f, 0.02f, 0.95f, Tangerine, strength)
        drop(0.02f, 0.20f, 0.75f, Color(0xFFE9C9C0), strength * .75f)
        drop(0.75f, 0.92f, 0.90f, Color(0xFFCFD9DE), strength * .60f)
    }
}

@Composable
fun IconAction(
    icon: ImageVector, label: String, modifier: Modifier = Modifier,
    size: Dp = 26.dp, tint: Color = LocalContentColor.current, onClick: () -> Unit,
) {
    Box(modifier.size(46.dp).pressable(scale = 0.85f, onClick = onClick), Alignment.Center) { Icon(icon, label, Modifier.size(size), tint) }
}

@Composable
fun LargeTitle(text: String) =
    Text(text, Modifier.padding(20.dp, 14.dp, 20.dp, 12.dp), style = MaterialTheme.typography.headlineLarge)
