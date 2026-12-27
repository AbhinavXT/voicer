package com.abhinavxt.voicer.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance

/** All of [look]'s colours but those of the wallpaper, which only a phone can tell. */
fun schemeFor(look: Look, dark: Boolean): ColorScheme = when (look.theme) {
    AppTheme.DEFAULT -> when (look.accent) {
        Accent.DYNAMIC, Accent.PURPLE -> if (dark) VoicerDark else VoicerLight
        Accent.CUSTOM -> accentScheme(look.seed.toHsl(), null, dark)
        else -> (if (dark) look.accent.dark else look.accent.light)!!.let { accentScheme(it.primary.toHsl(), it, dark) }
    }
    AppTheme.CUSTOM -> paletteScheme(customPalette(look), dark)
    else -> paletteScheme(paletteFor(look.theme), dark)
}

/** The background and text of a theme, to show it by. Null for DEFAULT, which looks like whatever is on. */
fun previewOf(theme: AppTheme, look: Look): Pair<Color, Color>? = when (theme) {
    AppTheme.DEFAULT -> null
    AppTheme.CUSTOM -> customPalette(look).let { it.bg to it.text }
    else -> paletteFor(theme).let { it.bg to it.text }
}

private class Palette(
    val bg: Color,
    val surface: Color,
    val text: Color,
    val secondaryText: Color,
    val primary: Color,
    val secondary: Color,
)

private fun paletteFor(theme: AppTheme): Palette = when (theme) {
    AppTheme.PAPER -> Palette(
        bg = Color(0xFFF5F0E8), surface = Color(0xFFFCF9F3),
        text = Color(0xFF2D2A26), secondaryText = Color(0xFF5C5347),
        primary = Color(0xFF8B5E3C), secondary = Color(0xFF6B5D4B),
    )
    AppTheme.SEPIA -> Palette(
        bg = Color(0xFFFBF0D9), surface = Color(0xFFFFF8E7),
        text = Color(0xFF5F4B32), secondaryText = Color(0xFF8B7355),
        primary = Color(0xFF8B5E34), secondary = Color(0xFF8B7355),
    )
    AppTheme.SOLARIZED_LIGHT -> Palette(
        bg = Color(0xFFFDF6E3), surface = Color(0xFFEEE8D5),
        text = Color(0xFF657B83), secondaryText = Color(0xFF93A1A1),
        primary = Color(0xFF268BD2), secondary = Color(0xFF2AA198),
    )
    AppTheme.EINK -> Palette(
        bg = Color.White, surface = Color.White,
        text = Color.Black, secondaryText = Color(0xFF333333),
        primary = Color.Black, secondary = Color(0xFF333333),
    )
    AppTheme.DARK -> Palette(
        bg = Color(0xFF1A1A1A), surface = Color(0xFF242424),
        text = Color(0xFFD4D0C8), secondaryText = Color(0xFF808080),
        primary = Color(0xFFD0BCFF), secondary = Color(0xFFCCC2DC),
    )
    AppTheme.AMOLED -> Palette(
        bg = Color(0xFF000000), surface = Color(0xFF0D0D0D),
        text = Color(0xFFC8C8C8), secondaryText = Color(0xFF666666),
        primary = Color(0xFF80CBC4), secondary = Color(0xFF90A4AE),
    )
    AppTheme.NORD -> Palette(
        bg = Color(0xFF2E3440), surface = Color(0xFF3B4252),
        text = Color(0xFFD8DEE9), secondaryText = Color(0xFF7B88A1),
        primary = Color(0xFF88C0D0), secondary = Color(0xFF81A1C1),
    )
    AppTheme.DRACULA -> Palette(
        bg = Color(0xFF282A36), surface = Color(0xFF343746),
        text = Color(0xFFF8F8F2), secondaryText = Color(0xFF6272A4),
        primary = Color(0xFFBD93F9), secondary = Color(0xFFFF79C6),
    )
    AppTheme.GRUVBOX -> Palette(
        bg = Color(0xFF282828), surface = Color(0xFF3C3836),
        text = Color(0xFFEBDBB2), secondaryText = Color(0xFF928374),
        primary = Color(0xFFFABD2F), secondary = Color(0xFFFE8019),
    )
    AppTheme.CATPPUCCIN -> Palette(
        bg = Color(0xFF1E1E2E), surface = Color(0xFF313244),
        text = Color(0xFFCDD6F4), secondaryText = Color(0xFF7F849C),
        primary = Color(0xFFCBA6F7), secondary = Color(0xFFF5C2E7),
    )
    AppTheme.NAVY -> Palette(
        bg = Color(0xFF0D1B2A), surface = Color(0xFF16283C),
        text = Color(0xFFB0C4DE), secondaryText = Color(0xFF6A8299),
        primary = Color(0xFF64B5F6), secondary = Color(0xFF6A8299),
    )
    AppTheme.GREY -> Palette(
        bg = Color(0xFF303030), surface = Color(0xFF3B3B3B),
        text = Color(0xFFC0BCB4), secondaryText = Color(0xFF8A8580),
        primary = Color(0xFFBCAAA4), secondary = Color(0xFF8A8580),
    )
    AppTheme.DEFAULT, AppTheme.CUSTOM -> error("$theme has no palette of its own")
}

