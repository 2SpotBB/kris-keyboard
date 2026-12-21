package com.kris.keyboard.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class ThemeMode { SYSTEM, LIGHT, DARK, NEON, APPLE_LIGHT, APPLE_DARK, NEON_3D }

/** How a key is drawn: flat (Gboard-like), mechanical keycap (Neon RGB), or iPhone-style with a hairline shadow. */
enum class Keycap { FLAT, MECHANICAL, APPLE, KEYCAP_3D }

data class KeyboardColors(
    val board: Color,
    val letterKey: Color,
    val functionKey: Color,
    val enterKey: Color,
    val enterIcon: Color,
    val text: Color,
    val hint: Color,
    val shiftOnKey: Color,
    val shiftOnIcon: Color,
    val popup: Color,
    /** Animated lighting (Neon RGB); null for the plain themes. */
    val lighting: Lighting? = null,
    val keycap: Keycap = Keycap.FLAT,
    /** Apple keys: the 1 dp shadow under each key. */
    val keyShadow: Color = Color.Transparent,
    /** Heavier letters on the keys (Neon 3D). */
    val boldLetters: Boolean = false,
    /** The owner's key colours (Settings → Key colours); see [keyFill]. */
    val accentTint: KeyTint = KeyTint.DEFAULT,
    val spaceTint: KeyTint = KeyTint.DEFAULT,
    val vowelShade: VowelShade = VowelShade.SAME,
) {
    companion object {
        val Dark = KeyboardColors(
            board = Color(0xFF1E1F22),
            letterKey = Color(0xFF3A3B3F),
            functionKey = Color(0xFF3B4555),
            enterKey = Color(0xFF46536A),
            enterIcon = Color(0xFFE6E6E9),
            text = Color(0xFFE6E6E9),
            hint = Color(0xFFA2A5AB),
            shiftOnKey = Color(0xFFD3E3FD),
            shiftOnIcon = Color(0xFF0B1D3A),
            popup = Color(0xFF4A4C52),
        )
        /** Neon RGB: dark mechanical keycaps lit from below in a flowing rainbow; the colours come from [lighting]. */
        val Neon = KeyboardColors(
            board = Color(0xFF050507),
            letterKey = Color(0xFF17171D),
            functionKey = Color(0xFF17171D),
            enterKey = Color(0xFF17171D),
            enterIcon = Color.White,
            text = Color.White,
            hint = Color(0xFF9A9AA6),
            shiftOnKey = Color(0xFF26262E),
            shiftOnIcon = Color.White,
            popup = Color(0xFF16161C),
            lighting = Lighting(),
            keycap = Keycap.MECHANICAL,
        )
        /** Neon 3D: sculpted gaming keycaps with a shaded top and sides, lit from underneath by the flowing rainbow. */
        val Neon3D = Neon.copy(
            board = Color(0xFF030304),
            letterKey = Color(0xFF1D1D22),
            functionKey = Color(0xFF1D1D22),
            enterKey = Color(0xFF1D1D22),
            keycap = Keycap.KEYCAP_3D,
            boldLetters = true,
        )
        /** iPhone keyboard, light: white keys on grey, grey function keys, a hairline shadow under each key. */
        val AppleLight = KeyboardColors(
            board = Color(0xFFD1D3D9),
            letterKey = Color(0xFFFFFFFF),
            functionKey = Color(0xFFABB0BA),
            enterKey = Color(0xFFABB0BA),
            enterIcon = Color(0xFF000000),
            text = Color(0xFF000000),
            hint = Color(0xFF6B6E75),
            shiftOnKey = Color(0xFFFFFFFF),
            shiftOnIcon = Color(0xFF000000),
            popup = Color(0xFFFFFFFF),
            keycap = Keycap.APPLE,
            keyShadow = Color(0xFF898A8D),
        )
        /** iPhone keyboard, dark. */
        val AppleDark = KeyboardColors(
            board = Color(0xFF2B2B2D),
            letterKey = Color(0xFF6B6B6E),
            functionKey = Color(0xFF464648),
            enterKey = Color(0xFF464648),
            enterIcon = Color(0xFFFFFFFF),
            text = Color(0xFFFFFFFF),
            hint = Color(0xFFB4B4B9),
            shiftOnKey = Color(0xFFFFFFFF),
            shiftOnIcon = Color(0xFF000000),
            popup = Color(0xFF6B6B6E),
            keycap = Keycap.APPLE,
            keyShadow = Color(0xFF000000),
        )
        val Light = KeyboardColors(
            board = Color(0xFFEEF0F3),
            letterKey = Color(0xFFFFFFFF),
            functionKey = Color(0xFFD3DBE8),
            enterKey = Color(0xFF0B57D0),
            enterIcon = Color(0xFFFFFFFF),
            text = Color(0xFF1F1F1F),
            hint = Color(0xFF5F6368),
            shiftOnKey = Color(0xFF0B57D0),
            shiftOnIcon = Color(0xFFFFFFFF),
            popup = Color(0xFFFFFFFF),
        )
    }
}

@Composable
fun keyboardColors(theme: ThemeMode): KeyboardColors = when (theme) {
    ThemeMode.LIGHT -> KeyboardColors.Light
    ThemeMode.DARK -> KeyboardColors.Dark
    ThemeMode.NEON -> KeyboardColors.Neon
    ThemeMode.APPLE_LIGHT -> KeyboardColors.AppleLight
    ThemeMode.APPLE_DARK -> KeyboardColors.AppleDark
    ThemeMode.NEON_3D -> KeyboardColors.Neon3D
    ThemeMode.SYSTEM -> if (isSystemInDarkTheme()) KeyboardColors.Dark else KeyboardColors.Light
}
