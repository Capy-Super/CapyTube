package app.capytube.data.innertube

import app.capytube.data.FeedItem
import app.capytube.data.PlaylistItem
import app.capytube.data.VideoItem
import app.capytube.data.local.Followed
import app.capytube.data.thumbnailOf
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** [unknown] names what was passed over, to tell an empty list from one that could not be read. */
class FeedPage(val items: List<FeedItem>, val continuation: String?, val unknown: Set<String> = emptySet())

/**
 * Reads a feed by walking only through [containers] we know and picking up only [readers] we know.
 * Anything else is skipped without being looked into, which is how ads stay out: an ad slot is not
 * on the list, and neither is any new kind of ad YouTube may come up with.
 */
object FeedParser {
    private val containers = setOf(
        // Page
        "contents", "content", "tabs", "tabRenderer", "singleColumnBrowseResultsRenderer", "twoColumnBrowseResultsRenderer",
        // Lists
        "sectionListRenderer", "itemSectionRenderer", "shelfRenderer", "verticalListRenderer", "horizontalListRenderer",
        "richGridRenderer", "richItemRenderer", "richSectionRenderer", "gridRenderer", "items",
        "playlistVideoListRenderer", "expandedShelfContentsRenderer",
        // Next pages
        "continuationContents", "sectionListContinuation", "itemSectionContinuation", "gridContinuation", "playlistVideoListContinuation",
        "onResponseReceivedActions", "appendContinuationItemsAction", "reloadContinuationItemsCommand", "continuationItems",
    )
    private val readers: Map<String, (JsonElement) -> FeedItem?> = mapOf(
        "videoRenderer" to ::video, "compactVideoRenderer" to ::video, "gridVideoRenderer" to ::video, "playlistVideoRenderer" to ::video,
        "lockupViewModel" to ::lockup, "elementRenderer" to ::element,
        "gridPlaylistRenderer" to ::playlist, "compactPlaylistRenderer" to ::playlist, "playlistRenderer" to ::playlist,
    )

    fun parse(root: JsonObject): FeedPage {
        val found = ArrayList<FeedItem>()
        var continuation: String? = null
        val unknown = LinkedHashSet<String>()

        fun walk(node: JsonElement) {
            when (node) {
                is JsonArray -> node.forEach(::walk)
                is JsonObject -> for ((key, value) in node) {
                    val reader = readers[key]
                    when {
                        reader != null -> reader(value)?.let(found::add) ?: unknown.add(modelOf(value)?.keys?.firstOrNull() ?: key)
                        key in containers -> walk(value)
                        key == "continuations" -> continuation = continuation ?: value[0]["nextContinuationData"]["continuation"].text
                        key == "continuationItemRenderer" ->
                            continuation = value["continuationEndpoint"]["continuationCommand"]["token"].text ?: continuation
                        // The newer form. The list's own comes first; one that follows is for the page around it.
                        key == "continuationItemViewModel" ->
                            continuation = continuation ?: value["continuationCommand"]["innertubeCommand"]["continuationCommand"]["token"].text
                        key.endsWith("Renderer") || key.endsWith("ViewModel") -> unknown += key
                    }
                }
                else -> Unit
            }
        }
        walk(root)
        return FeedPage(found.distinctBy { it.key }, continuation, unknown)
    }

    private fun video(v: JsonElement): VideoItem? {
        val id = v["videoId"].text ?: return null
        val badges = v["badges"].list.mapNotNull { it["metadataBadgeRenderer"]["style"].text }
        if (badges.any { "_AD" in it }) return null
        val byline = v["ownerText"] ?: v["longBylineText"] ?: v["shortBylineText"]
        val avatar = v["channelThumbnail"] ?: v["channelThumbnailSupportedRenderers"]["channelThumbnailWithLinkRenderer"]["thumbnail"]
        return VideoItem(
            id = id,
            title = v["title"].label ?: return null,
            channel = byline.label.orEmpty(),
            channelUrl = byline["runs"][0]["navigationEndpoint"]["browseEndpoint"]["browseId"].text?.let(::channelUrl),
            channelAvatar = avatar["thumbnails"].list.lastOrNull()["url"].text,
            durationSec = v["lengthText"].label?.let(::seconds) ?: 0,
            views = v["viewCountText"].label?.filter(Char::isDigit)?.toLongOrNull() ?: -1,
            published = v["publishedTimeText"].label,
            isLive = badges.any { "LIVE" in it },
        )
    }

