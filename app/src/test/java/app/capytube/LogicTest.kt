package app.capytube

import androidx.media3.common.PlaybackException
import app.capytube.data.AdBlock
import app.capytube.data.Captions
import app.capytube.data.Community
import app.capytube.data.FeedFilter
import app.capytube.data.Line
import app.capytube.data.VideoItem
import app.capytube.data.auth.WebSession
import app.capytube.data.innertube.FeedParser
import app.capytube.data.innertube.InnerTube
import app.capytube.data.local.Backup as SavedBackup
import app.capytube.data.local.Blocked
import app.capytube.player.Backup
import app.capytube.player.BackupSource
import app.capytube.player.PlaybackService
import app.capytube.player.CastMessage
import app.capytube.player.TvBridge
import app.capytube.player.Playable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import app.capytube.data.SponsorBlock
import app.capytube.data.extractor.toFeed
import app.capytube.data.interleave
import app.capytube.player.Recovery
import app.capytube.player.Recovery.Action
import app.capytube.player.StreamResolver
import app.capytube.player.Track
import app.capytube.player.dashManifest
import app.capytube.ui.Swipe
import app.capytube.ui.seekSpan
import app.capytube.ui.swipeOf
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import javax.xml.parsers.DocumentBuilderFactory

class LogicTest {
    private fun json(text: String) = Json.parseToJsonElement(text) as JsonObject

