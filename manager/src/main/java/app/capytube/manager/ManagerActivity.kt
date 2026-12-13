package app.capytube.manager

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.capytube.ui.CapyTheme
import app.capytube.ui.GlassButton
import app.capytube.ui.Icons
import app.capytube.ui.LanguagePicker
import app.capytube.ui.OneLine
import app.capytube.ui.Panel
import app.capytube.ui.Pill
import app.capytube.ui.PillButton
import app.capytube.ui.RowDivider
import app.capytube.ui.SettingRow
import app.capytube.ui.SwitchRow
import app.capytube.ui.Tangerine
import app.capytube.ui.bouncy
import app.capytube.ui.glass
import app.capytube.ui.hairline
import app.capytube.ui.pressable
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.shapes.RoundedRectangle

class ManagerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("manager", MODE_PRIVATE)
        // The daily check speaks through a notification; ask once, on the first visit.
        if (!prefs.getBoolean("asked", false) && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            prefs.edit { putBoolean("asked", true) }
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }
        setContent {
            CapyTheme(glass = true) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { ManagerScreen(manager) }
            }
        }
    }
}

private val CardShape = RoundedRectangle(24.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManagerScreen(manager: Manager) {
    val context = LocalContext.current
    val window = MaterialTheme.colorScheme.background
    // The glass cards bend and blur what is drawn in here: slow, drifting light.
    val backdrop = rememberLayerBackdrop { drawRect(window); drawContent() }
    var canInstall by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        canInstall = context.packageManager.canRequestPackageInstalls()
        manager.refresh(always = false)
        onPauseOrDispose { }
    }
    val bars = WindowInsets.systemBars.asPaddingValues()
    val pull = rememberPullToRefreshState()
    // The app being installed, shown in its own sheet until closed.
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    val install = { app: Capy -> if (!manager.step(app).busy) manager.install(app); sheet = app.name }
    Box(Modifier.fillMaxSize().background(window)) {
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop).lava())
        PullToRefreshBox(
            manager.checking, { manager.refresh() }, Modifier.fillMaxSize(), pull,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    pull, manager.checking, Modifier.align(Alignment.TopCenter).padding(top = bars.calculateTopPadding()),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, color = MaterialTheme.colorScheme.primary,
                )
            },
        ) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = bars.calculateTopPadding() + 8.dp, bottom = bars.calculateBottomPadding() + 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item(key = "head") { Header(manager, backdrop) }
                if (!canInstall) item(key = "allow") { AllowCard(backdrop) }
                items(Capy.entries, key = { it.name }) { AppCard(it, manager, backdrop, install) }
                item(key = "settings") { SettingsCard(manager, backdrop) }
            }
        }
        val shown = sheet?.let(Capy::valueOf)
        Panel(shown != null, backdrop, full = false, onClose = { sheet = null }) {
            // Kept while the panel animates away.
            val last = remember { mutableStateOf(shown) }
            if (shown != null) last.value = shown
            last.value?.let { InstallSheet(it, manager) { sheet = null } }
        }
    }
}

/** Light that drifts across the window like colour in water. The glass makes it soft. */
@Composable
private fun Modifier.lava(): Modifier {
    val strength = if (isSystemInDarkTheme()) 0.20f else 0.42f
    val time = rememberInfiniteTransition(label = "lava")
    fun cycle(ms: Int) = infiniteRepeatable<Float>(tween(ms, easing = LinearEasing), RepeatMode.Reverse)
    val a by time.animateFloat(0f, 1f, cycle(17_000), label = "a")
    val b by time.animateFloat(0f, 1f, cycle(23_000), label = "b")
    val c by time.animateFloat(0f, 1f, cycle(29_000), label = "c")
    return drawBehind {
        fun drop(x: Float, y: Float, radius: Float, color: Color, alpha: Float) {
            val center = Offset(size.width * x, size.height * y)
            drawRect(Brush.radialGradient(listOf(color.copy(alpha), color.copy(alpha * .45f), Color.Transparent), center, size.width * radius))
        }
        drop(0.25f + 0.65f * a, 0.08f + 0.20f * b, 0.80f, Tangerine, strength)
        drop(0.90f - 0.70f * c, 0.42f + 0.18f * a, 0.70f, Color(0xFFE9C9C0), strength * .8f)
        drop(0.15f + 0.55f * b, 0.80f - 0.15f * c, 0.85f, Color(0xFFCFD9DE), strength * .7f)
    }
}

