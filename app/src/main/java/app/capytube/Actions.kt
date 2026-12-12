package app.capytube

import app.capytube.data.VideoItem
import app.capytube.data.attempt
import app.capytube.data.auth.Account
import app.capytube.data.innertube.HttpError
import app.capytube.data.innertube.InnerTube
import app.capytube.data.local.Blocked
import app.capytube.data.local.Followed
import app.capytube.data.local.LocalDao
import app.capytube.data.local.Pending
import app.capytube.data.local.Saved
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * What the user does to videos and channels. It is saved on the phone at once and sent to the
 * account after that, so it works without an account, and waits when the account is out of reach.
 */
class Actions(private val dao: LocalDao, private val tube: InnerTube, private val account: Account) {
    private val sending = Mutex()

    /** [like] null takes a rating back. */
    suspend fun rate(video: VideoItem, like: Boolean?) {
        dao.unsave(Saved.LIKED, video.id)
        dao.unsave(Saved.DISLIKED, video.id)
        if (like != null) dao.save(Saved.of(if (like) Saved.LIKED else Saved.DISLIKED, video))
        send("rate", "${video.id} ${like ?: "none"}")
    }

    suspend fun saveForLater(video: VideoItem, on: Boolean) {
        if (on) dao.save(Saved.of(Saved.LATER, video)) else dao.unsave(Saved.LATER, video.id)
        send("later", "${video.id} $on")
    }

    suspend fun follow(channel: Followed, on: Boolean) {
        if (on) dao.follow(channel) else dao.unfollow(channel.url)
        channelId(channel.url)?.let { send("follow", "$it $on") }
    }

    suspend fun blockChannel(url: String, name: String) = dao.block(Blocked(url, name, isChannel = true))
    suspend fun blockWord(word: String) = dao.block(Blocked(word.trim(), word.trim(), isChannel = false))

    private suspend fun send(kind: String, target: String) {
        if (account.state == Account.State.SignedOut) return
        dao.enqueue(Pending(kind = kind, target = target))
        flush()
    }

    /** Sends what is waiting, in order. Stops at the first thing that has to wait longer. */
    suspend fun flush() = sending.withLock {
        for (action in dao.pending()) {
            val (id, value) = action.target.split(' ', limit = 2)
            attempt {
                when (action.kind) {
                    "rate" -> tube.rate(id, value.toBooleanStrictOrNull())
                    "later" -> tube.editPlaylist("WL", id, add = value.toBoolean())
                    "follow" -> tube.subscribe(id, value.toBoolean())
                }
            }.onFailure {
                // Refused for good: trying again would only block everything behind it.
                val hopeless = it is HttpError && it.code in 400..499 && it.code != 401 && it.code != 429
                if (!hopeless) return@withLock
            }
            dao.sent(action.id)
        }
    }

    companion object {
        fun channelId(url: String): String? = Regex("/channel/(UC[\\w-]+)").find(url)?.groupValues?.get(1)
    }
}