private fun customPalette(look: Look): Palette {
    val bg = look.background
    val dark = bg.luminance() < 0.5f
    val text = look.text ?: if (dark) Color(0xFFE3E0DA) else Color(0xFF24211D)
    val accent = look.seed.toHsl()
    return Palette(
        bg = bg,
        surface = lift(bg, if (dark) 0.05f else -0.03f),
        text = text,
        secondaryText = text.copy(alpha = 0.65f).compositeOver(bg),
        primary = tone(accent, maxOf(accent[1], 0.25f), if (dark) 0.75f else 0.40f),
        secondary = text.copy(alpha = 0.8f).compositeOver(bg),
    )
}

/**
 * Text and accents are moved as far from the background as it takes to read them: some palettes were made for large
 * text, and people pick what they like.
 */
private fun paletteScheme(p: Palette, dark: Boolean): ColorScheme {
    val away = if (dark) 1f else -1f
    val highest = lift(p.surface, away * if (dark) 0.06f else 0.04f)
    val hardest = listOf(p.bg, p.surface, highest, lift(p.surface, away * 0.06f))
    val text = readable(p.text, hardest, dark)
    val quiet = readable(p.secondaryText, hardest, dark)
    val primary = readable(p.primary, hardest, dark)
    val hsl = p.primary.toHsl()
    // Greys have no hue to give.
    val saturation = if (hsl[1] < 0.02f) 0f else maxOf(hsl[1], 0.25f)
    val onContainer = tone(hsl, saturation, if (dark) 0.90f else 0.12f)
    // Here the text keeps its tone: beside a bright yellow or green even white is faint, so that gives way.
    val container = readable(tone(hsl, saturation, if (dark) 0.30f else 0.88f), listOf(onContainer), !dark)
    val plain = if (dark) darkColorScheme() else lightColorScheme()
    return plain.copy(
        error = readable(plain.error, hardest, dark),
        primary = primary,
        onPrimary = if (dark) p.bg else Color.White,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        secondary = p.secondary,
        onSecondary = if (dark) p.bg else Color.White,
        secondaryContainer = lift(p.surface, away * 0.06f),
        onSecondaryContainer = text,
        tertiary = p.secondary,
        background = p.bg,
        onBackground = text,
        surface = p.bg,
        onSurface = text,
        surfaceVariant = lift(p.surface, away * 0.04f),
        onSurfaceVariant = quiet,
        surfaceTint = primary,
        outline = quiet,
        outlineVariant = lift(p.surface, away * 0.08f),
        surfaceContainerLowest = if (dark) p.bg else lift(p.bg, 0.02f),
        surfaceContainerLow = lift(p.bg, if (dark) 0.02f else 0.01f),
        surfaceContainer = p.surface,
        surfaceContainerHigh = lift(p.surface, if (dark) 0.03f else -0.02f),
        surfaceContainerHighest = highest,
    )
}