@Composable
private fun Header(manager: Manager, backdrop: Backdrop) {
    val spin = rememberInfiniteTransition(label = "spin").animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "turn")
    Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(20.dp, 18.dp, 16.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.tagline), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        GlassButton(
            Icons.Refresh, stringResource(R.string.refresh), backdrop,
            Modifier.graphicsLayer { rotationZ = if (manager.checking) spin.value else 0f },
        ) { manager.refresh() }
    }
}

@Composable
private fun Card(backdrop: Backdrop, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Box(
        Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp)
            .glass(backdrop, CardShape, opacity = 0.55f).hairline(CardShape).clip(CardShape).then(modifier),
    ) { content() }

@Composable
private fun AllowCard(backdrop: Backdrop) {
    val context = LocalContext.current
    Card(backdrop) {
        Column(Modifier.padding(18.dp, 16.dp), Arrangement.spacedBy(12.dp)) {
            Row {
                Icon(Icons.Lock, null, Modifier.padding(top = 1.dp).size(22.dp), MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.unknown_sources), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
            }
            PillButton(stringResource(R.string.allow), Modifier.padding(start = 34.dp), filled = true) {
                context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()))
            }
        }
    }
}

@Composable
private fun AppCard(app: Capy, manager: Manager, backdrop: Backdrop, install: (Capy) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val step = manager.step(app)
    val have = manager.installed[app]
    val release = manager.latest[app]
    val colors = MaterialTheme.colorScheme
    Card(backdrop, Modifier.pressable(scale = 0.985f) { open = !open }.animateContentSize(spring(0.85f, 380f))) {
        Column {
            Row(Modifier.padding(14.dp, 14.dp, 14.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Logo(app, 58.dp)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(app.title, style = MaterialTheme.typography.titleMedium)
                    val failed = step as? Step.Failed
                    OneLine(status(app, manager), color = if (failed != null) colors.error else colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                Action(app, manager, install)
            }
            val progress = (step as? Step.Downloading)?.progress
            AnimatedVisibility(progress != null || step == Step.Verifying || step == Step.Installing) {
                Progress(progress, Modifier.padding(86.dp, 0.dp, 18.dp, 14.dp))
            }
            AnimatedVisibility(open, enter = expandVertically(bouncy()) + fadeIn(), exit = shrinkVertically(spring(1f, 500f)) + fadeOut()) {
                Details(app, manager, have, release)
            }
        }
    }
}

/** The app's own icon, as the launcher draws it. */
@Composable
private fun Logo(app: Capy, size: Dp) {
    Box(Modifier.size(size).clip(Pill).hairline(Pill), Alignment.Center) {
        Image(painterResource(app.back), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        // Launcher icons draw their middle 72 of 108 units.
        Image(painterResource(app.logo), null, Modifier.requiredSize(size * 1.5f))
    }
}

@Composable
private fun status(app: Capy, manager: Manager): String {
    val have = manager.installed[app]
    val release = manager.latest[app]
    return when (val step = manager.step(app)) {
        is Step.Failed -> stringResource(R.string.failed, step.reason)
        Step.Verifying -> stringResource(R.string.step_verifying)
        Step.Installing -> stringResource(R.string.step_installing)
        Step.Waiting -> stringResource(R.string.step_waiting)
        is Step.Downloading, Step.Idle, Step.Done -> when {
            release == null && (manager.checking || !manager.known) -> stringResource(R.string.state_checking)
            have == null && release != null -> stringResource(R.string.state_not_installed, release.version)
            have == null -> stringResource(if (manager.offline) R.string.state_offline else R.string.state_not_installed_none)
            release == null -> stringResource(R.string.state_installed_only, have)
            manager.hasUpdate(app) -> stringResource(R.string.state_update, have, release.version)
            else -> stringResource(R.string.state_up_to_date, have)
        }
    }
}

/** One button that turns from Install or Update into the download's progress, and into Open when done. */
@Composable
private fun Action(app: Capy, manager: Manager, install: (Capy) -> Unit) {
    val step = manager.step(app)
    val have = manager.installed[app]
    val release = manager.latest[app]
    val busy = step.busy
    val label = when {
        step is Step.Downloading -> "${(step.progress * 100).toInt()}%"
        busy -> "…"
        step is Step.Failed && release != null -> stringResource(R.string.retry)
        have == null && release?.url?.isNotEmpty() == true -> stringResource(R.string.install)
        manager.hasUpdate(app) -> stringResource(R.string.update)
        have != null && app != Capy.Manager -> stringResource(R.string.open)
        have != null -> stringResource(R.string.latest)
        else -> return
    }
    val main = !busy && (have == null || manager.hasUpdate(app) || step is Step.Failed)
    val colors = MaterialTheme.colorScheme
    val fill by animateFloatAsState((step as? Step.Downloading)?.progress ?: if (busy) 1f else 0f, spring(1f, 120f), label = "fill")
    Box(
        Modifier.heightIn(min = 36.dp).widthIn(min = 76.dp).clip(Pill)
            .background(if (main || busy) colors.primaryContainer else colors.surfaceVariant)
            .drawBehind { if (busy) drawRoundRect(colors.primary.copy(.28f), size = size.copy(width = size.width * fill), cornerRadius = CornerRadius(size.height / 2)) }
            .pressable(scale = 0.92f) {
                when {
                    busy || main -> install(app)
                    app != Capy.Manager -> manager.open(app)
                }
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        Alignment.Center,
    ) {
        AnimatedContent(
            label,
            transitionSpec = { (slideInVertically(bouncy()) { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut()) },
            label = "action",
        ) { text ->
            Text(text, style = MaterialTheme.typography.labelLarge, color = if (main || busy) colors.onPrimaryContainer else colors.onSurface, maxLines = 1)
        }
    }
}

/** A thin line that fills with the download; while checking and installing, a light runs along it. */
@Composable
private fun Progress(value: Float?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shown by animateFloatAsState(value ?: 1f, spring(1f, 120f), label = "progress")
    val run by rememberInfiniteTransition(label = "run").animateFloat(-0.3f, 1.3f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "light")
    Box(
        modifier.fillMaxWidth().height(4.dp).clip(Pill).background(colors.surfaceVariant).drawBehind {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(colors.primary, size = size.copy(width = size.width * shown), cornerRadius = r)
            if (value == null) drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(.65f), Color.Transparent), size.width * (run - .25f), size.width * (run + .25f)),
            )
        },
    )
}

@Composable
private fun Details(app: Capy, manager: Manager, have: String?, release: Release?) {
    val uri = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(18.dp, 0.dp, 18.dp, 16.dp), Arrangement.spacedBy(10.dp)) {
        RowDivider(0.dp)
        Text(stringResource(app.about), style = MaterialTheme.typography.bodyMedium)
        if (release != null) {
            Text(
                stringResource(R.string.released, release.date, "%.1f MB".format(release.size / 1_048_576f)),
                style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
            )
            Text(
                release.notes.lines().joinToString("\n") { it.trimStart('#', ' ') }.trim().ifEmpty { stringResource(R.string.no_notes) },
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
            )
        }
        if (have == null && release != null) Text(stringResource(R.string.first_confirm), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(8.dp)) {
            PillButton(stringResource(R.string.release_page), icon = Icons.Globe) { uri.openUri(Capy.RELEASES) }
            if (have != null && app != Capy.Manager) PillButton(stringResource(R.string.uninstall), icon = Icons.Delete) { manager.uninstall(app) }
        }
    }
}

@Composable
private fun SettingsCard(manager: Manager, backdrop: Backdrop) {
    val uri = LocalUriHandler.current
    var daily by remember { mutableStateOf(manager.daily) }
    Spacer(Modifier.height(10.dp))
    Card(backdrop) {
        Column {
            LanguagePicker(stringResource(R.string.language), stringResource(R.string.language_auto))
            RowDivider(0.dp)
            SwitchRow(Icons.Following, stringResource(R.string.daily), stringResource(R.string.daily_about), daily) { daily = it; manager.daily = it }
            RowDivider()
            SettingRow(
                Icons.Code, stringResource(R.string.source_code), Modifier.pressable(scale = 0.98f) { uri.openUri("https://github.com/CodeForFee/CapyTube") },
                "GPL-3.0 · ${BuildConfig.VERSION_NAME}",
            ) { Icon(Icons.Next, null, Modifier.size(19.dp), MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

val Step.busy get() = this is Step.Downloading || this == Step.Verifying || this == Step.Installing || this == Step.Waiting

/**
 * The installer, inside the app: the logo in a ring that fills with the download, the three stages
 * ticking off, and a small burst of light when the app is ready.
 */
@Composable
private fun InstallSheet(app: Capy, manager: Manager, onClose: () -> Unit) {
    val step = manager.step(app)
    val have = manager.installed[app]
    val release = manager.latest[app]
    val colors = MaterialTheme.colorScheme
    // Which stage a failure stopped at.
    var reached by remember(app) { mutableIntStateOf(0) }
    val stage = when (step) {
        is Step.Downloading -> 0
        Step.Verifying -> 1
        Step.Installing, Step.Waiting -> 2
        Step.Done -> 3
        else -> reached
    }
    if (step !is Step.Failed) reached = stage
    val target = when (step) {
        is Step.Downloading -> step.progress * 0.7f
        Step.Verifying -> 0.8f
        Step.Installing, Step.Waiting -> 0.92f
        Step.Done -> 1f
        else -> if (step is Step.Failed) reached / 3f else 0f
    }
    val ring by animateFloatAsState(target, spring(0.9f, 90f), label = "ring")
    val turn by rememberInfiniteTransition(label = "turn").animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "spin")
    val done = step == Step.Done
    val pop by animateFloatAsState(if (done) 1f else 0f, bouncy(), label = "pop")
    val burst by animateFloatAsState(if (done) 1f else 0f, tween(900), label = "burst")
    val failed = step is Step.Failed
    // The ring waves while work goes on and smooths out when it is over.
    val wave by animateFloatAsState(if (step.busy) 1f else 0f, spring(1f, 60f), label = "wave")
    val phase by rememberInfiniteTransition(label = "phase").animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "phase")

    Column(Modifier.fillMaxWidth().padding(24.dp, 26.dp, 24.dp, 22.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(156.dp), Alignment.Center) {
            Box(
                Modifier.fillMaxSize().drawBehind {
                    val stroke = 6.dp.toPx()
                    val inset = stroke / 2 + 2.dp.toPx()
                    val arc = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2)
                    val at = Offset(inset, inset)
                    // The light that spreads out once the app is in.
                    if (burst in 0.01f..0.99f) drawCircle(colors.primary.copy(alpha = 0.35f * (1 - burst)), radius = size.minDimension / 2 * (0.75f + burst * 0.5f))
                    val round = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    drawArc(colors.surfaceVariant, 0f, 360f, false, at, arc, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke * 0.6f))
                    // The filled part is a wave running round the circle, turning with the light.
                    val radius = arc.width / 2
                    val amplitude = 2.2.dp.toPx() * wave
                    val path = androidx.compose.ui.graphics.Path()
                    val steps = (360 * ring).toInt().coerceAtLeast(1)
                    for (i in 0..steps) {
                        val angle = Math.toRadians(i - 90.0)
                        // The crests run round the circle; the start stays at the top.
                        val r = radius + amplitude * kotlin.math.sin(angle * 12 - phase).toFloat()
                        val x = center.x + r * kotlin.math.cos(angle).toFloat()
                        val y = center.y + r * kotlin.math.sin(angle).toFloat()
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    if (ring > 0.003f) drawPath(path, if (failed) colors.error else colors.primary, style = round)
                },
            )
            Box(Modifier.graphicsLayer { val s = 1f + 0.12f * pop * (1 - burst) + 0.04f * pop; scaleX = s; scaleY = s }) { Logo(app, 96.dp) }
        }
        Text(
            stringResource(
                when {
                    done -> R.string.sheet_done
                    failed -> R.string.sheet_failed
                    have != null -> R.string.sheet_update
                    else -> R.string.sheet_install
                },
                app.title,
            ),
            style = MaterialTheme.typography.titleLarge,
        )
        if (release != null) Text(
            if (have != null && !done) stringResource(R.string.sheet_from_to, have, release.version) else stringResource(R.string.sheet_version, release.version),
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
        )
        Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            val size = (step as? Step.Downloading)?.let { stringResource(R.string.stage_size, it.done / 1_048_576f, it.total.coerceAtLeast(1) / 1_048_576f) }
            StageRow(R.string.stage_download, 0, stage, failed, size, turn)
            StageRow(R.string.stage_verify, 1, stage, failed, null, turn)
            StageRow(R.string.stage_install, 2, stage, failed, if (step == Step.Waiting) stringResource(R.string.step_waiting) else null, turn)
        }
        AnimatedVisibility(failed) {
            Text((step as? Step.Failed)?.reason.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.error)
        }
        if (have == null && !done) Text(stringResource(R.string.sheet_confirm), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(10.dp)) {
            when {
                done && app != Capy.Manager -> {
                    PillButton(stringResource(R.string.open), icon = Icons.Next, filled = true) { manager.open(app); onClose() }
                    PillButton(stringResource(R.string.done)) { onClose() }
                }
                done -> PillButton(stringResource(R.string.done), filled = true) { onClose() }
                failed -> {
                    PillButton(stringResource(R.string.retry), icon = Icons.Refresh, filled = true) { manager.install(app) }
                    PillButton(stringResource(R.string.close)) { onClose() }
                }
                else -> PillButton(stringResource(R.string.hide)) { onClose() }
            }
        }
    }
}

/** One stage: an empty ring before, a turning arc while it runs, a check that springs in after. */
@Composable
private fun StageRow(text: Int, index: Int, stage: Int, failed: Boolean, detail: String?, turn: Float) {
    val colors = MaterialTheme.colorScheme
    val past = stage > index
    val now = stage == index
    val check by animateFloatAsState(if (past) 1f else 0f, bouncy(), label = "check")
    Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp), Alignment.Center) {
            Box(
                Modifier.fillMaxSize().drawBehind {
                    val stroke = 2.dp.toPx()
                    val inset = stroke / 2
                    val arc = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                    val style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    when {
                        past -> drawCircle(colors.primary, radius = size.minDimension / 2 * check)
                        now && failed -> drawCircle(colors.error, radius = size.minDimension / 2)
                        now -> drawArc(colors.primary, turn, 270f, false, Offset(inset, inset), arc, style = style)
                        else -> drawCircle(colors.outlineVariant, radius = size.minDimension / 2 - inset, style = style)
                    }
                },
            )
            if (past) Icon(Icons.Check, null, Modifier.size(15.dp).graphicsLayer { scaleX = check; scaleY = check }, colors.onPrimary)
            if (now && failed) Icon(Icons.Close, null, Modifier.size(14.dp), colors.onPrimary)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, color = if (past || now) colors.onSurface else colors.onSurfaceVariant)
            AnimatedVisibility(detail != null && now) { Text(detail.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
        }
    }
}
