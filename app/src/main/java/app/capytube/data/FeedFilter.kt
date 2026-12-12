package app.capytube.data

import app.capytube.data.Captions.Companion.plain
import app.capytube.data.local.Blocked

/** What the user does not want in their lists. */
data class FeedFilter(
    val channels: Set<String> = emptySet(),
    val words: List<String> = emptyList(),
    val hideShorts: Boolean = false,
    val watched: Set<String> = emptySet(),
) {
    /** [browsing] is a page the user opened on purpose, where watched videos and shorts stay. */
    fun allows(item: FeedItem, browsing: Boolean = false): Boolean = when (item) {
        is VideoItem -> item.channelUrl !in channels && clean(item.title) &&
            (browsing || (!(hideShorts && item.isShort) && item.id !in watched))
        is ChannelItem -> item.url !in channels && clean(item.name)
        is PlaylistItem -> clean(item.title)
    }

    private fun clean(title: String) = words.isEmpty() || plain(title).let { t -> words.none { it in t } }

    companion object {
        fun of(blocked: List<Blocked>, hideShorts: Boolean, watched: Set<String>) = FeedFilter(
            blocked.filter { it.isChannel }.mapTo(HashSet()) { it.value },
            blocked.filterNot { it.isChannel }.map { plain(it.value) }.filter { it.isNotEmpty() },
            hideShorts, watched,
        )
    }
}