/** The default theme in another colour. Backgrounds take a breath of the hue, where Material's own are violet. */
private fun accentScheme(hsl: FloatArray, tones: Tones?, dark: Boolean): ColorScheme {
    val s = maxOf(hsl[1], 0.25f)
    val soft = s * 0.45f
    val tint = 0.10f
    fun surface(lightness: Float) = tone(hsl, tint, lightness)
    val highest = surface(if (dark) 0.21f else 0.90f)
    val primary = tones?.primary ?: tone(hsl, s, if (dark) 0.80f else 0.40f)
    val secondary = tones?.secondary ?: tone(hsl, soft, if (dark) 0.78f else 0.38f)
    val tertiary = tones?.tertiary ?: tone(floatArrayOf((hsl[0] + 60f) % 360f, 0f, 0f), s, if (dark) 0.80f else 0.40f)
    val onContainer = tone(hsl, s, if (dark) 0.92f else 0.12f)
    val container = readable(tone(hsl, s, if (dark) 0.28f else 0.90f), listOf(onContainer), !dark)
    val softContainer = tone(hsl, soft, if (dark) 0.26f else 0.88f)
    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = readable(primary, listOf(highest), dark),
        onPrimary = if (dark) tone(hsl, s, 0.15f) else Color.White,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        secondary = secondary,
        onSecondary = if (dark) tone(hsl, soft, 0.15f) else Color.White,
        secondaryContainer = softContainer,
        onSecondaryContainer = tone(hsl, soft, if (dark) 0.92f else 0.12f),
        tertiary = tertiary,
        background = surface(if (dark) 0.08f else 0.985f),
        onBackground = surface(if (dark) 0.92f else 0.11f),
        surface = surface(if (dark) 0.08f else 0.985f),
        onSurface = surface(if (dark) 0.92f else 0.11f),
        surfaceVariant = surface(if (dark) 0.17f else 0.93f),
        onSurfaceVariant = readable(surface(if (dark) 0.75f else 0.34f), listOf(highest, softContainer), dark),
        surfaceTint = primary,
        outline = surface(if (dark) 0.58f else 0.48f),
        outlineVariant = surface(if (dark) 0.28f else 0.84f),
        surfaceContainerLowest = surface(if (dark) 0.06f else 1f),
        surfaceContainerLow = surface(if (dark) 0.11f else 0.97f),
        surfaceContainer = surface(if (dark) 0.13f else 0.95f),
        surfaceContainerHigh = surface(if (dark) 0.17f else 0.93f),
        surfaceContainerHighest = highest,
    )
}

/** What the accessibility guidelines ask of small text. */
internal const val READABLE = 4.5f

internal fun contrast(a: Color, b: Color): Float {
    val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
    return (high + 0.05f) / (low + 0.05f)
}

/** [color], made lighter or darker, whichever sets it off in a [dark] or light theme, until it can be read. */
private fun readable(color: Color, on: List<Color>, dark: Boolean): Color {
    var now = color
    repeat(50) {
        if (on.all { contrast(now, it) >= READABLE }) return now
        now = lift(now, if (dark) 0.02f else -0.02f)
    }
    return if (dark) Color.White else Color.Black
}

private fun Color.toHsl(): FloatArray {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val l = (max + min) / 2f
    if (max == min) return floatArrayOf(0f, 0f, l)
    val d = max - min
    val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
    val h = when (max) {
        red -> ((green - blue) / d + (if (green < blue) 6f else 0f)) * 60f
        green -> ((blue - red) / d + 2f) * 60f
        else -> ((red - green) / d + 4f) * 60f
    }
    return floatArrayOf(h % 360f, s, l)
}

private fun tone(hsl: FloatArray, saturation: Float, lightness: Float) =
    Color.hsl(hsl[0], saturation.coerceIn(0f, 1f), lightness.coerceIn(0f, 1f))

private fun lift(color: Color, by: Float): Color = color.toHsl().let { tone(it, it[1], it[2] + by) }
