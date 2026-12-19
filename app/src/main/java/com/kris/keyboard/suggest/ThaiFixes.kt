package com.kris.keyboard.suggest

import com.kris.keyboard.ime.Lang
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
    private val map: Map<String, Set<String>> by lazy { build() }

    fun of(ch: String): Set<String> = map[ch] ?: emptySet()

    private fun build(): Map<String, Set<String>> {
        val out = HashMap<String, MutableSet<String>>()
        fun grid(id: LayoutId) = Layouts.get(id).rows.dropLast(1).map { row ->
            row.map { (it.action as? KeyAction.Text)?.text }
        }
        fun addGrid(g: List<List<String?>>) {
            for (r in g.indices) for (c in g[r].indices) {
                val ch = g[r][c] ?: continue
                val set = out.getOrPut(ch) { HashSet() }
                listOf(r to c - 1, r to c + 1, r - 1 to c, r + 1 to c, r - 1 to c + 1, r + 1 to c - 1).forEach { (rr, cc) ->
                    g.getOrNull(rr)?.getOrNull(cc)?.let { if (it != ch) set += it }
                }
            }
        }
        val th = grid(LayoutId.TH)
        val thShift = grid(LayoutId.TH_SHIFT)
        // The English number row is left out: a slip onto a digit is never a spelling fix.
        addGrid(th); addGrid(grid(LayoutId.EN).filterNot { row -> row.all { it?.firstOrNull()?.isDigit() == true } })
        for (r in th.indices) for (c in th[r].indices) {
            val a = th[r][c]; val b = thShift.getOrNull(r)?.getOrNull(c)
            if (a != null && b != null && a != b) { out.getOrPut(a) { HashSet() } += b; out.getOrPut(b) { HashSet() } += a }
        }
        return out
    }
}

class Corrector(
    private val th: Dictionary,
    private val en: Dictionary,
    private val misspell: Map<String, String>,
    private val user: UserWords,
    private val topRank: Int = 20_000,
    private val misspellEn: Map<String, String> = emptyMap(),
) {
    /** The correction for a finished [word], or null to leave it alone. */
    fun correct(word: String, lang: Lang): String? {
        if (word.length < 2 || user.count(word) >= 2) return null
        if (lang == Lang.EN && word.count(Char::isUpperCase) >= 2) return null   // acronyms: PIMS, KPMG
        val lower = if (lang == Lang.EN) word.lowercase() else word
        misspelling(lower, lang)?.let { return caseLike(word, it, lang) }
        if (lang == Lang.TH && !canStartThaiWord(word[0])) return null
        val dict = if (lang == Lang.TH) th else en
        if (dict.contains(lower) || user.count(word) > 0) return null
        fun ok(w: String) = (dict.contains(w) && dict.rank(w) < topRank) || user.count(w) > 0
        val cps = lower.codePoints().toArray().map { String(Character.toChars(it)) }
        val neighbour = cps.indices.flatMap { i ->
            Neighbours.of(cps[i]).map { n -> cps.toMutableList().also { it[i] = n }.joinToString("") }
        }.filter(::ok).toSet()
        val swaps = (0 until lower.length - 1).map { i ->
            lower.substring(0, i) + lower[i + 1] + lower[i] + lower.substring(i + 2)
        }.filter(::ok).toSet()
        val all = neighbour + swaps
        // Only act when exactly one word fits; prefer the more common word if a swap and a neighbour both fit.
        val pick = all.singleOrNull() ?: all.minByOrNull { dict.rank(it) }?.takeIf { best ->
            all.all { it == best || dict.rank(it).toLong() + 1 > (dict.rank(best).toLong() + 1) * 20 }
        }
        return pick?.let { caseLike(word, it, lang) }
    }

    fun misspelling(word: String, lang: Lang): String? =
        if (lang == Lang.TH) misspell[word] else misspellEn[word.lowercase()]

    private fun caseLike(typed: String, fix: String, lang: Lang) =
        if (lang == Lang.EN && typed[0].isUpperCase()) fix.replaceFirstChar(Char::uppercaseChar) else fix

    companion object {
        /** Thai words begin with a consonant or a leading vowel, never with a mark or a following vowel. */
        fun canStartThaiWord(c: Char) = c in '\u0E01'..'\u0E2E' || c in "\u0E40\u0E41\u0E42\u0E43\u0E44\u0E24\u0E26"
    }
}
