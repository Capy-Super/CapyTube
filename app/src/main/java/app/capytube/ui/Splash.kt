package app.capytube.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.capytube.R
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlin.math.cos
import kotlin.math.sin

/**
 * The first moment of the app: CapyTube's head pops up while tangerine paint spreads out from
 * it in soft blobs, then the page fades in underneath. About a second and a half, once per start.
 */
@Composable
fun Splash(onDone: () -> Unit) {
    val pop = remember { Animatable(0f) }
    val spread = remember { Animatable(0f) }
    val swirl = remember { Animatable(0f) }
    val leave = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        coroutineScope {
            val a = async { pop.animateTo(1f, spring(0.45f, 260f)) }
            val b = async { spread.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
            val c = async { swirl.animateTo(1f, tween(1500, easing = LinearEasing)) }
            a.await(); b.await(); c.await()
        }
        leave.animateTo(1f, tween(380))
        onDone()
    }
    val background = MaterialTheme.colorScheme.background
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = 1f - leave.value }.background(background).drawBehind {
            val c = Offset(size.width / 2, size.height / 2)
            val reach = size.minDimension * 0.75f
            // Blobs of paint drift round the head and spread outwards, thinning as they go.
            val blobs = listOf(Color(0xFFF7B06C), Color(0xFFE78E48), Color(0xFFF2B27A), Color(0xFFD17F3C))
            blobs.forEachIndexed { i, color ->
                val angle = (swirl.value * 1.4f + i / 4f) * 2 * Math.PI
                val distance = reach * 0.32f * spread.value
                val at = Offset(c.x + (cos(angle) * distance).toFloat(), c.y + (sin(angle) * distance).toFloat())
                val radius = reach * (0.28f + 0.32f * spread.value) * (1f + 0.08f * sin((swirl.value * 6 + i) * Math.PI).toFloat())
                drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f * (1.1f - spread.value * 0.6f)), Color.Transparent), at, radius), radius, at)
            }
            // A ring of light that runs out from the head.
            val ring = spread.value
            drawCircle(Color(0xFFF7B06C).copy(alpha = 0.35f * (1 - ring)), reach * 0.2f + reach * 0.9f * ring, c, style = androidx.compose.ui.graphics.drawscope.Stroke(10.dp.toPx() * (1 - ring)))
        },
        Alignment.Center,
    ) {
        // The drawing has wide margins because launchers cut it to shape; here only the head counts.
        Image(
            painterResource(R.drawable.ic_capy), null,
            Modifier.size(132.dp).graphicsLayer {
                val s = (0.4f + 0.6f * pop.value) * (1f + 0.25f * leave.value) * 1.9f
                scaleX = s; scaleY = s
                rotationZ = (1 - pop.value) * -18f
                alpha = pop.value.coerceIn(0f, 1f)
            },
        )
    }
}
