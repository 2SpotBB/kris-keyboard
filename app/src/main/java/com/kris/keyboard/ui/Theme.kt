package com.kris.keyboard.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class ThemeMode { SYSTEM, LIGHT, DARK }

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
    ThemeMode.SYSTEM -> if (isSystemInDarkTheme()) KeyboardColors.Dark else KeyboardColors.Light
}
