package app.capytube.manager

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.morphe.manager.R
import app.morphe.manager.ui.model.HomeAppItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.cos
import kotlin.math.sin

const val YOUTUBE = "com.google.android.youtube"
const val CAPYCRO_G = "app.capytube.android.gms"
const val CAPYTUBE = "app.capytube.android.youtube"
private const val CAPYCRO_G_ASSET = "capycro-g.apk"

private fun Context.vi() = resources.configuration.locales[0].language == "vi"
private fun Context.text(vi: String, en: String) = if (vi()) vi else en

/**
 * Capycro-G ships inside Capy Manager (assets/capycro-g.apk, put there by the build), so setting up
 * CapyTube needs no second download. Installed, or updated, before YouTube is patched.
 */
object CapycroG {
    private fun bundledVersion(context: Context): Long? = runCatching {
        val file = java.io.File(context.cacheDir, CAPYCRO_G_ASSET)
        context.assets.open(CAPYCRO_G_ASSET).use { input -> file.outputStream().use { input.copyTo(it) } }
        val info = context.packageManager.getPackageArchiveInfo(file.path, 0) ?: return null
        @Suppress("DEPRECATION") if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }.getOrNull()

    private fun installedVersion(context: Context): Long? = runCatching {
        val info = context.packageManager.getPackageInfo(CAPYCRO_G, 0)
        @Suppress("DEPRECATION") if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }.getOrNull()

    /** Whether the Capycro-G in Capy Manager is missing on the phone or newer than the one there. */
    suspend fun needsInstall(context: Context): Boolean = withContext(Dispatchers.IO) {
        val bundled = bundledVersion(context) ?: return@withContext false
        val installed = installedVersion(context) ?: return@withContext true
        bundled > installed
    }

    /** Installs the bundled Capycro-G; Android asks the user to confirm the first time. */
    suspend fun install(context: Context) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(CAPYCRO_G)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val sessionId = withContext(Dispatchers.IO) {
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                context.assets.open(CAPYCRO_G_ASSET).use { input ->
                    session.openWrite("capycro-g", 0, -1).use { out -> input.copyTo(out); session.fsync(out) }
                }
            }
            id
        }
        val action = "app.capytube.manager.CAPYCRO_G_INSTALLED.$sessionId"
        val result = CompletableDeferred<Pair<Int, String?>>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    @Suppress("DEPRECATION")
                    (intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))?.let {
                        c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                } else {
                    result.complete(status to intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
                }
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            context, receiver, IntentFilter(action), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        try {
            val callback = PendingIntent.getBroadcast(
                context, sessionId, Intent(action).setPackage(context.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            installer.openSession(sessionId).use { it.commit(callback.intentSender) }
            val (status, message) = result.await()
            if (status != PackageInstaller.STATUS_SUCCESS) throw IOException(message ?: "Capycro-G was not installed ($status)")
        } finally {
            context.unregisterReceiver(receiver)
        }
    }
}

/**
 * The first thing on the home screen: CapyTube in one card and one button. The button installs
 * Capycro-G when it is needed, then patches YouTube; the patch flow downloads YouTube, patches it
 * and installs it by itself.
 */
@Composable
fun CapyTubeCard(apps: List<HomeAppItem>, onPatch: (HomeAppItem) -> Unit, onUpdate: (HomeAppItem) -> Unit) {
    val youtube = apps.firstOrNull { it.packageName == YOUTUBE }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    // CapyTube on the phone counts, whether or not Capy Manager kept a record of patching it.
    val onPhone = remember(youtube) { runCatching { context.packageManager.getPackageInfo(CAPYTUBE, 0) }.isSuccess }
    val installed = youtube?.installedApp != null || onPhone
    val colors = MaterialTheme.colorScheme

    androidx.compose.runtime.LaunchedEffect(Unit) {
        val there = runCatching { context.packageManager.getPackageInfo(CAPYCRO_G, 0) }.isSuccess
        if (there && CapycroG.needsInstall(context)) {
            busy = context.text("Đang cập nhật Capycro-G…", "Updating Capycro-G…")
            runCatching { CapycroG.install(context) }
            busy = null
        }
    }

    Column(
        Modifier.fillMaxWidth().padding(16.dp, 8.dp).clip(RoundedCornerShape(28.dp))
            .background(colors.primaryContainer).padding(20.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally
    ) {
        if (busy != null) CapyRing(progress = null, caption = busy!!)
        else Image(painterResource(R.drawable.capytube_logo), null, Modifier.size(96.dp))
        Text("CapyTube", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = colors.onPrimaryContainer)
        Text(
            when {
                installed && youtube?.hasUpdate == true -> context.text("Có bản mới của CapyTube", "A new CapyTube is ready")
                installed -> context.text("Đã là bản mới nhất", "Up to date")
                else -> context.text("Một lần bấm: tải YouTube, vá và cài", "One tap: downloads YouTube, patches and installs it")
            },
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = colors.onPrimaryContainer
        )
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.error, textAlign = TextAlign.Center) }

        // Installs or updates the bundled Capycro-G first when needed, then runs [then].
        fun withCapycroG(then: () -> Unit) {
            error = null
            scope.launch {
                try {
                    if (CapycroG.needsInstall(context)) {
                        busy = context.text("Đang cài Capycro-G…", "Installing Capycro-G…")
                        CapycroG.install(context)
                    }
                } catch (e: Exception) {
                    error = context.text("Chưa cài được Capycro-G: ${e.message}", "Capycro-G was not installed: ${e.message}")
                } finally {
                    busy = null
                }
                then()
            }
        }

        val patched = youtube?.installedApp?.currentPackageName ?: CAPYTUBE
        when {
            youtube == null -> Button(onClick = {}, enabled = false) { Text(context.text("Đang chuẩn bị…", "Getting ready…")) }
            !installed -> Button(onClick = { withCapycroG { onPatch(youtube) } }, enabled = busy == null) {
                Text(context.text("Cài CapyTube", "Install CapyTube"))
            }
            youtube.hasUpdate -> Button(onClick = { withCapycroG { onUpdate(youtube) } }, enabled = busy == null) {
                Text(context.text("Cập nhật CapyTube", "Update CapyTube"))
            }
            else -> {
                Button(onClick = {
                    context.packageManager.getLaunchIntentForPackage(patched)
                        ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }, enabled = busy == null) { Text(context.text("Mở CapyTube", "Open CapyTube")) }
            }
        }

    }
}


