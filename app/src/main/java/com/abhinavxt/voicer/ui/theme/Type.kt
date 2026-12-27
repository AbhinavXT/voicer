package com.abhinavxt.voicer.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.abhinavxt.voicer.R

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

internal val Type = Typography().run {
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
