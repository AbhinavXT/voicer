package com.abhinavxt.voicer

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.abhinavxt.voicer.ui.theme.Accent
import com.abhinavxt.voicer.ui.theme.AccentSwatches
import com.abhinavxt.voicer.ui.theme.AppTheme
import com.abhinavxt.voicer.ui.theme.BackgroundSwatches
import com.abhinavxt.voicer.ui.theme.Look
import com.abhinavxt.voicer.ui.theme.READABLE
import com.abhinavxt.voicer.ui.theme.TextSwatches
import com.abhinavxt.voicer.ui.theme.ThemeMode
import com.abhinavxt.voicer.ui.theme.contrast
import com.abhinavxt.voicer.ui.theme.schemeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    private fun unreadable(look: Look, dark: Boolean): List<String> {
        val c: ColorScheme = schemeFor(look, dark)
        val surfaces = mapOf(
            "background" to c.background, "low" to c.surfaceContainerLow, "container" to c.surfaceContainer,
            "high" to c.surfaceContainerHigh, "highest" to c.surfaceContainerHighest,
        )
        val pairs = surfaces.flatMap { (name, on) ->
            listOf(
                Triple("text on $name", c.onSurface, on), Triple("quiet on $name", c.onSurfaceVariant, on),
                Triple("primary on $name", c.primary, on),
            )
        } + listOf(
            Triple("button", c.onPrimary, c.primary), Triple("tonal", c.onSecondaryContainer, c.secondaryContainer),
            Triple("primary container", c.onPrimaryContainer, c.primaryContainer),
            Triple("quiet on tonal", c.onSurfaceVariant, c.secondaryContainer),
            Triple("danger", c.error, c.surfaceContainerLow),
        )
        return pairs.filter { (_, a, b) -> contrast(a, b) < READABLE }
            .map { (what, a, b) -> "${look.theme} ${look.accent} dark=$dark $what: ${contrast(a, b)}" }
    }

    @Test
    fun `text can be read in every theme and accent`() {
        val bad = AppTheme.entries.filter { it.isDark != null }.flatMap { unreadable(Look(it), it.isDark!!) } +
            listOf(true, false).flatMap { dark ->
                Accent.entries.flatMap { unreadable(Look(accent = it), dark) } +
                    AccentSwatches.flatMap { unreadable(Look(accent = Accent.CUSTOM, seed = it), dark) }
            }
        assertEquals(bad.joinToString("\n"), 0, bad.size)
    }

    @Test
    fun `text can be read whatever colours are picked`() {
        val bad = BackgroundSwatches.flatMap { background ->
            AccentSwatches.flatMap { seed ->
                val look = Look(AppTheme.CUSTOM, seed = seed, background = background)
                unreadable(look, look.isDark(false))
            } + TextSwatches.flatMap { text ->
                val look = Look(AppTheme.CUSTOM, background = background, text = text)
                unreadable(look, look.isDark(false))
            }
        }
        assertEquals(bad.take(20).joinToString("\n"), 0, bad.size)
    }

    @Test
    fun `only the default theme goes by the phone, and only if asked to`() {
        assertTrue(Look().isDark(true) && !Look().isDark(false))
        assertFalse(Look(mode = ThemeMode.LIGHT).isDark(true))
        assertTrue(Look(AppTheme.NORD, ThemeMode.LIGHT).isDark(false))
        assertFalse(Look(AppTheme.CUSTOM, background = Color.White).isDark(true))
        assertFalse(Look(AppTheme.NORD).followsSystem)
    }
}
