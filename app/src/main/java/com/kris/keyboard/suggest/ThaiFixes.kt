package com.kris.keyboard.suggest

import com.kris.keyboard.layout.KeyAction
import com.kris.keyboard.layout.LayoutId
import com.kris.keyboard.layout.Layouts

/** Delete [deleteBefore] chars before the cursor, then insert [insert] (instead of the typed char). */
data class Edit(val deleteBefore: Int, val insert: String)

object ThaiFixes {
    private const val TONES = "\u0E48\u0E49\u0E4A\u0E4B"
    private const val VOWEL_MARKS = "\u0E31\u0E34\u0E35\u0E36\u0E37\u0E47\u0E38\u0E39"
    private fun isConsonant(c: Char) = c in '\u0E01'..'\u0E2E'

    /** Fixes with only one right answer, applied as the mark is typed. */
    fun instant(before: String, typed: String): Edit? {
        if (typed.length != 1 || before.isEmpty()) return null
        val t = typed[0]
        val last = before.last()
        if ((t in TONES || t in VOWEL_MARKS) && t == last) return Edit(0, "")
        if (t in VOWEL_MARKS && last in TONES && before.length >= 2 && isConsonant(before[before.length - 2])) {
            return Edit(1, "$t$last")
        }
        return null
    }
}

/** Keys next to each key on the letter layouts, plus the key's other shift-layer letter. */
object Neighbours {
    /**
     * The Thai main page and shift page as they stood before Kris trimmed and rearranged them, key for key.
     * A letter and its shifted twin share a physical key, so slips between them are paired from this.
     */
    private val OLD_MAIN: List<List<String?>> = rows(
        "_ _ _ ภ ถ \u0E38 \u0E36 ค ต จ ข ช",
        "ๆ ไ \u0E33 พ ะ \u0E31 \u0E35 ร น ย บ ล",
        "ฟ ห ก ด เ \u0E49 \u0E48 า ส ว ง ฃ",
        "_ ผ ป แ อ \u0E34 \u0E37 ท ม ใ ฝ _",
    )
    private val OLD_SHIFT: List<List<String?>> = rows(
        "+ ๑ ๒ ๓ ๔ ๕ ๖ ๗ ๘ ๙ ๐ -",
        "\u0E4D \" ฎ ฑ ธ \u0E39 \u0E4A ณ ฯ ญ ฐ ,",
        "ฤ ฆ ฏ โ ฌ \u0E47 \u0E4B ษ ศ ซ . ฅ",
        "_ ( ) ฉ ฮ \u0E3A \u0E4C ? ฒ ฬ ฦ _",
    )
    private fun rows(vararg r: String) = r.map { line -> line.split(' ').map { if (it == "_") null else it } }

    private val map: Map<String, Set<String>> by lazy { build() }

    fun of(ch: String): Set<String> = map[ch] ?: emptySet()

    private fun isWordChar(s: String) = s.length == 1 && (s[0].isLetter() || s[0] in '\u0E31'..'\u0E4E')

    /** A key as placed on screen: [x] its centre and [w] its width, both as a share of the row. */
    private class Placed(val text: String?, val x: Double, val w: Double)

    private fun placed(id: LayoutId): List<List<Placed>> {
        val layout = Layouts.get(id)
        return layout.rows.dropLast(1).mapIndexed { r, row ->
            val inset = if (r == layout.insetRow) layout.rowInset.toDouble() else 0.0
            val total = row.sumOf { (it.width + it.padEnd).toDouble() } + 2 * inset
            var left = inset
            row.map { k ->
                val p = Placed((k.action as? KeyAction.Text)?.text, (left + k.width / 2) / total, k.width / total)
                left += k.width + k.padEnd
                p
            }
        }
    }

    private fun build(): Map<String, Set<String>> {
        val out = HashMap<String, MutableSet<String>>()
        fun link(a: String, b: String) {
            if (a == b || !isWordChar(a) || !isWordChar(b)) return
            out.getOrPut(a) { HashSet() } += b
            out.getOrPut(b) { HashSet() } += a
        }
        // Neighbours by where keys sit on screen, so they stay right whatever the layout: the keys either
        // side in the row, and the keys in the rows above and below that overlap this one.
        fun addLayout(g: List<List<Placed>>) {
            for (r in g.indices) for (c in g[r].indices) {
                val k = g[r][c]; val t = k.text ?: continue
                g[r].getOrNull(c + 1)?.text?.let { link(t, it) }
                g.getOrNull(r + 1)?.forEach { o ->
                    if (o.text != null && kotlin.math.abs(o.x - k.x) < 0.6 * maxOf(o.w, k.w)) link(t, o.text)
                }
            }
        }
        addLayout(placed(LayoutId.TH))
        // The English number row is left out: a slip onto a digit is never a spelling fix.
        addLayout(placed(LayoutId.EN).filterNot { row -> row.all { it.text?.firstOrNull()?.isDigit() == true } })
        val onKeyboard = (Layouts.get(LayoutId.TH).rows + Layouts.get(LayoutId.TH_SHIFT).rows).flatten()
            .mapNotNull { (it.action as? KeyAction.Text)?.text }.toSet()
        for (r in OLD_MAIN.indices) for (c in OLD_MAIN[r].indices) {
            val a = OLD_MAIN[r][c]; val b = OLD_SHIFT[r][c]
            if (a != null && b != null && a in onKeyboard && b in onKeyboard) link(a, b)
        }
        return out
    }
}
