package com.abhinavxt.voicer.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun VoicerTheme(look: Look = Look(), content: @Composable () -> Unit) {
    val dark = look.isDark(isSystemInDarkTheme())
    val wallpaper = look.theme == AppTheme.DEFAULT && look.accent == Accent.DYNAMIC && Build.VERSION.SDK_INT >= 31
    val colors = if (wallpaper) {
        val context = LocalContext.current
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else remember(look, dark) { schemeFor(look, dark) }
    MaterialTheme(
        colorScheme = colors,
        typography = Type,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(16.dp),
            extraLarge = RoundedCornerShape(24.dp),
        ),
        content = content,
    )
}
