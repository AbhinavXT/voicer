package com.abhinavxt.voicer.ui.theme

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

/*
 * The themes are NovelForge's (data/ThemePreferences.kt there): the same choices, names and colours. All enum names
 * here are saved, so they must not change.
 */

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/**
 * DEFAULT goes by [ThemeMode] and [Accent], and CUSTOM by the colours the user picks; [isDark] is null for both.
 * The others are complete palettes, which neither applies to.
 */
enum class AppTheme(val label: String, val isDark: Boolean?) {
    DEFAULT("Default", null),

    PAPER("Paper", false),
    SEPIA("Sepia", false),
    SOLARIZED_LIGHT("Solarized", false),
    EINK("E-ink", false),

    DARK("Dark", true),
    AMOLED("AMOLED", true),
    NORD("Nord", true),
    DRACULA("Dracula", true),
    GRUVBOX("Gruvbox", true),
    CATPPUCCIN("Catppuccin", true),
    NAVY("Navy", true),
    GREY("Grey", true),

    CUSTOM("Custom", null),
}

class Tones(primary: Long, secondary: Long, tertiary: Long) {
    val primary = Color(primary)
    val secondary = Color(secondary)
    val tertiary = Color(tertiary)
}

enum class Accent(val label: String, val light: Tones? = null, val dark: Tones? = null) {
    /** From the phone's wallpaper, on Android 12 and later. */
    DYNAMIC("Dynamic"),
    /** Voicer's own colours. */
    PURPLE("Purple"),
    BLUE("Blue", Tones(0xFF3565B0, 0xFF555F71, 0xFF006494), Tones(0xFFAEC6FF, 0xFFBFC6DC, 0xFF8ECAFF)),
    GREEN("Green", Tones(0xFF386A34, 0xFF52634F, 0xFF006C4C), Tones(0xFFA6D4A2, 0xFFB7CCB4, 0xFF80D8B0)),
    TEAL("Teal", Tones(0xFF006A63, 0xFF4A6360, 0xFF005048), Tones(0xFF80D8CF, 0xFFB2CCC8, 0xFF70EFDE)),
    RED("Red", Tones(0xFF9C4040, 0xFF6B5955, 0xFF8C1D18), Tones(0xFFFFB3AB, 0xFFDBC2BE, 0xFFFFB4A9)),
    ORANGE("Orange", Tones(0xFF8B5000, 0xFF6B5D4B, 0xFF6D3A00), Tones(0xFFFFB870, 0xFFD4C4B0, 0xFFFFDDB3)),
    PINK("Pink", Tones(0xFFA23B65, 0xFF74565F, 0xFF8E4958), Tones(0xFFFFB1C8, 0xFFE3BDC6, 0xFFFFB0CA)),
    INDIGO("Indigo", Tones(0xFF4A54A9, 0xFF5C5D72, 0xFF5B53A8), Tones(0xFFBEC2FF, 0xFFC5C4DD, 0xFFC7BFFF)),
    CYAN("Cyan", Tones(0xFF006876, 0xFF4A6267, 0xFF00687A), Tones(0xFF4FD8EB, 0xFFB1CBD0, 0xFF82D3E0)),
    AMBER("Amber", Tones(0xFF785A00, 0xFF6B5D3F, 0xFF6C5E10), Tones(0xFFF2BF48, 0xFFD5C5A1, 0xFFDDC66E)),
    CUSTOM("Custom"),
}

/** Everything the user has chosen about how the app looks. */
data class Look(
    val theme: AppTheme = AppTheme.DEFAULT,
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val accent: Accent = Accent.PURPLE,
    /** For the custom accent, and the custom theme. */
    val seed: Color = Color(0xFF6650A4),
    /** For the custom theme. */
    val background: Color = Color(0xFF1E2127),
    /** For the custom theme; null goes by the background. */
    val text: Color? = null,
) {
    fun isDark(systemDark: Boolean): Boolean = when (theme) {
        AppTheme.DEFAULT -> if (mode == ThemeMode.SYSTEM) systemDark else mode == ThemeMode.DARK
        AppTheme.CUSTOM -> background.luminance() < 0.5f
        else -> theme.isDark == true
    }

    /** Whether the phone decides between light and dark. */
    val followsSystem get() = theme == AppTheme.DEFAULT && mode == ThemeMode.SYSTEM
}

class SavedLook(private val prefs: SharedPreferences) {
    var look by mutableStateOf(load())
        private set

    fun change(look: Look) {
        this.look = look
        prefs.edit()
            .putString("theme", look.theme.name)
            .putString("mode", look.mode.name)
            .putString("accent", look.accent.name)
            .putInt("seed", look.seed.toArgb())
            .putInt("background", look.background.toArgb())
            .apply { look.text?.let { putInt("text", it.toArgb()) } ?: remove("text") }
            .apply()
    }

    /** After what is saved has been replaced from a backup. */
    fun reload() {
        look = load()
    }

    private fun load(): Look {
        val plain = Look()
        fun <T : Enum<T>> saved(key: String, all: List<T>, or: T) =
            prefs.getString(key, null).let { name -> all.firstOrNull { it.name == name } } ?: or
        fun color(key: String) = if (prefs.contains(key)) Color(prefs.getInt(key, 0)) else null
        return Look(
            saved("theme", AppTheme.entries, plain.theme),
            saved("mode", ThemeMode.entries, plain.mode),
            saved("accent", Accent.entries, plain.accent),
            color("seed") ?: plain.seed,
            color("background") ?: plain.background,
            color("text"),
        )
    }
}
