package com.kris.keyboard.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Key icons drawn from the same 24x24 paths as the approved reference UI. */
object KeyIcons {
    private fun icon(name: String, vararg paths: String, filled: Boolean = false): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        paths.forEach { d ->
            b.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = if (filled) SolidColor(Color.Black) else null,
                stroke = if (filled) null else SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }

    val Shift = icon("shift", "M12 4l8 8.5h-4.5V19h-7v-6.5H4z")
    val ShiftOn = icon("shiftOn", "M12 4l8 8.5h-4.5V19h-7v-6.5H4z", filled = true)
    val Delete = icon("delete", "M8.5 6H20v12H8.5L3 12z", "M11.5 9.5l5 5M16.5 9.5l-5 5")
    val Globe = icon(
        "globe",
        "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
        "M3 12h18M12 3c2.5 2.6 3.8 5.6 3.8 9s-1.3 6.4-3.8 9c-2.5-2.6-3.8-5.6-3.8-9S9.5 5.6 12 3z",
    )
    val Enter = icon("enter", "M19 6v5a3 3 0 0 1-3 3H5", "M8.5 10.5L5 14l3.5 3.5")
    val Mic = icon("mic", "M8.5 6a3.5 3.5 0 0 1 7 0v5a3.5 3.5 0 0 1 -7 0z", "M5 11a7 7 0 0 0 14 0", "M12 18v3")
    val Keyboard = icon("keyboard", "M3 6h18v12H3z", "M7 10h.01M11 10h.01M15 10h.01M8 14h8")
    val Settings = icon(
        "settings",
        "M19.14 12.94c.04-.3.06-.61.06-.94s-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.49.49 0 0 0-.59-.22l-2.39.96a7.03 7.03 0 0 0-1.62-.94l-.36-2.54a.48.48 0 0 0-.48-.41h-3.84a.47.47 0 0 0-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96a.48.48 0 0 0-.59.22L2.74 8.87a.47.47 0 0 0 .12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32a.48.48 0 0 0-.12-.61z",
        "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
    )
    val Sparkle = icon(
        "sparkle",
        "M12 2l1.8 5.2L19 9l-5.2 1.8L12 16l-1.8-5.2L5 9l5.2-1.8zM19 14l.9 2.6 2.6.9-2.6.9L19 21l-.9-2.6-2.6-.9 2.6-.9z",
        filled = true,
    )
    val Smile = icon(
        "smile",
        "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
        "M8.5 14.5c1 1.3 2.2 2 3.5 2s2.5-.7 3.5-2M9 9.5h.01M15 9.5h.01",
    )

    val Home = icon("home", "M4 11l8-6.5 8 6.5", "M6 9.5V20h12V9.5", "M10 20v-5h4v5")
    val Clipboard = icon("clipboard", "M9 3.5h6v3H9z", "M8.5 5H6v15.5h12V5h-2.5", "M9 11h6M9 15h4")
    val Pin = icon("pin", "M9 4h6l-1 6 3 3H7l3-3zM12 13v7")
    val Recent = icon("recent", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M12 7v5l3 2")
    val Leaf = icon("leaf", "M5 19c0-8 6-14 14-14 0 8-6 14-14 14zM5 19l8-8")
    val Cup = icon("cup", "M5 9h12v5a5 5 0 0 1-5 5h-2a5 5 0 0 1-5-5zM17 10h1.5a2.5 2.5 0 0 1 0 5H17M9 3v3M13 3v3")
    val Ball = icon("ball", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M3.5 9.5c5 1.5 12 1.5 17 0M3.5 14.5c5-1.5 12-1.5 17 0")
    val Car = icon("car", "M4 16v-4l2-5h12l2 5v4zM4 16v2M20 16v2M4 12h16")
    val Bulb = icon("bulb", "M9 18h6M10 21h4M12 3a6 6 0 0 0-3.5 10.9V16h7v-2.1A6 6 0 0 0 12 3z")
    val Heart = icon("heart", "M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z")
    val Flag = icon("flag", "M5 21V4M5 4h11l-2 4 2 4H5")
    val Search = icon("search", "M4 11a7 7 0 1 0 14 0a7 7 0 1 0 -14 0", "M20 20l-4-4")
}
