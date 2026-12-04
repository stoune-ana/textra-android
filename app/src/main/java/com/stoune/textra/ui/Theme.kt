package com.stoune.textra.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.stoune.textra.R

val Inter = FontFamily(
    Font(R.font.inter_400, FontWeight.Normal),
    Font(R.font.inter_500, FontWeight.Medium),
    Font(R.font.inter_600, FontWeight.SemiBold),
    Font(R.font.inter_700, FontWeight.Bold),
)

/** Jaune « surligneur » : la couleur des mots sélectionnés. */
val Marker = Color(0xFFFFD84D)

private val Light = lightColorScheme(
    primary = Color(0xFF2F5BFF), onPrimary = Color.White,
    primaryContainer = Color(0xFFE3E9FF), onPrimaryContainer = Color(0xFF0B1E66),
    secondary = Color(0xFF16181D), onSecondary = Color.White,
    background = Color(0xFFF6F5F1), onBackground = Color(0xFF16181D),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF16181D),
    surfaceVariant = Color(0xFFEDECE6), onSurfaceVariant = Color(0xFF5B5E66),
    surfaceContainer = Color(0xFFF0EFEA), surfaceContainerHigh = Color(0xFFE9E8E2),
    outline = Color(0xFFD5D3CB), outlineVariant = Color(0xFFE4E2DB),
    error = Color(0xFFC62828),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8AA4FF), onPrimary = Color(0xFF071A5C),
    primaryContainer = Color(0xFF1F2E66), onPrimaryContainer = Color(0xFFDCE3FF),
    secondary = Color(0xFFF2F1EC), onSecondary = Color(0xFF16181D),
    background = Color(0xFF0E0F12), onBackground = Color(0xFFEDECE8),
    surface = Color(0xFF17191E), onSurface = Color(0xFFEDECE8),
    surfaceVariant = Color(0xFF22252B), onSurfaceVariant = Color(0xFFA3A6AE),
    surfaceContainer = Color(0xFF1B1D22), surfaceContainerHigh = Color(0xFF24272D),
    outline = Color(0xFF34373E), outlineVariant = Color(0xFF2A2D33),
    error = Color(0xFFFF8A80),
)

private fun t(size: Int, w: FontWeight, line: Int, track: Double = 0.0) =
    TextStyle(fontFamily = Inter, fontWeight = w, fontSize = size.sp, lineHeight = line.sp, letterSpacing = track.sp)

private val Type = Typography(
    displaySmall = t(34, FontWeight.Bold, 40, -0.8),
    headlineSmall = t(24, FontWeight.SemiBold, 30, -0.4),
    titleLarge = t(20, FontWeight.SemiBold, 26, -0.2),
    titleMedium = t(16, FontWeight.SemiBold, 22),
    titleSmall = t(14, FontWeight.SemiBold, 20),
    bodyLarge = t(16, FontWeight.Normal, 24),
    bodyMedium = t(14, FontWeight.Normal, 20),
    bodySmall = t(12, FontWeight.Normal, 16),
    labelLarge = t(14, FontWeight.Medium, 20, 0.1),
    labelMedium = t(12, FontWeight.Medium, 16, 0.2),
    labelSmall = t(11, FontWeight.Medium, 14, 0.4),
)

@Composable
fun TextraTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)
}
