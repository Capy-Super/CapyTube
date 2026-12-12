package app.capytube.player

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource

/**
 * Decides what to do when playback breaks. Expired addresses (403, 410) need new ones; a bad
 * connection only needs another try. Gives up after [MAX_TRIES] failures without real progress.
 */
class Recovery {
    enum class Action { RefreshAndRetry, Retry, GiveUp }

    private var tries = 0

    fun onProgress() { tries = 0 }

    fun onError(code: Int, httpStatus: Int?): Action {
        val action = when {
            httpStatus != null && httpStatus in 400..499 -> Action.RefreshAndRetry
            code == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> Action.Retry
            code in 2000..2999 || code in 3000..3999 -> Action.Retry
            else -> Action.GiveUp
        }
        return if (action == Action.GiveUp || ++tries > MAX_TRIES) Action.GiveUp else action
    }

    fun delayMs() = 300L * tries * tries

    companion object {
        const val MAX_TRIES = 4

        fun httpStatus(error: Throwable?): Int? =
            generateSequence(error) { it.cause }.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode
    }
}
