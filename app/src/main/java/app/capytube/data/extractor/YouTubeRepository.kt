package app.capytube.data.extractor

import app.capytube.data.ChannelItem
import app.capytube.data.FeedItem
import app.capytube.data.PlaylistItem
import app.capytube.data.VideoItem
import app.capytube.data.attempt
import app.capytube.data.innertube.FeedParser
import app.capytube.data.innertube.InnerTube
import app.capytube.data.interleave
import app.capytube.data.thumbnailOf
import app.capytube.data.watchUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList.YouTube
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.utils.Utils

/** One page of results, and where the next one is. */
class PageOf<T>(val items: List<T>, val next: Page?)

/** Public YouTube data, no account needed. The only class that talks to NewPipeExtractor lists. */
class YouTubeRepository(private val tube: InnerTube) {

    suspend fun suggestions(query: String): List<String> = io { YouTube.suggestionExtractor.suggestionList(query) }

    /** [kind] is one of the content filters of YoutubeSearchQueryHandlerFactory. */
    suspend fun search(query: String, kind: String, page: Page?): PageOf<FeedItem> = io {
        val handler = YouTube.searchQHFactory.fromQuery(query, listOf(kind), "")
        if (page == null) {
            SearchInfo.getInfo(YouTube, handler).let { PageOf(it.relatedItems.toFeed(), it.nextPage) }
        } else {
            SearchInfo.getMoreItems(YouTube, handler, page).let { PageOf(it.items.toFeed(), it.nextPage) }
        }
    }

    suspend fun channel(url: String): ChannelInfo = io { ChannelInfo.getInfo(YouTube, url) }

    suspend fun channelTab(tab: ListLinkHandler, page: Page?): PageOf<FeedItem> = io {
        if (page == null) {
            ChannelTabInfo.getInfo(YouTube, tab).let { PageOf(it.relatedItems.toFeed(), it.nextPage) }
        } else {
            ChannelTabInfo.getMoreItems(YouTube, tab, page).let { PageOf(it.items.toFeed(), it.nextPage) }
        }
    }

    suspend fun playlist(url: String, page: Page?): PageOf<FeedItem> = io {
        if (page == null) {
            PlaylistInfo.getInfo(YouTube, url).let { PageOf(it.relatedItems.toFeed(), it.nextPage) }
        } else {
            PlaylistInfo.getMoreItems(YouTube, url, page).let { PageOf(it.items.toFeed(), it.nextPage) }
        }
    }

    /** Null when [url] is no Mix this way can open; NewPipe is the way then. */
    suspend fun mix(url: String, page: Page?): PageOf<FeedItem>? {
        val list = url.toHttpUrlOrNull()?.queryParameter("list")?.takeIf(FeedParser::isMix) ?: return null
        val from = page?.id?.substringBefore(':') ?: url.toHttpUrl().queryParameter("v") ?: FeedParser.mixSeed(list) ?: return null
        val found = tube.mix(list, from, page?.id?.substringAfter(':')?.toIntOrNull() ?: 0)
        // The same window again means the Mix has nothing more to give.
        return PageOf(found.items, found.continuation?.takeIf { it.substringBefore(':') != from }?.let(::next))
    }

    suspend fun comments(videoId: String, page: Page?): PageOf<CommentsInfoItem> = io {
        val url = watchUrl(videoId)
        if (page == null) {
            CommentsInfo.getInfo(YouTube, url).let { PageOf(it.relatedItems, it.nextPage) }
        } else {
            CommentsInfo.getMoreItems(YouTube, url, page).let { PageOf(it.items, it.nextPage) }
        }
    }

    suspend fun streamInfo(videoId: String): StreamInfo = io { StreamInfo.getInfo(YouTube, watchUrl(videoId)) }

