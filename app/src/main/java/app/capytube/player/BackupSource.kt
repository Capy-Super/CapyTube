package app.capytube.player

import app.capytube.data.VideoItem
import app.capytube.data.innertube.get
import app.capytube.data.innertube.list
import app.capytube.data.innertube.text
import kotlinx.serialization.json.JsonElement
import java.io.IOException

/** What the backup knows about a video: enough to play it and to name it. */
class Backup(val playable: Playable, val video: VideoItem)

/** Reads the answer of YouTube's player call directly, without NewPipeExtractor. */
object BackupSource {
    private val TYPE = Regex("(\\w+/\\w+); codecs=\"([^\"]+)\"")

    fun read(json: JsonElement, hasHardwareDecoder: (String) -> Boolean): Backup {
        val status = json["playabilityStatus"]
        if (status["status"].text != "OK") throw IOException(status["reason"].text ?: "Not playable")
        val details = json["videoDetails"]
        val id = details["videoId"].text ?: throw IOException("No video")
        val seconds = details["lengthSeconds"].text?.toLongOrNull() ?: 0
        val streams = json["streamingData"]
        val tracks = streams["adaptiveFormats"].list.mapNotNull { track(id, it) }
        val video = tracks.filter { it.mime.startsWith("video") }
        val audio = tracks.filter { it.mime.startsWith("audio") }
        val hls = streams["hlsManifestUrl"].text
        val playable = when {
            video.isNotEmpty() && audio.isNotEmpty() && seconds > 0 ->
                Playable.Dash(dashManifest(seconds * 1000, StreamResolver.decodable(video, hasHardwareDecoder), audio))
            hls != null -> Playable.Hls(hls)
            else -> throw IOException("No playable stream for $id")
        }
        val item = VideoItem(
            id = id, title = details["title"].text.orEmpty(), channel = details["author"].text.orEmpty(),
            channelUrl = details["channelId"].text?.let { "https://www.youtube.com/channel/$it" },
            durationSec = seconds, views = details["viewCount"].text?.toLongOrNull() ?: -1,
        )
        return Backup(playable, item)
    }

    private fun track(id: String, f: JsonElement): Track? {
        val (mime, codecs) = TYPE.find(f["mimeType"].text ?: return null)?.destructured ?: return null
        // Streams with dynamic range compression sound flat next to the others.
        if (f["isDrc"].text == "true") return null
        val language = f["audioTrack"]["id"].text
        val name = (if (mime.startsWith("video")) "v" else "a") + f["itag"].text + if (mime.startsWith("audio")) "-${language.orEmpty()}" else ""
        return Track(
            id = name, url = "${f["url"].text ?: return null}&${Offline.MARK}=$id/$name", mime = mime, codecs = codecs,
            bitrate = f["bitrate"].text?.toIntOrNull() ?: 0,
            init = range(f["initRange"]) ?: return null, index = range(f["indexRange"]) ?: return null,
            width = f["width"].text?.toIntOrNull() ?: 0, height = f["height"].text?.toIntOrNull() ?: 0, fps = f["fps"].text?.toIntOrNull() ?: 0,
            sampleRate = f["audioSampleRate"].text?.toIntOrNull() ?: 0,
            language = language?.substringBefore('.'), label = f["audioTrack"]["displayName"].text,
            isOriginal = language == null || f["audioTrack"]["audioIsDefault"].text == "true",
        )
    }

    private fun range(r: JsonElement?): IntRange? {
        val start = r["start"].text?.toIntOrNull() ?: return null
        return start..(r["end"].text?.toIntOrNull() ?: return null)
    }
}
