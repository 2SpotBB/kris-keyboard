package com.kris.keyboard.ui

import androidx.compose.ui.graphics.nativeCanvas

/** Which key labels are placed by their drawn shape (their "ink") instead of sitting on the text baseline. */
object KeyLabels {
    /** Thai marks shown alone are tiny, so they are drawn this much larger than the letters. */
    const val MARK_SCALE = 1.28f
    /** A mark's longer side is at least this share of its (enlarged) text size… */
    const val MARK_MIN_INK = 0.22f
    /** …by growing it up to this much more. */
    const val MAX_BOOST = 1.5f
    /** A mark's longer side is at most this share of its text size, about the width of a consonant. */
    const val MARK_MAX_INK = 0.43f

    /** Symbols that float high on the line; centred so they sit in the middle of the key. */
    private val FLOATING = setOf("\"", "'", "*", "^", "~", "`")

    /** A Thai vowel or tone mark that attaches above or below a consonant (not ำ, which stands beside it). */
    private fun isThaiMark(c: Char) = c == '\u0E31' || c in '\u0E34'..'\u0E3A' || c in '\u0E47'..'\u0E4E'

    private fun mark(label: String): Boolean {
        val t = label.removePrefix("\u00A0")
        return t.length == 1 && isThaiMark(t[0])
    }

    /** True when the label is centred on the key by its ink, both ways. */
    fun inkCentred(label: String): Boolean = mark(label) || label in FLOATING

    /** Size of the label relative to the key's letter size. */
    fun scale(label: String): Float = when {
        mark(label) -> MARK_SCALE
        label == "@" -> 0.85f   // a wide glyph: at full size it crowds its key
        else -> 1f
    }
}

/**
 * Draws [label] with the middle of its ink exactly on the middle of the space it is given. Used for Thai marks
 * and floating symbols, which a normal text line would leave near the top or bottom of the key.
 */
@androidx.compose.runtime.Composable
fun InkCentredLabel(
    label: String,
    color: androidx.compose.ui.graphics.Color,
    size: androidx.compose.ui.unit.TextUnit,
    bold: Boolean,
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
    /** Smallest allowed ink (its longer side) as a share of [size]; 0 for no boost. */
    minInk: Float = 0f,
    /** Largest allowed ink (its longer side) as a share of [size]; 0 for no limit. */
    maxInk: Float = 0f,
) {
    val paint = androidx.compose.runtime.remember(bold) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = if (bold) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
        }
    }
    val bounds = androidx.compose.runtime.remember { android.graphics.Rect() }
    androidx.compose.foundation.Canvas(modifier) {
        paint.textSize = size.toPx()
        if (minInk > 0f) {
            // The smallest marks (a tone tick, sara u) get a further boost so they stay readable.
            paint.getTextBounds(label, 0, label.length, bounds)
            val ink = maxOf(bounds.width(), bounds.height()).toFloat()
            val want = minInk * size.toPx()
            if (ink in 1f..want) paint.textSize = size.toPx() * (want / ink).coerceAtMost(KeyLabels.MAX_BOOST)
            // …and the widest ones (sara ue, sara ii) are held back so they are no bigger than the letters.
            val most = maxInk * size.toPx()
            if (maxInk > 0f && ink > most) paint.textSize = size.toPx() * (most / ink)
        }
        paint.color = android.graphics.Color.argb(
            (color.alpha * 255).toInt(), (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt(),
        )
        paint.getTextBounds(label, 0, label.length, bounds)
        val x = this.size.width / 2f - bounds.exactCenterX()
        val y = this.size.height / 2f - bounds.exactCenterY()
        drawContext.canvas.nativeCanvas.drawText(label, x, y, paint)
    }
}
