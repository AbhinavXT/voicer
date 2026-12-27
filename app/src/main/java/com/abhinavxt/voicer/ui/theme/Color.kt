package com.abhinavxt.voicer.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * The marks the reader leaves on a page (assets/reader/reader.css). In the app they stand for the voice:
 * whatever starts, shows or steers reading aloud has these colours, and nothing else does.
 */
object Marker {
    val Sentence = Color(0xFFFFE08A)
    val Word = Color(0xFFFF9F43)
    val Ink = Color(0xFF1A1A1A)
}

// Swatches for custom colours, as in NovelForge.

/** Around the hue wheel; a whole scheme is made from each. */
val AccentSwatches = longArrayOf(
    0xFFE53935, 0xFFC48B8B, 0xFFF4511E, 0xFFBF5B3F, 0xFFFF7043, 0xFF6D4C41,
    0xFFFFB300, 0xFFFDD835, 0xFF9E9D24, 0xFFC0CA33, 0xFF87A96B, 0xFF7CB342,
    0xFF2E7D32, 0xFF00C853, 0xFF00897B, 0xFF00ACC1, 0xFF039BE5, 0xFF1E88E5,
    0xFF5B84A8, 0xFF3949AB, 0xFF5E35B1, 0xFF9C8ACB, 0xFF6650A4, 0xFF8E24AA,
    0xFFC2189C, 0xFFD81B60, 0xFF880E4F, 0xFF546E7A, 0xFF37474F,
).map { Color(it) }

/** Papers and pale tints first, then dark ones. */
val BackgroundSwatches = longArrayOf(
    0xFFFFFFFF, 0xFFF5F0E8, 0xFFFBF0D9, 0xFFFDF6E3, 0xFFF0EAD6, 0xFFF2E2C9,
    0xFFEDE7D9, 0xFFE8EDF2, 0xFFDCE3EA, 0xFFE3EDCD, 0xFFC9D1C8, 0xFFEAE4F2,
    0xFFF7E6E3, 0xFF3A3A3A, 0xFF2B2B2B, 0xFF1E2127, 0xFF16181D, 0xFF101216,
    0xFF0B0D10, 0xFF000000, 0xFF0D1B2A, 0xFF1B2621, 0xFF241B2F, 0xFF2E3440,
).map { Color(it) }

/** Inks for light backgrounds first, then muted lights for dark ones. */
val TextSwatches = longArrayOf(
    0xFF000000, 0xFF2D2A26, 0xFF3B3630, 0xFF5F4B32, 0xFF37474F, 0xFF263238,
    0xFF1B4332, 0xFF1E3A5F, 0xFF4A2C2A, 0xFF3E2C41, 0xFFBFC7CF, 0xFFC5C1B8,
    0xFFD8D4CC, 0xFFE6E1D6, 0xFFECEFF1, 0xFFFFFFFF, 0xFFE8D5B0, 0xFFA8C5A0,
    0xFFA9BCD4, 0xFFC9ADA7,
).map { Color(it) }

internal val VoicerLight = lightColorScheme(
    primary = Color(0xFF4527A0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6DEFF),
    onPrimaryContainer = Color(0xFF1B0A57),
    secondary = Color(0xFF5D5673),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6DEFF),
    onSecondaryContainer = Color(0xFF1B0A57),
    background = Color(0xFFFCFAFF),
    onBackground = Color(0xFF1C1924),
    surface = Color(0xFFFCFAFF),
    onSurface = Color(0xFF1C1924),
    surfaceVariant = Color(0xFFEDE9F5),
    onSurfaceVariant = Color(0xFF5A5468),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F4FC),
    surfaceContainer = Color(0xFFF2EEF9),
    surfaceContainerHigh = Color(0xFFEDE9F5),
    surfaceContainerHighest = Color(0xFFE6E1F0),
    outline = Color(0xFF7D768C),
    outlineVariant = Color(0xFFD7D1E3),
)

internal val VoicerDark = darkColorScheme(
    primary = Color(0xFFCBBEFF),
    onPrimary = Color(0xFF2C1376),
    primaryContainer = Color(0xFF3F2C80),
    onPrimaryContainer = Color(0xFFE6DEFF),
    secondary = Color(0xFFC9C1DC),
    onSecondary = Color(0xFF312B42),
    secondaryContainer = Color(0xFF3A2F63),
    onSecondaryContainer = Color(0xFFE6DEFF),
    background = Color(0xFF13111A),
    onBackground = Color(0xFFE8E3F2),
    surface = Color(0xFF13111A),
    onSurface = Color(0xFFE8E3F2),
    surfaceVariant = Color(0xFF2A2635),
    onSurfaceVariant = Color(0xFFB9B2C9),
    surfaceContainerLowest = Color(0xFF0E0C14),
    surfaceContainerLow = Color(0xFF1A1723),
    surfaceContainer = Color(0xFF1F1B29),
    surfaceContainerHigh = Color(0xFF2A2635),
    surfaceContainerHighest = Color(0xFF353041),
    outline = Color(0xFF938BA5),
    outlineVariant = Color(0xFF433D52),
)
