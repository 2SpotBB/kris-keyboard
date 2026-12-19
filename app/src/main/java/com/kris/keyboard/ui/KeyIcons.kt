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
    val Smile = icon(
        "smile",
        "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
        "M8.5 14.5c1 1.3 2.2 2 3.5 2s2.5-.7 3.5-2M9 9.5h.01M15 9.5h.01",
    )
}
