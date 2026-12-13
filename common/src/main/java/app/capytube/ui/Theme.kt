package app.capytube.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** The one colour of the app: the tangerine on the capybara's head, softened until it never shouts. */
val Tangerine = Color(0xFFF2B27A)

/*
 * Warm neutrals and one quiet accent, the same by day and by night. How the Material names are
 * used here:
 *   background = window, surface = card, surfaceVariant = grey fill of fields and buttons,
 *   onSurfaceVariant = secondary text, outlineVariant = separators,
 *   primary = icons and lines in the accent, primaryContainer = a faint wash of it behind a button,
 *   onPrimaryContainer = the words on that, secondary = words in the accent elsewhere.
 */
private val Light = lightColorScheme(
    primary = Color(0xFFBF7135), onPrimary = Color.White,
    primaryContainer = Color(0xFFF5E1CF), onPrimaryContainer = Color(0xFF6B3A12), secondary = Color(0xFF96521C),
    background = Color(0xFFFAF7F4), onBackground = Color(0xFF1F1C1A),
    surface = Color(0xE6FFFFFF), onSurface = Color(0xFF1F1C1A),
    surfaceVariant = Color(0x12806A58), onSurfaceVariant = Color(0xFF6C655F),
    surfaceContainerHigh = Color(0xFFFFFEFD), surfaceContainerHighest = Color(0xFFE9E4DF),
    outlineVariant = Color(0x1A4A3A2C), error = Color(0xFFB3423A),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFE3A876), onPrimary = Color(0xFF2A1708),
    primaryContainer = Color(0xFF43321F), onPrimaryContainer = Color(0xFFF4D5B8), secondary = Color(0xFFE8B88D),
    background = Color(0xFF121110), onBackground = Color(0xFFF3F0ED),
    surface = Color(0xCC211F1D), onSurface = Color(0xFFF3F0ED),
    surfaceVariant = Color(0x269C8E82), onSurfaceVariant = Color(0xFFA39A93),
    surfaceContainerHigh = Color(0xFF292623), surfaceContainerHighest = Color(0xFF393531),
    outlineVariant = Color(0x2E9C8E82), error = Color(0xFFE58E84),
)

/** Large text is set tighter and heavier, small text slightly looser, as Apple does. */
private val Type = Typography(
    headlineLarge = TextStyle(fontSize = 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
    headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.25).sp),
    titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.15).sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, letterSpacing = (-0.2).sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, letterSpacing = (-0.1).sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.15).sp),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
)

/** Dark with a truly black page, for OLED screens: those pixels are simply off. */
private val Black = Dark.copy(background = Color.Black, surface = Color(0xCC161514), surfaceContainerHigh = Color(0xFF181716), surfaceContainerHighest = Color(0xFF262422))

@Composable
fun CapyTheme(glass: Boolean, pureBlack: Boolean = false, content: @Composable () -> Unit) =
    MaterialTheme(if (!isSystemInDarkTheme()) Light else if (pureBlack) Black else Dark, typography = Type) {
        CompositionLocalProvider(LocalGlassEnabled provides glass, content = content)
    }
