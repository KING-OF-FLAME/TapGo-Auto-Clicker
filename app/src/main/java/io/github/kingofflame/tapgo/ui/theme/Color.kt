@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** TapGo brand palette. "Flame" is the signature accent; neutrals are warm ink tones. */
object BrandColors {
    val Flame = Color(0xFFFF5A36)
    val Ember = Color(0xFFFF8A3D)
    val Spark = Color(0xFFFFC857)
    val Lagoon = Color(0xFF2EC4B6)
    val Violet = Color(0xFF7C5CFF)
    val Ink = Color(0xFF14121A)
    val Ink2 = Color(0xFF1E1B25)
    val Paper = Color(0xFFFBF7F4)
    val Danger = Color(0xFFE5484D)
    val Success = Color(0xFF2FA36B)
}

val LightColors = lightColorScheme(
    primary = Color(0xFFD9401E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBD1),
    onPrimaryContainer = Color(0xFF3B0900),
    secondary = Color(0xFF00897B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC9F2EC),
    onSecondaryContainer = Color(0xFF00201C),
    tertiary = Color(0xFF6346E0),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE6DEFF),
    onTertiaryContainer = Color(0xFF1C0062),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = BrandColors.Paper,
    onBackground = Color(0xFF1F1A18),
    surface = BrandColors.Paper,
    onSurface = Color(0xFF1F1A18),
    surfaceVariant = Color(0xFFF3E9E4),
    onSurfaceVariant = Color(0xFF53443F),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFF8F5),
    surfaceContainer = Color(0xFFF8EFEB),
    surfaceContainerHigh = Color(0xFFF2E8E3),
    surfaceContainerHighest = Color(0xFFECE2DD),
    outline = Color(0xFF85736E),
    outlineVariant = Color(0xFFD8C2BB),
    inverseSurface = BrandColors.Ink,
    inverseOnSurface = Color(0xFFF7EFEC),
    inversePrimary = Color(0xFFFFB4A1),
)

val DarkColors = darkColorScheme(
    primary = Color(0xFFFF8A6B),
    onPrimary = Color(0xFF5F1500),
    primaryContainer = Color(0xFF862200),
    onPrimaryContainer = Color(0xFFFFDBD1),
    secondary = Color(0xFF5FDBC9),
    onSecondary = Color(0xFF003731),
    secondaryContainer = Color(0xFF005048),
    onSecondaryContainer = Color(0xFFC9F2EC),
    tertiary = Color(0xFFCABEFF),
    onTertiary = Color(0xFF32009A),
    tertiaryContainer = Color(0xFF4A2BC7),
    onTertiaryContainer = Color(0xFFE6DEFF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0F0E13),
    onBackground = Color(0xFFEDE6E3),
    surface = Color(0xFF0F0E13),
    onSurface = Color(0xFFEDE6E3),
    surfaceVariant = Color(0xFF2A2630),
    onSurfaceVariant = Color(0xFFCFC4CC),
    surfaceContainerLowest = Color(0xFF0A090D),
    surfaceContainerLow = Color(0xFF16141B),
    surfaceContainer = Color(0xFF1B1920),
    surfaceContainerHigh = Color(0xFF25222B),
    surfaceContainerHighest = Color(0xFF302D36),
    outline = Color(0xFF958E99),
    outlineVariant = Color(0xFF45404B),
    inverseSurface = Color(0xFFEDE6E3),
    inverseOnSurface = Color(0xFF1F1A18),
    inversePrimary = Color(0xFFD9401E),
)
