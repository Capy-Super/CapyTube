package app.capytube.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * One family of icons: thin round lines, solid only for things that play and for the chosen tab.
 * Shapes are from Lucide (ISC licence, see NOTICE), except the solid tabs, which are ours.
 */
object Icons {
    private const val HOUSE = "M3 10a2 2 0 0 1 .709-1.528l7-6a2 2 0 0 1 2.582 0l7 6A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"
    private const val BELL = "M3.262 15.326A1 1 0 0 0 4 17h16a1 1 0 0 0 .74-1.673C19.41 13.956 18 12.499 18 8A6 6 0 0 0 6 8c0 4.499-1.411 5.956-2.738 7.326"
    private const val STACK = "M5 10h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2z"

    val Home by line("M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8", HOUSE)
    val HomeSolid by icon { solid("$HOUSE M9.6 21v-7a1 1 0 0 1 1-1h2.8a1 1 0 0 1 1 1v7z") }
    val Library by line("M7 2h10", "M5 6h14", STACK)
    val LibrarySolid by icon { stroke("M7 2h10"); stroke("M5 6h14"); solid("$STACK M10.4 13.4v5.2l4.4-2.6z") }

    val Search by line("m21 21-4.34-4.34", "M19 11a8 8 0 1 1-16 0a8 8 0 1 1 16 0z")
    val Close by line("M18 6 6 18", "m6 6 12 12")
    val Previous by line("m15 18-6-6 6-6")
    val Next by line("m9 18 6-6-6-6")
    val Down by line("m6 9 6 6 6-6")
    val Check by line("M20 6 9 17l-5-5")
    val Tune by line("M21 5H14", "M10 5H3", "M21 12H12", "M8 12H3", "M21 19H16", "M12 19H3", "M14 3v4", "M8 10v4", "M16 17v4")
    val Fullscreen by line("M15 3h6v6", "m21 3-7 7", "m3 21 7-7", "M9 21H3v-6")
    val FullscreenExit by line("m14 10 7-7", "M20 10h-6V4", "m3 21 7-7", "M4 14h6v6")
    val Share by line("M12 2v13", "m16 6-4-4-4 4", "M4 12v8a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-8")
    val Like by line(
        "M15 5.88 14 10h5.83a2 2 0 0 1 1.92 2.56l-2.33 8A2 2 0 0 1 17.5 22H4a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2h2.76a2 2 0 0 0 1.79-1.11L12 2a3.13 3.13 0 0 1 3 3.88Z",
        "M7 10v12",
    )
    val Delete by line("M10 11v6", "M14 11v6", "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6", "M3 6h18", "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2")
    val Captions by line("M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z", "M7 15h4", "M15 15h2", "M7 11h2", "M13 11h4")
    val Speed by line("m12 14 4-4", "M3.34 19a10 10 0 1 1 17.32 0")
    val Sound by line("M2 10v3", "M6 6v11", "M10 3v18", "M14 8v7", "M18 5v13", "M22 10v3")
    val Replay by line("M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8", "M3 3v5h5")
    val Forward by line("M21 12a9 9 0 1 1-9-9c2.52 0 4.93 1 6.74 2.74L21 8", "M21 3v5h-5")