/** The top of the home screen: the Capy Manager wordmark, and nothing to fiddle with. */
@Composable
fun CapyHeader() {
    app.morphe.manager.ui.screen.shared.HeaderBar(title = {
        app.morphe.manager.ui.screen.shared.MorpheWordmark(Modifier.height(26.dp))
    })
}

/**
 * The whole home screen of Capy Manager: the CapyTube card, centred. People come to install and
 * update CapyTube, so that is all there is.
 */
@Composable
fun CapyHome(
    apps: List<HomeAppItem>,
    onPatch: (HomeAppItem) -> Unit,
    onUpdate: (HomeAppItem) -> Unit,
    insets: app.morphe.manager.ui.screen.shared.PageInsets,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(top = insets.top, bottom = insets.bottom, start = insets.horizontal, end = insets.horizontal),
        Arrangement.Center, Alignment.CenterHorizontally
    ) {
        CapyTubeCard(apps, onPatch, onUpdate)
    }
}

/**
 * The ring of Capy Manager: a wave whose crests stand still grows round the capybara as the work
 * goes on. [progress] null turns a short arc round instead, for work without a known length.
 */
@Composable
fun CapyRing(progress: Float?, caption: String) {
    val colors = MaterialTheme.colorScheme
    val ring by animateFloatAsState(progress ?: 0f, spring(0.9f, 90f), label = "ring")
    val turn by rememberInfiniteTransition(label = "turn")
        .animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "spin")
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(156.dp), Alignment.Center) {
            Box(Modifier.size(156.dp).drawBehind {
                val stroke = 6.dp.toPx()
                val inset = stroke / 2 + 2.dp.toPx()
                val arc = Size(size.width - inset * 2, size.height - inset * 2)
                drawArc(colors.surfaceVariant, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke * 0.6f))
                if (progress == null) {
                    drawArc(colors.primary, turn, 90f, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
                    return@drawBehind
                }
                val radius = arc.width / 2
                val amplitude = 2.2.dp.toPx()
                val path = Path()
                val steps = (360 * ring).toInt().coerceAtLeast(1)
                for (i in 0..steps) {
                    val angle = Math.toRadians(i - 90.0)
                    val r = radius + amplitude * sin(angle * 12).toFloat()
                    val x = center.x + r * cos(angle).toFloat()
                    val y = center.y + r * sin(angle).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                if (ring > 0.003f) drawPath(path, colors.primary, style = Stroke(stroke, cap = StrokeCap.Round))
            })
            Image(painterResource(R.drawable.capytube_logo), null, Modifier.size(96.dp))
        }
        Text(caption, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, color = colors.onSurface)
    }
}