    /**
     * The first home page: what YouTube recommends, mixed with the newest videos of followed
     * channels and, without an account, with what goes with the videos watched last. One broken or
     * slow source never holds up the page. Later pages are more recommendations.
     */
    suspend fun home(followed: List<String>, recent: List<String>, page: Page?, signedIn: Boolean): PageOf<FeedItem> = coroutineScope {
        if (page != null) return@coroutineScope tube.feed(InnerTube.HOME, page.id).let { PageOf(it.items, it.continuation?.let(::next)) }

        val gate = Semaphore(6)
        fun <T> source(load: suspend () -> T) = async { gate.withPermit { withTimeoutOrNull(6_000) { attempt { load() }.getOrNull() } } }
        // The main feed gets more time than the rest, and a second try: on a slow line the first
        // answer can take longer than the others, and an empty page is how YouTube says "busy".
        val recommended = async {
            gate.withPermit {
                repeat(2) {
                    withTimeoutOrNull(15_000) { attempt { tube.feed(InnerTube.HOME) }.getOrNull() }?.takeIf { it.items.isNotEmpty() }?.let { return@withPermit it }
                }
                null
            }
        }
        val channels = if (signedIn) emptyList() else followed.take(12).map { source { uploads(it).take(4) } }
        val related = if (signedIn) emptyList() else recent.take(3).map { source { streamInfo(it).relatedItems.toFeed().filterIsInstance<VideoItem>().take(10) } }

        val personal = interleave((channels + related).awaitAll().filterNotNull())
        val feed = recommended.await()
        val main = feed?.items.orEmpty().ifEmpty { interleave(TRENDING.map { source { trending(it) } }.awaitAll().filterNotNull()) }
        // Two recommendations for each personal video.
        val all = interleave(listOf(main.filterIndexed { i, _ -> i % 2 == 0 }, personal, main.filterIndexed { i, _ -> i % 2 == 1 }))
        if (all.isEmpty()) trending(TRENDING.first())
        PageOf(all.distinctBy { it.key }, feed?.continuation?.let(::next))
    }

    /** Newest first across all followed channels, for when there is no account to ask. */
    suspend fun following(channels: List<String>): List<FeedItem> = coroutineScope {
        val gate = Semaphore(8)
        // ponytail: the 40 newest follows; the account's own feed has no such limit.
        val lists = channels.take(40).map { async { gate.withPermit { withTimeoutOrNull(8_000) { attempt { uploads(it).take(6) }.getOrNull() } } } }.awaitAll()
        interleave(lists.filterNotNull())
    }

    /** A page of one of the account's own feeds. */
    suspend fun feed(browseId: String, page: Page?): PageOf<FeedItem> =
        tube.feed(browseId, page?.id).let { PageOf(it.items, it.continuation?.let(::next)) }

    suspend fun shorts(page: Page?): PageOf<VideoItem> =
        tube.shorts(page?.id).let { PageOf(it.items.filterIsInstance<VideoItem>(), it.continuation?.let(::next)) }

    suspend fun newest(channelUrl: String): VideoItem? = uploads(channelUrl).firstOrNull()

    private suspend fun uploads(channelUrl: String): List<VideoItem> {
        val videos = channel(channelUrl).tabs.first { ChannelTabs.VIDEOS in it.contentFilters }
        return channelTab(videos, null).items.filterIsInstance<VideoItem>()
    }

    private fun next(continuation: String) = Page("", continuation)

    private suspend fun trending(id: String): List<VideoItem> = io {
        val kiosk = YouTube.kioskList.getExtractorById(id, null)
        kiosk.fetchPage()
        KioskInfo.getInfo(kiosk).relatedItems.toFeed().filterIsInstance<VideoItem>()
    }

    private suspend fun <T> io(block: () -> T): T = runInterruptible(Dispatchers.IO, block)

    companion object {
        val TRENDING = listOf("trending_music", "trending_gaming", "trending_podcasts_episodes", "trending_movies_and_shows")
    }
}

/** Keeps videos, channels and playlists. Any other kind of item is dropped. */
fun List<InfoItem>.toFeed(): List<FeedItem> = mapNotNull { item ->
    when (item) {
        is StreamInfoItem -> item.toVideo()
        is ChannelInfoItem -> ChannelItem(item.url, item.name, item.thumbnails.best(200), item.subscriberCount)
        is PlaylistInfoItem -> PlaylistItem(item.url, item.name, item.uploaderName, item.thumbnails.best(480), item.streamCount)
        else -> null
    }
}

private fun StreamInfoItem.toVideo(): VideoItem? {
    val id = attempt { YouTube.streamLHFactory.getId(url) }.getOrNull() ?: return null
    return VideoItem(
        id = id,
        title = name,
        channel = uploaderName.orEmpty(),
        channelUrl = uploaderUrl?.ifEmpty { null },
        channelAvatar = uploaderAvatars.best(100),
        thumbnail = thumbnails.best(480) ?: thumbnailOf(id),
        durationSec = duration.coerceAtLeast(0),
        views = viewCount,
        published = textualUploadDate,
        isLive = streamType == StreamType.LIVE_STREAM || streamType == StreamType.AUDIO_LIVE_STREAM,
        isShort = isShortFormContent,
    )
}

/** The smallest image that is at least [width] wide, else the widest one. */
fun List<Image>.best(width: Int): String? =
    (filter { it.width >= width }.minByOrNull { it.width } ?: maxByOrNull { it.width })?.url?.let(Utils::replaceHttpWithHttps)
