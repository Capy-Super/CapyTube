package app.capytube.player

import java.util.Locale

/** One downloadable file of a video: a single quality of picture or sound. */
data class Track(
    val id: String,
    val url: String,
    val mime: String,
    val codecs: String,
    val bitrate: Int,
    val init: IntRange,
    val index: IntRange,
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 0,
    val sampleRate: Int = 0,
    val language: String? = null,
    val label: String? = null,
    val isOriginal: Boolean = true,
) {
    val codecFamily get() = codecs.substringBefore('.').lowercase(Locale.ROOT)
}

/**
 * YouTube serves each quality as its own file. Listing them all in one DASH manifest is what lets
 * the player switch quality by itself as the network changes, without a pause.
 */
fun dashManifest(durationMs: Long, video: List<Track>, audio: List<Track>): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8"?>""")
    append("""<MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="static" profiles="urn:mpeg:dash:profile:isoff-on-demand:2011" """)
    append("""minBufferTime="PT1.5S" mediaPresentationDuration="PT${String.format(Locale.ROOT, "%.3f", durationMs / 1000.0)}S"><Period>""")

    // Only files with the same codec may share a set: the player switches freely inside one.
    video.groupBy { it.codecFamily }.values.forEach { set ->
        append("""<AdaptationSet contentType="video" mimeType="${set[0].mime}" subsegmentAlignment="true">""")
        set.forEach { t ->
            append("""<Representation id="${t.id.xml()}" codecs="${t.codecs.xml()}" bandwidth="${t.bitrate}" width="${t.width}" height="${t.height}"""")
            if (t.fps > 0) append(""" frameRate="${t.fps}"""")
            append(">").segmentBase(t).append("</Representation>")
        }
        append("</AdaptationSet>")
    }
    audio.groupBy { Triple(it.codecFamily, it.language, it.label) }.values.forEach { set ->
        val first = set[0]
        append("""<AdaptationSet contentType="audio" mimeType="${first.mime}" subsegmentAlignment="true"""")
        first.language?.let { append(""" lang="${it.xml()}"""") }
        append(">")
        append("""<Role schemeIdUri="urn:mpeg:dash:role:2011" value="${if (first.isOriginal) "main" else "dub"}"/>""")
        first.label?.let { append("<Label>${it.xml()}</Label>") }
        set.forEach { t ->
            append("""<Representation id="${t.id.xml()}" codecs="${t.codecs.xml()}" bandwidth="${t.bitrate}"""")
            if (t.sampleRate > 0) append(""" audioSamplingRate="${t.sampleRate}"""")
            append(">").segmentBase(t).append("</Representation>")
        }
        append("</AdaptationSet>")
    }
    append("</Period></MPD>")
}

private fun StringBuilder.segmentBase(t: Track) = apply {
    append("<BaseURL>${t.url.xml()}</BaseURL>")
    append("""<SegmentBase indexRange="${t.index.first}-${t.index.last}"><Initialization range="${t.init.first}-${t.init.last}"/></SegmentBase>""")
}

private fun String.xml() = replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