    val LikeSolid by icon {
        solid("M15 5.88 14 10h5.83a2 2 0 0 1 1.92 2.56l-2.33 8A2 2 0 0 1 17.5 22H8V11.5L12 2a3.13 3.13 0 0 1 3 3.88Z")
        solid("M6 22H4a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2h2z")
    }
    val Dislike by line(
        "M9 18.12 10 14H4.17a2 2 0 0 1-1.92-2.56l2.33-8A2 2 0 0 1 6.5 2H20a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-2.76a2 2 0 0 0-1.79 1.11L12 22a3.13 3.13 0 0 1-3-3.88Z",
        "M17 14V2",
    )
    val DislikeSolid by icon {
        solid("M9 18.12 10 14H4.17a2 2 0 0 1-1.92-2.56l2.33-8A2 2 0 0 1 6.5 2H16V12.5L12 22a3.13 3.13 0 0 1-3-3.88Z")
        solid("M18 2h2a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-2z")
    }
    // The solid set for Shorts, where icons stand on moving pictures without a background.
    val CommentSolid by icon {
        solid(
            "M6 2.5h12A4.5 4.5 0 0 1 22.500 7v7A4.5 4.5 0 0 1 18 18.5h-5.200l-4.700 3.500A1 1 0 0 1 6.500 21.200V18.500H6A4.500 4.500 0 0 1 1.500 14V7A4.500 4.500 0 0 1 6 2.5z " +
                "M6.200 10.500a1.400 1.400 0 1 0 2.800 0a1.400 1.400 0 1 0-2.800 0z M10.600 10.500a1.400 1.400 0 1 0 2.800 0a1.400 1.400 0 1 0-2.800 0z M15 10.500a1.400 1.400 0 1 0 2.800 0a1.400 1.400 0 1 0-2.800 0z",
        )
    }
    val ShareSolid by icon { solid("M13.200 4.300c0-1.100 1.300-1.700 2.200-.9l7.100 6.500a1.700 1.700 0 0 1 0 2.500l-7.100 6.500c-.9.800-2.200.2-2.200-1v-3.300c-4.700 0-8 1.300-10.200 4.500-.5.700-1.600.4-1.500-.5C2 12.500 6 8.300 13.200 7.800z") }
    val SaveSolid by icon { solid("M7 2h10a3 3 0 0 1 3 3v15.300a1.400 1.400 0 0 1-2.200 1.100L12 17.300l-5.800 4.100A1.400 1.400 0 0 1 4 20.300V5a3 3 0 0 1 3-3z") }
    private const val PHONE = "M8 2h8a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z"
    val Shorts by line(PHONE, "M10.5 9.2v5.6l4-2.8z")
    val ShortsSolid by icon { solid("$PHONE M10.3 8.8v6.4l4.8-3.2z") }
    val Following by line("M10.3 21a2 2 0 0 0 3.4 0", BELL)
    val FollowingSolid by icon { stroke("M10.3 21a2 2 0 0 0 3.4 0"); solid(BELL); stroke(BELL) }
    val Bell get() = Following
    val Clock by line("M12 6v6l4 2", "M22 12a10 10 0 1 1-20 0a10 10 0 1 1 20 0z")
    val History by line("M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8", "M3 3v5h5", "M12 7v5l4 2")
    val Download by line("M12 15V3", "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4", "m7 10 5 5 5-5")
    val Queue by line("M3 5h11", "M3 12h11", "M3 19h11", "M18 12h3", "M18 5h3", "M18 19h3")
    val PlayNext by line("M3 5h18", "M3 12h9", "M3 19h9", "M16 12.5v6.5l5-3.25z")
    val Block by line("M4.93 4.93 19.07 19.07", "M22 12a10 10 0 1 1-20 0a10 10 0 1 1 20 0z")
    val Comment by line("M22 17a2 2 0 0 1-2 2H6.83a2 2 0 0 0-1.42.59l-2.2 2.2A.71.71 0 0 1 2 21.29V5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2z")
    val Moon by line("M20.99 12.49a9 9 0 1 1-9.48-9.48c.4-.02.62.46.4.8a6 6 0 0 0 8.27 8.27c.34-.21.82 0 .8.41z")
    val Loop by line("m17 2 4 4-4 4", "M3 11v-1a4 4 0 0 1 4-4h14", "m7 22-4-4 4-4", "M21 13v1a4 4 0 0 1-4 4H3")
    val Headphones by line("M3 14h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a9 9 0 0 1 18 0v7a2 2 0 0 1-2 2h-1a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2h3")
    val Camera by line(
        "M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3z", "M15 13a3 3 0 1 1-6 0a3 3 0 1 1 6 0z",
    )
    val Translate by line("m5 8 6 6", "m4 14 6-6 2-3", "M2 5h12", "M7 2h1", "m22 22-5-10-5 10", "M14 18h6")
    val Settings by line(
        "M20 7h-9", "M14 17H5", "M20 17a3 3 0 1 1-6 0a3 3 0 1 1 6 0z", "M10 7a3 3 0 1 1-6 0a3 3 0 1 1 6 0z",
    )
    val Person by line("M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2", "M16 7a4 4 0 1 1-8 0a4 4 0 1 1 8 0z")
    val Globe by line("M22 12a10 10 0 1 1-20 0a10 10 0 1 1 20 0z", "M12 2a14.5 14.5 0 0 0 0 20 14.5 14.5 0 0 0 0-20", "M2 12h20")
    val Pin by line("M19 21l-7-4-7 4V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2z")
    val Refresh by line("M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8", "M21 3v5h-5", "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16", "M8 16H3v5")
    val Code by line("m16 18 6-6-6-6", "m8 6-6 6 6 6")
    val Send by line("m5 12 7-7 7 7", "M12 19V5")

