package app.capytube.player

import android.media.audiofx.DynamicsProcessing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.capytube.data.attempt

/**
 * What the screen asks of the running player beyond play and pause. Both live in one process, so
 * a shared object does it. All of it ends with the app.
 */
class Tuning {
    /** When to stop, in wall-clock time. 0 is off. */
    var sleepAt by mutableLongStateOf(0L)
    var stopAfterVideo by mutableStateOf(false)

    /** The part to repeat. The second half is open until the user sets it. */
    var loopStart by mutableStateOf<Long?>(null)
    var loopEnd by mutableStateOf<Long?>(null)

    var soundOnly by mutableStateOf(false)

    /** The user sent the small window away to only listen. */
    @Volatile var listening = false

    /** Off, then a start, then a start and an end, then off again. */
    fun nextLoopStep(position: Long) {
        val start = loopStart
        when {
            start == null -> loopStart = position
            loopEnd == null && position > start + 500 -> loopEnd = position
            else -> clearLoop()
        }
    }

    fun clearLoop() {
        loopStart = null
        loopEnd = null
    }
}

/** Brings quiet and loud videos closer together with the phone's own compressor. */
class EvenVolume {
    private var effect: DynamicsProcessing? = null

    fun apply(session: Int, on: Boolean) {
        effect?.release()
        effect = null
        if (!on || session == 0) return
        effect = attempt {
            val config = DynamicsProcessing.Config.Builder(DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2, false, 0, true, 1, false, 0, true).build()
            for (channel in 0 until 2) {
                // Everything above -28 dB is pressed 3:1 and lifted by 8 dB; the limiter stops clipping.
                config.setMbcBandByChannelIndex(channel, 0, DynamicsProcessing.MbcBand(true, 20_000f, 8f, 180f, 3f, -28f, 8f, -80f, 1f, 0f, 8f))
                config.setLimiterByChannelIndex(channel, DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -1.5f, 0f))
            }
            DynamicsProcessing(0, session, config).apply { enabled = true }
        }.getOrNull()
    }

    fun release() = apply(0, false)
}