    /** The shape the website uses now, for videos and playlists alike. */
    private fun lockup(v: JsonElement): FeedItem? {
        val id = v["contentId"].text ?: return null
        val meta = v["metadata"]["lockupMetadataViewModel"]
        val title = meta["title"].label ?: return null
        val rows = meta["metadata"]["contentMetadataViewModel"]["metadataRows"].list.map { row -> row["metadataParts"].list.mapNotNull { it["text"].label } }
        val picture = v["contentImage"]
        return when (v["contentType"].text) {
            "LOCKUP_CONTENT_TYPE_VIDEO" -> {
                val labels = picture.findAll("thumbnailBadgeViewModel").mapNotNull { it["text"].text }.toList()
                VideoItem(
                    id = id, title = title, channel = rows.getOrNull(0)?.firstOrNull().orEmpty(),
                    channelUrl = meta["image"].findAll("browseId").firstOrNull().text?.let(::channelUrl),
                    channelAvatar = meta["image"].findAll("sources").firstOrNull()[0]["url"].text,
                    durationSec = labels.firstNotNullOfOrNull { seconds(it).takeIf { s -> s > 0 } } ?: 0,
                    published = rows.getOrNull(1)?.joinToString(" · "),
                    isLive = picture.findAll("badgeStyle").any { "LIVE" in it.text.orEmpty() },
                )
            }
            "LOCKUP_CONTENT_TYPE_PLAYLIST" -> PlaylistItem(
                playlistUrl(id, v.findAll("watchEndpoint").firstNotNullOfOrNull { it["videoId"].text }), title, rows.firstOrNull()?.firstOrNull(), picture.findAll("sources").firstOrNull()[0]["url"].text,
            )
            else -> null
        }
    }

    private fun modelOf(element: JsonElement) = element["newElement"]["type"]["componentType"]["model"] as? JsonObject

    /** A card of the phone app. Most kinds are ads, buttons and decoration; only the two for videos are read. */
    private fun element(e: JsonElement): VideoItem? {
        if (e["compatibilityOptions"]["adLoggingData"] != null) return null
        val model = modelOf(e)
        val card = model["videoWithContextModel"]["videoWithContextData"] ?: model["compactVideoModel"]["compactVideoData"] ?: return null
        val data = card["videoData"]
        val id = card["onTap"].findAll("watchEndpoint").firstNotNullOfOrNull { it["videoId"].text } ?: return null
        val meta = data["lockupMetadata"]["lockupMetadataViewModel"]
        // "Channel · 12 N lượt xem · 3 ngày trước", or the same with wide gaps where newer versions draw icons.
        val line = meta["metadata"]["contentMetadataViewModel"]["metadataRows"].list
            .flatMap { row -> row["metadataParts"].list.mapNotNull { it["text"].label } }.joinToString(" · ")
            .split(Regex("\\s·\\s|[\\s\\p{Z}\\uFFFC]{2,}")).filter { it.isNotBlank() }
        val avatar = data["avatar"]
        return VideoItem(
            id = id, title = meta["title"].label ?: return null, channel = line.firstOrNull().orEmpty(),
            channelUrl = avatar["endpoint"].findAll("browseId").firstOrNull().text?.let(::channelUrl),
            channelAvatar = avatar["image"]["sources"].list.lastOrNull()["url"].text,
            durationSec = data["thumbnail"]["timestampText"].text?.let(::seconds) ?: 0,
            published = line.drop(1).joinToString(" · ").ifEmpty { null },
            isLive = "LIVE" in data["thumbnail"]["timestampStyle"].text.orEmpty(),
        )
    }

    private fun playlist(v: JsonElement): PlaylistItem? {
        val id = v["playlistId"].text ?: return null
        val count = (v["videoCountText"].label ?: v["videoCountShortText"].label ?: v["videoCount"].text)?.filter(Char::isDigit)?.toLongOrNull()
        return PlaylistItem(
            playlistUrl(id, v.findAll("watchEndpoint").firstNotNullOfOrNull { it["videoId"].text }), v["title"].label ?: return null, v["shortBylineText"].label,
            v.findAll("thumbnails").firstOrNull().list.lastOrNull()["url"].text, count ?: -1,
        )
    }

