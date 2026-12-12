package app.capytube.data

import kotlinx.serialization.Serializable

/** Everything a list on screen may contain. Anything that is not one of these is never shown. */
sealed interface FeedItem {
    val key: String
}

@Serializable
data class VideoItem(
    val id: String,
    val title: String,
    val channel: String = "",
    val channelUrl: String? = null,
    val channelAvatar: String? = null,
    val thumbnail: String = thumbnailOf(id),
    val durationSec: Long = 0,
    val views: Long = -1,
    val published: String? = null,
    val isLive: Boolean = false,
    val isShort: Boolean = false,
) : FeedItem {
    override val key get() = "v:$id"
    val url get() = watchUrl(id)
}

data class ChannelItem(
    val url: String,
    val name: String,
    val avatar: String?,
    val subscribers: Long = -1,
) : FeedItem {
    override val key get() = "c:$url"
}

data class PlaylistItem(
    val url: String,
    val title: String,
    val channel: String?,
    val thumbnail: String?,
    val count: Long = -1,
) : FeedItem {
    override val key get() = "p:$url"
}

fun watchUrl(id: String) = "https://www.youtube.com/watch?v=$id"
fun thumbnailOf(id: String) = "https://i.ytimg.com/vi/$id/hqdefault.jpg"