    @Test fun `a mix keeps its video and pages from its last one`() {
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk&list=RDEMxyz", FeedParser.playlistUrl("RDEMxyz", "abcdefghijk"))
        assertEquals("https://www.youtube.com/playlist?list=RDCLAK5uy_a", FeedParser.playlistUrl("RDCLAK5uy_a", "abcdefghijk"))
        assertEquals("https://www.youtube.com/playlist?list=PLx", FeedParser.playlistUrl("PLx", "abcdefghijk"))
        assertEquals("dQw4w9WgXcQ", FeedParser.mixSeed("RDdQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", FeedParser.mixSeed("RDMMdQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", FeedParser.mixSeed("RDAMVMdQw4w9WgXcQ"))
        assertEquals(null, FeedParser.mixSeed("RDEMhBnkBDJrxr8m_oEPwVM3XQ"))

        fun panel(id: String, at: Int) = """{"playlistPanelVideoRenderer":{"videoId":"$id","title":{"simpleText":"T $id"},"lengthText":{"simpleText":"3:34"},"navigationEndpoint":{"watchEndpoint":{"videoId":"$id","index":$at}}}}"""
        val page = FeedParser.mix(json("""{"contents":{"twoColumnWatchNextResults":{"playlist":{"playlist":{"contents":[${panel("aaaaaaaaaaa", 0)},${panel("bbbbbbbbbbb", 1)}]}}}}}"""))
        assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb"), page.items.map { (it as VideoItem).id })
        assertEquals("bbbbbbbbbbb:1", page.continuation)

        val lockup = json("""{"contents":[{"lockupViewModel":{"contentId":"RDEMxyz","contentType":"LOCKUP_CONTENT_TYPE_PLAYLIST","metadata":{"lockupMetadataViewModel":{"title":{"content":"Danh sách kết hợp"}}},"rendererContext":{"commandContext":{"onTap":{"innertubeCommand":{"watchEndpoint":{"videoId":"abcdefghijk","playlistId":"RDEMxyz"}}}}}}}]}""")
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk&list=RDEMxyz", (FeedParser.parse(lockup).items.single() as app.capytube.data.PlaylistItem).url)
    }

    @Test fun `an answer meant for a stranger is noticed`() {
        assertTrue(InnerTube.asStranger(json("""{"responseContext":{"mainAppWebResponseContext":{"loggedOut":true}}}""")))
        assertTrue(InnerTube.asStranger(json("""{"responseContext":{"serviceTrackingParams":[{"params":[{"key":"logged_in","value":"0"}]}]}}""")))
        assertFalse(InnerTube.asStranger(json("""{"responseContext":{"mainAppWebResponseContext":{"loggedOut":false},"serviceTrackingParams":[{"params":[{"key":"logged_in","value":"1"}]}]}}""")))
        assertFalse(InnerTube.asStranger(json("""{"contents":{}}""")))

        assertEquals(null, WebSession.read("""ytcfg.set({"LOGGED_IN":false,"VISITOR_DATA":"x"})"""))
        assertEquals(WebSession("2", "10394"), WebSession.read("""ytcfg.set({"LOGGED_IN":true,"SESSION_INDEX":"2","DELEGATED_SESSION_ID":"10394"})"""))
        assertEquals(WebSession("0", null), WebSession.read("""ytcfg.set({"LOGGED_IN":true,"SESSION_INDEX":0})"""))
    }

    @Test fun `large places get large covers and a video starts as sharp as the connection allows`() {
        val sharp = "https://i.ytimg.com/vi/aqz-KE-bpKQ/hq720.jpg"
        listOf("https://i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault.jpg?sqp=x", "https://i9.ytimg.com/vi_webp/aqz-KE-bpKQ/mqdefault.webp", "https://i.ytimg.com/vi/aqz-KE-bpKQ/hq720.jpg?sqp=small")
            .forEach { assertEquals(sharp, SharpCovers.sharp(it, 1200)) }
        assertEquals(null, SharpCovers.sharp(sharp, 380))
        // Tall covers of Shorts, live pictures and avatars have no such twin.
        listOf("https://i.ytimg.com/vi/aqz-KE-bpKQ/oar2.jpg", "https://i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault_live.jpg", "https://yt3.ggpht.com/abc").forEach { assertEquals(null, SharpCovers.sharp(it, 1200)) }

        assertEquals(12_000_000, PlaybackService.startingSpeed(null, 12_000_000))
        assertEquals(listOf(2_500_000L, 9_000_000L, 40_000_000L), listOf(100_000L, 9_000_000L, 900_000_000L).map { PlaybackService.startingSpeed(it, 1) })
    }

    @Test fun `cards of the phone app are read and its ads are not`() {
        fun card(id: String, line: String, extra: String = "") = """{"elementRenderer":{$extra"newElement":{"type":{"componentType":{"model":{"videoWithContextModel":{"videoWithContextData":{
            "videoData":{"thumbnail":{"timestampText":"5:04","timestampStyle":"DEFAULT"},"avatar":{"image":{"sources":[{"url":"https://a/b"}]},"endpoint":{"innertubeCommand":{"browseEndpoint":{"browseId":"UC1"}}}},
            "lockupMetadata":{"lockupMetadataViewModel":{"title":{"content":"Mèo"},"metadata":{"contentMetadataViewModel":{"metadataRows":[{},{"metadataParts":[{"text":{"content":"$line"}}]}]}}}}},
            "onTap":{"innertubeCommand":{"x":{"watchEndpoint":{"watchEndpoint":{"videoId":"$id"}}}}}}}}}}}}}"""
        val ad = card("adadadadada", "Shop · Ad", """"compatibilityOptions":{"adLoggingData":{}},""")
        val other = """{"elementRenderer":{"newElement":{"type":{"componentType":{"model":{"carouselHeaderedLayoutModel":{}}}}}}}"""
        val page = FeedParser.parse(json("""{"contents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[
            ${card("aaaaaaaaaaa", "Kênh · 211\u00A0N lượt xem · 6 ngày trước")},$ad,$other,${card("bbbbbbbbbbb", "Kênh \u00A0  289\u00A0N   2 ngày trước")}]}}]}}}"""))
        val videos = page.items.filterIsInstance<VideoItem>()
        assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb"), videos.map { it.id })
        assertEquals(listOf("211\u00A0N lượt xem · 6 ngày trước", "289\u00A0N · 2 ngày trước"), videos.map { it.published })
        assertEquals(listOf("Kênh", "https://www.youtube.com/channel/UC1", "https://a/b", 304L), videos[0].run { listOf(channel, channelUrl, channelAvatar, durationSec) })
        assertEquals(setOf("videoWithContextModel", "carouselHeaderedLayoutModel"), page.unknown)
    }

    @Test fun `the website's newer lists and the subscribed channels are read`() {
        val more = """{"continuationItemViewModel":{"continuationCommand":{"innertubeCommand":{"continuationCommand":{"token":"%s"}}}}}"""
        val one = """{"lockupViewModel":{"contentId":"abcdefghijk","contentType":"LOCKUP_CONTENT_TYPE_VIDEO","metadata":{"lockupMetadataViewModel":{"title":{"content":"Một"}}}}}"""
        val page = FeedParser.parse(json("""{"contents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[$one,${more.format("list")}]}},${more.format("page")}]}}}"""))
        assertEquals(listOf("v:abcdefghijk") to "list", page.items.map { it.key } to page.continuation)

        val channels = FeedParser.channels(json("""{"a":[{"channelRenderer":{"channelId":"UC1","title":{"simpleText":"Kênh"},"thumbnail":{"thumbnails":[{"url":"//x/y"}]}}},
            {"guideEntryRenderer":{"formattedTitle":{"simpleText":"Hai"},"navigationEndpoint":{"browseEndpoint":{"browseId":"UC2"}}}},
            {"guideEntryRenderer":{"formattedTitle":{"simpleText":"Trang chủ"},"navigationEndpoint":{"browseEndpoint":{"browseId":"FEwhat_to_watch"}}}}]}"""))
        assertEquals(listOf("Kênh" to "https://x/y", "Hai" to null), channels.map { it.name to it.avatar })
    }

    @Test fun `messages to a TV survive the way there and back`() {
        val long = CastMessage("sender-1", "receiver-0", "urn:x-cast:test", "{\"title\":\"${"Đậu ".repeat(90)}\"}")
        assertEquals(long, CastMessage.decode(long.encode()))
        // As another program writes it: version 0, "a" to "b" about "c", text, "d".
        assertEquals(CastMessage("a", "b", "c", "d"), CastMessage.decode(byteArrayOf(8, 0, 0x12, 1, 97, 0x1A, 1, 98, 0x22, 1, 99, 0x28, 0, 0x32, 1, 100)))
    }

    @Test fun `a TV gets common formats and only addresses that lead through the phone`() {
        fun track(id: String, mime: String, codecs: String) = Track(id, "https://r1.googlevideo.com/v?id=$id&x=1&capytrack=abc/$id", mime, codecs, 1, 0..1, 2..3)
        val avc = track("v137", "video/mp4", "avc1.640028")
        val aac = track("a140-", "audio/mp4", "mp4a.40.2")
        val vp9 = track("v248", "video/webm", "vp9")
        val shown = TvBridge.forTv(dashManifest(1000, listOf(vp9, avc), listOf(aac))) { "http://phone/${it.substringAfter('?')}" }
        assertTrue("avc1" in shown && "mp4a" in shown && "vp9" !in shown)
        assertTrue(shown, "<BaseURL>http://phone/id=v137&x=1</BaseURL>" in shown)
        assertTrue("vp9" in TvBridge.forTv(dashManifest(1000, listOf(vp9), listOf(aac))) { it })

        val at = "https://manifest.googlevideo.com/a/list.m3u8".toHttpUrl()
        assertEquals("#EXT-X-MAP:URI=\"[https://manifest.googlevideo.com/a/i.mp4]\"\n[https://r1.googlevideo.com/s.ts]", TvBridge.playlist("#EXT-X-MAP:URI=\"i.mp4\"\nhttps://r1.googlevideo.com/s.ts", at) { "[$it]" })
        assertFalse(TvBridge.mayPass("https://192.168.1.1/".toHttpUrl()) || TvBridge.mayPass("https://evilgooglevideo.com/".toHttpUrl()))
    }

    @Test fun `ad addresses are blocked and video addresses are not`() {
        listOf(
            "https://googleads.g.doubleclick.net/pagead/id", "https://www.youtube.com/pagead/adview?x=1",
            "https://www.youtube.com/api/stats/ads?ver=2", "https://www.youtube.com/get_midroll_info", "https://pagead2.googlesyndication.com/x",
        ).forEach { assertTrue(it, AdBlock.isAd(it.toHttpUrl())) }
        listOf(
            "https://www.youtube.com/youtubei/v1/player", "https://rr5---sn-x.googlevideo.com/videoplayback?id=1",
            "https://i.ytimg.com/vi/a/hqdefault.jpg", "https://notdoubleclick.net/", "https://www.youtube.com/api/timedtext?v=a",
        ).forEach { assertFalse(it, AdBlock.isAd(it.toHttpUrl())) }
    }

    @Test fun `unknown kinds of feed items are dropped`() {
        val video = StreamInfoItem(0, "https://www.youtube.com/watch?v=aqz-KE-bpKQ", "Video", StreamType.VIDEO_STREAM)
        val unknown = object : InfoItem(InfoType.COMMENT, 0, "https://example.com/promoted", "Buy now") {}
        assertEquals(listOf("v:aqz-KE-bpKQ"), listOf(unknown, video, unknown).toFeed().map { it.key })
    }

    @Test fun `only segments of this video are skipped`() {
        val body = """[{"videoID":"other","segments":[{"segment":[1,2],"category":"sponsor","actionType":"skip"}]},
            {"videoID":"mine","segments":[{"segment":[20.5,30],"category":"sponsor","actionType":"skip","UUID":"x"},
            {"segment":[5,9],"category":"selfpromo","actionType":"skip"},{"segment":[0,9],"category":"sponsor","actionType":"mute"}]}]"""
        assertEquals(listOf(5000L to 9000L, 20500L to 30000L), SponsorBlock.parse(body, "mine").map { it.startMs to it.endMs })
        assertEquals(4, SponsorBlock.hashPrefix("aqz-KE-bpKQ").length)
    }

    @Test fun `expired addresses are renewed and recovery gives up in the end`() {
        val recovery = Recovery()
        val http = PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        repeat(Recovery.MAX_TRIES) { assertEquals(Action.RefreshAndRetry, recovery.onError(http, 403)) }
        assertEquals(Action.GiveUp, recovery.onError(http, 403))
        recovery.onProgress()
        assertEquals(Action.Retry, recovery.onError(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, null))
        assertEquals(Action.GiveUp, recovery.onError(PlaybackException.ERROR_CODE_DECODING_FAILED, null))
    }

    @Test fun `a video is looked up once until it expires or is refused`() = runBlocking {
        var calls = 0
        var now = 0L
        val resolver = StreamResolver({ calls++; StreamInfo(0, it, it, StreamType.VIDEO_STREAM, it, it, 0) }, { error("unused") }, { true }, { now })
        resolver.info("a"); resolver.info("a")
        assertEquals(1, calls)
        resolver.invalidate("a"); resolver.info("a")
        assertEquals(2, calls)
        now += 6 * 60 * 60 * 1000L
        resolver.info("a")
        assertEquals(3, calls)
    }

    @Test fun `the manifest is valid xml with one set per codec and language`() {
        fun video(id: String, codec: String, h: Int) =
            Track(id, "https://x/?a=1&b=2", "video/mp4", codec, 1000 * h, 0..99, 100..199, h * 16 / 9, h, 30)
        fun audio(id: String, lang: String, original: Boolean) =
            Track(id, "https://x/a", "audio/webm", "opus", 128000, 0..9, 10..19, sampleRate = 48000, language = lang, label = "\"$lang\" <1>", isOriginal = original)
        val xml = dashManifest(
            61_500, listOf(video("1", "av01.0.08M.08", 720), video("2", "av01.0.09M.08", 1080), video("3", "vp9", 720)),
            listOf(audio("4", "en", true), audio("5", "vi", false)),
        )
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.byteInputStream())
        assertEquals("PT61.500S", doc.documentElement.getAttribute("mediaPresentationDuration"))
        assertEquals(4, doc.getElementsByTagName("AdaptationSet").length)
        assertEquals("https://x/?a=1&b=2", doc.getElementsByTagName("BaseURL").item(0).textContent)
        val roles = doc.getElementsByTagName("Role").let { l -> (0 until l.length).map { l.item(it).attributes.getNamedItem("value").nodeValue } }
        assertEquals(listOf("main", "dub"), roles)
    }

    @Test fun `no source fills the top of the page`() =
        assertEquals(listOf(1, 4, 6, 2, 5, 3), interleave(listOf(listOf(1, 2, 3), listOf(4, 5), listOf(6))))

    @Test fun `the second source takes over when the first fails or is refused`() = runBlocking {
        val dash = Playable.Dash("second")
        val second = Backup(dash, VideoItem("a", "A"))
        val broken = StreamResolver({ error("changed again") }, { second }, { true })
        assertEquals(dash, broken.playable("a"))

        // The first source answers with a live address, so the two can be told apart.
        val refused = StreamResolver({ live(it) }, { second }, { true })
        assertEquals(Playable.Hls("https://x/live"), refused.playable("a"))
        refused.invalidate("a")
        assertEquals(Playable.Hls("https://x/live"), refused.playable("a"))
        refused.invalidate("a")
        assertEquals(dash, refused.playable("a"))
    }

    private fun live(id: String) = StreamInfo(0, id, id, StreamType.LIVE_STREAM, id, id, 0).apply { hlsUrl = "https://x/live"; audioStreams = emptyList(); videoOnlyStreams = emptyList() }

    @Test fun `the player answer is read without drc sound and refusals are errors`() {
        val json = Json.parseToJsonElement("""{"playabilityStatus":{"status":"OK"},"videoDetails":{"videoId":"abc","title":"T","author":"C","channelId":"UC1","lengthSeconds":"10"},
            "adPlacements":[{"adPlacementRenderer":{}}],"streamingData":{"adaptiveFormats":[
            {"itag":303,"url":"https://x/v?a=1","mimeType":"video/webm; codecs=\"vp9\"","bitrate":1,"width":1920,"height":1080,"fps":60,"initRange":{"start":"0","end":"9"},"indexRange":{"start":"10","end":"19"}},
            {"itag":251,"url":"https://x/a?a=1","mimeType":"audio/webm; codecs=\"opus\"","bitrate":1,"initRange":{"start":"0","end":"9"},"indexRange":{"start":"10","end":"19"}},
            {"itag":250,"url":"https://x/drc","mimeType":"audio/webm; codecs=\"opus\"","bitrate":1,"isDrc":true,"initRange":{"start":"0","end":"9"},"indexRange":{"start":"10","end":"19"}}]}}""")
        val read = BackupSource.read(json) { true }
        val manifest = (read.playable as Playable.Dash).manifest
        assertTrue("https://x/v?a=1&amp;capytrack=abc/v303" in manifest)
        assertFalse("drc" in manifest)
        assertEquals("T", read.video.title)
        assertTrue(runCatching { BackupSource.read(Json.parseToJsonElement("""{"playabilityStatus":{"status":"LOGIN_REQUIRED"}}""")) { true } }.isFailure)
    }

    @Test fun `ads in a feed are never read, whatever they are called`() {
        fun video(id: String, extra: String = "") = """{"videoRenderer":{"videoId":"$id","title":{"runs":[{"text":"V $id"}]},"lengthText":{"simpleText":"1:02:03"}$extra}}"""
        val feed = """{"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"richGridRenderer":{"contents":[
            {"richItemRenderer":{"content":${video("good1")}}},
            {"richItemRenderer":{"content":{"adSlotRenderer":{"fulfillmentContent":{"inFeedAdLayoutRenderer":{"content":${video("ad1")}}}}}}},
            {"richItemRenderer":{"content":{"promotedVideoRenderer":{"videoId":"ad2","title":{"simpleText":"Buy"}}}}},
            {"richItemRenderer":{"content":{"somethingNewRenderer":{"contents":[${video("ad3")}]}}}},
            {"richItemRenderer":{"content":${video("ad4", ""","badges":[{"metadataBadgeRenderer":{"style":"BADGE_STYLE_TYPE_AD"}}]""")}}},
            {"richItemRenderer":{"content":{"lockupViewModel":{"contentId":"good2","contentType":"LOCKUP_CONTENT_TYPE_VIDEO","metadata":{"lockupMetadataViewModel":{"title":{"content":"L"}}}}}}},
            {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"next"}}}}]}}}}]}}}"""
        val page = FeedParser.parse(Json.parseToJsonElement(feed) as JsonObject)
        assertEquals(listOf("v:good1", "v:good2"), page.items.map { it.key })
        assertEquals("next", page.continuation)
        assertEquals(3723L, (page.items[0] as VideoItem).durationSec)
        val shorts = """{"entries":[{"command":{"reelWatchEndpoint":{"videoId":"s1"}}},{"command":{"reelWatchEndpoint":{"videoId":"s2","adClientParams":{"isAd":true}}}},{"command":{"adSlot":{"videoId":"s3"}}}]}"""
        assertEquals(listOf("v:s1"), FeedParser.shorts(Json.parseToJsonElement(shorts) as JsonObject).items.map { it.key })
    }

    @Test fun `the filter hides what was blocked but not what was opened on purpose`() {
        val filter = FeedFilter.of(listOf(Blocked("https://c/1", "C", true), Blocked("Giật Tít", "Giật Tít", false)), hideShorts = true, watched = setOf("seen"))
        fun v(id: String, title: String = "x", channel: String? = null, short: Boolean = false) = VideoItem(id, title, channelUrl = channel, isShort = short)
        assertTrue(filter.allows(v("a")))
        assertFalse(filter.allows(v("a", channel = "https://c/1")))
        assertFalse(filter.allows(v("a", "Tin GIAT TIT hôm nay")))
        assertFalse(filter.allows(v("seen")))
        assertTrue(filter.allows(v("seen"), browsing = true))
        assertFalse(filter.allows(v("s", short = true)))
    }

    @Test fun `captions are cut where the next begins, found without accents and paired by time`() {
        val lines = Captions.parse(Json.parseToJsonElement("""{"events":[{"tStartMs":0,"dDurationMs":5000,"segs":[{"utf8":"Xin "},{"utf8":"chào"}]},{"tStartMs":100,"segs":[{"utf8":"\n"}]},{"tStartMs":2000,"dDurationMs":1000,"segs":[{"utf8":"Đi thôi"}]}]}"""))
        assertEquals(listOf(Line(0, 2000, "Xin chào"), Line(2000, 3000, "Đi thôi")), lines)
        assertEquals("Đi thôi", Captions.at(lines, 2500)?.text)
        assertEquals(null, Captions.at(lines, 3500))
        assertEquals(1, Captions.search(lines, "di thoi").size)
        assertEquals("Hello", Captions.pair(lines, listOf(Line(0, 1900, "Hello")))[0].translation)
    }


    @Test fun `small readers`() {
        assertEquals("EgthcXotS0UtYnBLUSoCCABQBw%3D%3D", InnerTube.commentParams("aqz-KE-bpKQ"))
        assertEquals("UCabc-1", Actions.channelId("https://www.youtube.com/channel/UCabc-1"))
        assertEquals("Calm title for GPU", Community.bestTitle(Json.parseToJsonElement("""{"titles":[{"title":"LOUD","original":true,"votes":0},{"title":"Calm title for >GPU","original":false,"votes":1,"locked":false}]}""")))
        assertEquals(listOf("https://y/c"), SavedBackup.newPipe("""{"subscriptions":[{"service_id":0,"url":"https://y/c","name":"C"},{"service_id":1,"url":"https://s","name":"S"}]}""").map { it.url })
    }

    @Test fun `a swipe over the video means what its place and direction say`() {
        fun full(x: Float, dx: Float, dy: Float) = swipeOf(x, dx, dy, full = true, canSeek = true)
        fun page(x: Float, dx: Float, dy: Float) = swipeOf(x, dx, dy, full = false, canSeek = true)
        assertEquals(Swipe.Brightness, full(0.4f, 1f, 9f))
        assertEquals(Swipe.Volume, full(0.6f, 1f, -9f))
        assertEquals(Swipe.Seek, full(0.1f, -9f, 1f))
        assertEquals(Swipe.Brightness, page(0.1f, 0f, 9f))
        assertEquals(Swipe.Volume, page(0.9f, 0f, 9f))
        // The middle still pulls the video down, and a live stream cannot be moved through.
        assertEquals(null, page(0.5f, 0f, 9f))
        assertEquals(null, swipeOf(0.5f, 9f, 0f, full = true, canSeek = false))
        assertEquals(listOf(30_000L, 90_000L, 120_000L, 300_000L), listOf(30_000L, 600_000L, 1_200_000L, 9_000_000L).map(::seekSpan))
    }
}