    /** Subscribed channels, from their own page or from the side menu. */
    fun channels(root: JsonObject): List<Followed> {
        val cards = (root.findAll("channelRenderer") + root.findAll("gridChannelRenderer") + root.findAll("compactChannelRenderer")).mapNotNull { c ->
            Followed(channelUrl(c["channelId"].text ?: return@mapNotNull null), (c["title"] ?: c["displayName"]).label ?: return@mapNotNull null, picture(c["thumbnail"]))
        }
        val menu = root.findAll("guideEntryRenderer").mapNotNull { e ->
            val id = e["navigationEndpoint"]["browseEndpoint"]["browseId"].text?.takeIf { it.startsWith("UC") } ?: return@mapNotNull null
            Followed(channelUrl(id), e["formattedTitle"].label ?: return@mapNotNull null, picture(e["thumbnail"]))
        }
        val phone = root.findAll("compactChannelData").mapNotNull { c ->
            val id = c["onTap"].findAll("browseId").firstOrNull().text?.takeIf { it.startsWith("UC") } ?: return@mapNotNull null
            Followed(channelUrl(id), c["title"].text ?: return@mapNotNull null, c["avatar"]["image"]["sources"].list.lastOrNull()["url"].text?.let(::whole))
        }
        return (cards + menu + phone).toList()
    }

    private fun picture(p: JsonElement?) = p["thumbnails"].list.lastOrNull()["url"].text?.let(::whole)
    private fun whole(url: String) = if (url.startsWith("//")) "https:$url" else url

    /** The Shorts sequence. Only entries that are a plain short are taken; ads carry an ad block. */
    fun shorts(root: JsonObject): FeedPage = FeedPage(
        root["entries"].list.mapNotNull { entry ->
            val reel = entry["command"]["reelWatchEndpoint"]
            val id = reel["videoId"].text ?: return@mapNotNull null
            if (reel["adClientParams"]["isAd"].text == "true") return@mapNotNull null
            VideoItem(id, title = "", thumbnail = reel["thumbnail"]["thumbnails"].list.lastOrNull()["url"].text ?: thumbnailOf(id), isShort = true)
        },
        root["continuationEndpoint"]["continuationCommand"]["token"].text,
    )

    private fun channelUrl(id: String) = "https://www.youtube.com/channel/$id"
    /** A Mix keeps the video it was made around: YouTube hands out a Mix only next to a video. */
    fun playlistUrl(id: String, seed: String? = null) =
        if (isMix(id) && seed != null) "https://www.youtube.com/watch?v=$seed&list=$id" else "https://www.youtube.com/playlist?list=$id"

    /** "RD…" lists are Mixes YouTube makes up and has no page for; "RDCLAK…" are albums, real playlists. */
    fun isMix(id: String) = id.startsWith("RD") && !id.startsWith("RDCLAK")

    /** The video a Mix id was made from, for the kinds that carry it: RD, RDMM and RDAMVM followed by the video. */
    fun mixSeed(id: String): String? = listOf("RDAMVM", "RDMM", "RD").firstOrNull(id::startsWith)
        ?.let { id.removePrefix(it) }?.takeIf { it.length == 11 }

    /**
     * The list beside the player while a Mix plays. It has no end: the next window starts at the
     * last video, written as "videoId:index" in the continuation.
     */
    fun mix(root: JsonObject): FeedPage {
        val panels = root["contents"]["twoColumnWatchNextResults"]["playlist"]["playlist"]["contents"].list.mapNotNull { it["playlistPanelVideoRenderer"] }
        val last = panels.lastOrNull()
        val at = last?.get("navigationEndpoint")?.get("watchEndpoint")?.get("index")?.text
        return FeedPage(panels.mapNotNull(::video).distinctBy { it.key }, last?.get("videoId")?.text?.let { id -> at?.let { "$id:$it" } })
    }

    /** "1:31:18" to 5478, and 0 for anything that is not a time. */
    fun seconds(clock: String): Long {
        if (':' !in clock) return 0
        return clock.split(':').fold(0L) { sum, part -> sum * 60 + (part.trim().toLongOrNull() ?: return 0) }
    }
}
