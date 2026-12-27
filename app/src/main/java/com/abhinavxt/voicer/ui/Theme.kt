package com.abhinavxt.voicer.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.abhinavxt.voicer.R

/**
 * The marks the reader leaves on a page (assets/reader/reader.css). In the app they stand for the voice:
 * whatever starts, shows or steers reading aloud has these colours, and nothing else does.
 */
object Marker {
    val Sentence = Color(0xFFFFE08A)
    val Word = Color(0xFFFF9F43)
    val Ink = Color(0xFF1A1A1A)
}

private val Light = lightColorScheme(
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

private val Dark = darkColorScheme(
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

/** Atkinson Hyperlegible Next, drawn for low-vision readers. Scripts it lacks use the phone's own font. */
@OptIn(ExperimentalTextApi::class)
private val Atkinson = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
        Font(
            R.font.atkinson_hyperlegible_next, it,
            variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)),
        )
    }
)

private val Type = Typography().run {
    fun TextStyle.own(weight: FontWeight? = null) =
        copy(fontFamily = Atkinson, fontWeight = weight ?: fontWeight, letterSpacing = 0.sp)
    Typography(
        displaySmall = displaySmall.own(FontWeight.Bold).copy(lineHeight = 1.25.em, letterSpacing = (-0.01).em),
        headlineSmall = headlineSmall.own(FontWeight.Bold),
        titleLarge = titleLarge.own(FontWeight.Bold),
        titleMedium = titleMedium.own(FontWeight.SemiBold),
        titleSmall = titleSmall.own(FontWeight.SemiBold),
        bodyLarge = bodyLarge.own(),
        bodyMedium = bodyMedium.own(),
        bodySmall = bodySmall.own(),
        labelLarge = labelLarge.own(FontWeight.SemiBold),
        labelMedium = labelMedium.own(FontWeight.SemiBold),
        labelSmall = labelSmall.own(FontWeight.SemiBold),
    )
}

@Composable
fun VoicerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = Type,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(16.dp),
            extraLarge = RoundedCornerShape(24.dp),
        ),
        content = content,
    )
}
