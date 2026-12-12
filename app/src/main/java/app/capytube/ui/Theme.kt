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

/*
 * The neutral greys of macOS, so that the only strong colours on screen come from the videos.
 * How the Material names are used here:
 *   background = window, surface = card, surfaceVariant = grey fill of fields and buttons,
 *   onSurfaceVariant = secondary text, outlineVariant = separators, primary = accent.
 */
private val Light = lightColorScheme(
    primary = Color(0xFF0071E3), onPrimary = Color.White,
    background = Color(0xFFF5F5F7), onBackground = Color(0xFF1D1D1F),
    surface = Color.White, onSurface = Color(0xFF1D1D1F),
    surfaceVariant = Color(0x14767680), onSurfaceVariant = Color(0xFF6A6A70),
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE9E9EC),
    outlineVariant = Color(0x1F3C3C43), error = Color(0xFFD70015),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF0A84FF), onPrimary = Color.White,
    background = Color(0xFF131315), onBackground = Color(0xFFF5F5F7),
    surface = Color(0xFF202023), onSurface = Color(0xFFF5F5F7),
    surfaceVariant = Color(0x2E8E8E99), onSurfaceVariant = Color(0xFF9F9FA6),
    surfaceContainerHigh = Color(0xFF2A2A2E), surfaceContainerHighest = Color(0xFF38383D),
    outlineVariant = Color(0x3D8E8E99), error = Color(0xFFFF6961),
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

@Composable
fun CapyTheme(glass: Boolean, content: @Composable () -> Unit) =
    MaterialTheme(if (isSystemInDarkTheme()) Dark else Light, typography = Type) {
        CompositionLocalProvider(LocalGlassEnabled provides glass, content = content)
    }