    val Play by icon { solid("M5 5a2 2 0 0 1 3.008-1.728l11.997 6.998a2 2 0 0 1 .003 3.458l-12 7A2 2 0 0 1 5 19z") }
    val Pause by icon {
        solid("M7 3.5h1.5a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-13a2 2 0 0 1 2-2z")
        solid("M15.5 3.5H17a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2h-1.5a2 2 0 0 1-2-2v-13a2 2 0 0 1 2-2z")
    }
    val Skip by icon {
        solid("M12 6a2 2 0 0 1 3.414-1.414l6 6a2 2 0 0 1 0 2.828l-6 6A2 2 0 0 1 12 18z")
        solid("M2 6a2 2 0 0 1 3.414-1.414l6 6a2 2 0 0 1 0 2.828l-6 6A2 2 0 0 1 2 18z")
    }
    val SkipBack by icon {
        solid("M12 6a2 2 0 0 0-3.414-1.414l-6 6a2 2 0 0 0 0 2.828l6 6A2 2 0 0 0 12 18z")
        solid("M22 6a2 2 0 0 0-3.414-1.414l-6 6a2 2 0 0 0 0 2.828l6 6A2 2 0 0 0 22 18z")
    }
    val Sun by line(
        "M16 12a4 4 0 1 1-8 0a4 4 0 1 1 8 0z", "M12 2v2", "M12 20v2", "m4.93 4.93 1.41 1.41", "m17.66 17.66 1.41 1.41", "M2 12h2", "M20 12h2",
        "m6.34 17.66-1.41 1.41", "m19.07 4.93-1.41 1.41",
    )
    private const val SPEAKER =
        "M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z"
    val Volume by line(SPEAKER, "M16 9a5 5 0 0 1 0 6", "M19.364 18.364a9 9 0 0 0 0-12.728")
    val Muted by line(SPEAKER, "m22 9-6 6", "m16 9 6 6")
    val Mic by line("M12 19v3", "M19 10v2a7 7 0 0 1-14 0v-2", "M12 2a3 3 0 0 1 3 3v7a3 3 0 0 1-6 0V5a3 3 0 0 1 3-3z")
    val Shuffle by line("m18 14 4 4-4 4", "m18 2 4 4-4 4", "M2 18h1.973a4 4 0 0 0 3.300-1.700l5.454-8.600a4 4 0 0 1 3.300-1.700H22", "M2 6h1.972a4 4 0 0 1 3.600 2.200", "M22 18h-6.041a4 4 0 0 1-3.300-1.800l-.359-.450")
    val PlaylistAdd by line("M16 5H3", "M11 12H3", "M16 19H3", "M18 9v6", "M21 12h-6")
    val Ghost by line("M9 10h.01", "M15 10h.01", "M12 2a8 8 0 0 0-8 8v12l3-3 2.500 2.500L12 19l2.500 2.500L17 19l3 3V10a8 8 0 0 0-8-8z")
    val Lock by line("M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2z", "M7 11V7a5 5 0 0 1 10 0v4")
    val Unlock by line("M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2z", "M7 11V7a5 5 0 0 1 9.900-1")
    val Fill by line("M4 5h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z", "m9 9.500-2.500 2.500L9 14.500", "m15 9.500 2.500 2.500-2.500 2.500")
    val Tv by line("M4 4h16a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z", "M8 21h8")
    val SaveToPhone by line("M7 2h10a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z", "M12 7v7", "m9 11.500 3 3 3-3", "M10 18h4")
    val List by line("M3 5h.01", "M3 12h.01", "M3 19h.01", "M8 5h13", "M8 12h13", "M8 19h13")
    val Drop by icon { solid("M12 22a7 7 0 0 0 7-7c0-2-1-3.9-3-5.5s-3.5-4-4-6.5c-.5 2.5-2 4.9-4 6.5C6 11.1 5 13 5 15a7 7 0 0 0 7 7z") }

    private val ink = SolidColor(Color.White)

    private fun line(vararg paths: String) = icon { paths.forEach { stroke(it) } }

    private fun icon(draw: ImageVector.Builder.() -> Unit) = lazy {
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply(draw).build()
    }

    private fun ImageVector.Builder.stroke(path: String, width: Float = 1.9f) =
        addPath(addPathNodes(path), stroke = ink, strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)

    private fun ImageVector.Builder.solid(path: String) = addPath(addPathNodes(path), PathFillType.EvenOdd, fill = ink)
}
