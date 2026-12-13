package app.capytube.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.Bundle
import android.widget.RemoteViews
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.graphics.createBitmap
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import app.capytube.R
import app.capytube.data.attempt
import com.google.common.collect.ImmutableList
import kotlin.math.PI
import kotlin.math.sin

/**
 * The controls outside the app. Normally Android draws them itself from [standard]. Some phones
 * hide those once the app is left; for them there is a card of our own, an ordinary notification
 * that they show like any other.
 */
@OptIn(UnstableApi::class)
class OwnCard(private val context: Context, private val standard: DefaultMediaNotificationProvider, private val wanted: () -> Boolean) : MediaNotification.Provider {
    private var pictureOf: String? = null
    private var picture: Bitmap? = null
    private var glass: Bitmap? = null
    private var tint = 0xFF2A221B.toInt()

    override fun createNotification(
        session: MediaSession, buttons: ImmutableList<CommandButton>, actions: MediaNotification.ActionFactory, changed: MediaNotification.Provider.Callback,
    ): MediaNotification {
        if (!wanted()) return standard.createNotification(session, buttons, actions, changed)
        val player = session.player
        load(session) { changed.onNotificationChanged(createNotification(session, buttons, actions, changed)) }

        fun views(layout: Int) = RemoteViews(context.packageName, layout).apply {
            setTextViewText(R.id.title, player.mediaMetadata.title)
            picture?.let { setImageViewBitmap(R.id.cover, it) }
            glass?.let { setImageViewBitmap(R.id.backdrop, it) }
            val playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            setImageViewResource(R.id.play, if (playing) R.drawable.ic_pause else R.drawable.ic_play)
            setContentDescription(R.id.play, context.getString(if (playing) R.string.pause else R.string.play))
            setOnClickPendingIntent(R.id.play, actions.createMediaActionPendingIntent(session, Player.COMMAND_PLAY_PAUSE))
            val length = player.duration.coerceAtLeast(0)
            val part = if (length > 0) (player.currentPosition / length.toFloat()).coerceIn(0f, 1f) else 0f
            setImageViewBitmap(R.id.wave, wave(part, playing, player.currentPosition))
            if (layout == R.layout.card_large) {
                setTextViewText(R.id.channel, player.mediaMetadata.artist)
                setOnClickPendingIntent(R.id.back, actions.createMediaActionPendingIntent(session, Player.COMMAND_SEEK_BACK))
                setOnClickPendingIntent(R.id.forward, actions.createMediaActionPendingIntent(session, Player.COMMAND_SEEK_FORWARD))
                setTextViewText(R.id.time, if (length > 0) "${clock(player.currentPosition)} / ${clock(length)}" else "")
            }
        }
        val notification = NotificationCompat.Builder(context, PlaybackService.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification).setContentIntent(session.sessionActivity)
            .setDeleteIntent(actions.createNotificationDismissalIntent(session))
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(views(R.layout.card_small)).setCustomBigContentView(views(R.layout.card_large))
            .setColor(tint).setColorized(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setOnlyAlertOnce(true).setShowWhen(false).setOngoing(player.isPlaying)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
        return MediaNotification(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID, notification)
    }

    override fun handleCustomCommand(session: MediaSession, action: String, extras: Bundle) = standard.handleCustomCommand(session, action, extras)
    override fun getNotificationChannelInfo() = standard.notificationChannelInfo

    private fun load(session: MediaSession, done: () -> Unit) {
        val address = session.player.mediaMetadata.artworkUri?.toString()
        if (address == pictureOf) return
        pictureOf = address
        picture = null
        val found = session.bitmapLoader.loadBitmapFromMetadata(session.player.mediaMetadata) ?: return
        found.addListener({
            attempt { found.get() }.onSuccess {
                if (pictureOf == address) {
                    picture = square(it)
                    glass = glass(it)
                    tint = shade(it)
                    done()
                }
            }
        }, context.mainExecutor)
    }

    /**
     * The video's picture as frosted glass: shrunk until only its colours are left and spread out
     * again, darkened so white text stays readable, with a tangerine glow and a light top edge.
     */
    private fun glass(whole: Bitmap): Bitmap {
        val w = 720
        val h = 300
        val frost = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(whole, 18, 10, true), w, h, true)
        return createBitmap(w, h).also { out ->
            Canvas(out).run {
                drawBitmap(frost, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
                val fill = Paint(Paint.ANTI_ALIAS_FLAG)
                fill.shader = android.graphics.LinearGradient(0f, 0f, 0f, h.toFloat(), 0x66000000, 0xB3000000.toInt(), android.graphics.Shader.TileMode.CLAMP)
                drawRect(0f, 0f, w.toFloat(), h.toFloat(), fill)
                fill.shader = android.graphics.RadialGradient(w * 0.12f, h * 0.2f, w * 0.55f, 0x55F2B27A, 0x00F2B27A, android.graphics.Shader.TileMode.CLAMP)
                drawRect(0f, 0f, w.toFloat(), h.toFloat(), fill)
                fill.shader = android.graphics.LinearGradient(0f, 0f, 0f, h * 0.45f, 0x2EFFFFFF, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP)
                drawRect(0f, 0f, w.toFloat(), h * 0.45f, fill)
            }
        }
    }

    /** The picture's own colour, dark enough to carry white text, for the frame around the card. */
    private fun shade(whole: Bitmap): Int {
        val c = Bitmap.createScaledBitmap(whole, 1, 1, true).getPixel(0, 0)
        fun dark(v: Int) = (v * 0.45f).toInt()
        return android.graphics.Color.rgb(dark(android.graphics.Color.red(c)), dark(android.graphics.Color.green(c)), dark(android.graphics.Color.blue(c)))
    }

    private fun square(whole: Bitmap): Bitmap {
        val side = minOf(whole.width, whole.height)
        val cut = Bitmap.createBitmap(whole, (whole.width - side) / 2, (whole.height - side) / 2, side, side)
        return Bitmap.createScaledBitmap(cut, 200, 200, true)
    }

    /** The part already played ripples, in waves fixed along the line. */
    private fun wave(part: Float, playing: Boolean, position: Long): Bitmap {
        val w = 900
        val h = 48
        val middle = h / 2f
        val end = 8 + (w - 16) * part
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 8f; strokeCap = Paint.Cap.ROUND }
        return createBitmap(w, h).also { picture ->
            Canvas(picture).run {
                line.color = 0x44FFFFFF
                if (end < w - 8) drawLine(end, middle, w - 8f, middle, line)
                line.color = 0xFFF2B27A.toInt()
                val path = Path().apply {
                    moveTo(8f, middle + ripple(8f, end, playing, position))
                    var x = 8f
                    while (x < end) { x = minOf(x + 4, end); lineTo(x, middle + ripple(x, end, playing, position)) }
                }
                drawPath(path, line)
                drawLine(end, 8f, end, h - 8f, line)
            }
        }
    }

    /** The crests stand still along the line: the wave only grows as the time reaches further. */
    @Suppress("UNUSED_PARAMETER")
    private fun ripple(x: Float, end: Float, playing: Boolean, position: Long): Float =
        (sin(x / 72f * 2 * PI) * 11 * ((end - x) / 60f).coerceIn(0f, 1f)).toFloat()

    private fun clock(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }
}
