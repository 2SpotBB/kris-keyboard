package com.kris.keyboard.suggest

import kotlin.math.ln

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

class Corrector(
    private val th: Dictionary,
    private val en: Dictionary,
    private val misspell: Map<String, String>,
    private val user: UserWords,
    private val topRank: Int = 40_000,
    private val misspellEn: Map<String, String> = emptyMap(),
    private val margin: Double = MARGIN,
    private val thaiMaxCost: Double = 0.6,
    private val pairs: WordPairs? = null,
    private val contextWeight: Double = CONTEXT,
    /** With strong support from the words around it, Thai may fix a missing letter too. */
    private val thaiContextMaxCost: Double = 1.0,
) {
    /** A dictionary word close to what was typed; [cost] in key mistakes, [score] higher is better. */
    data class Candidate(val word: String, val cost: Double, val score: Double, val context: Double = 0.0)

    /** The confident correction for a finished [word], or null to leave it alone. */
    fun correct(word: String, lang: Lang, prev: String? = null, next: String? = null): String? = pick(word, lang, true, prev, next)?.first

    /** The correction (confident when [sure], else the best guess) with its cost in key mistakes. */
    fun fix(word: String, lang: Lang, sure: Boolean, prev: String? = null, next: String? = null): Pair<String, Double>? =
        pick(word, lang, sure, prev, next)

    /** The best guess for [word] even when unsure; shown in the strip, never applied on its own. */
    fun guess(word: String, lang: Lang, prev: String? = null, next: String? = null): String? = pick(word, lang, false, prev, next)?.first

    private fun pick(word: String, lang: Lang, sure: Boolean, prev: String?, next: String?): Pair<String, Double>? {
        if (word.length < 2 || user.count(word) > 0) return null
        if (lang == Lang.EN && word.count(Char::isUpperCase) >= 2) return null   // acronyms: PIMS, KPMG
        val lower = if (lang == Lang.EN) word.lowercase() else word
        misspelling(lower, lang)?.let { return caseLike(word, it, lang) to 0.0 }
        val dict = if (lang == Lang.TH) th else en
        if (dict.contains(lower)) {
            // The English list has some common typos in it (realy, recieve). A rare listed word that is one
            // slip from a far more common word is treated as a typo; Thai listed words are always kept.
            if (lang == Lang.TH || dict.rank(lower) < RARE) return null
            val self = -ln(1.0 + dict.rank(lower))
            val fix = candidates(lower, lang, prev, next).firstOrNull { it.word != lower } ?: return null
            return if (fix.cost <= EditCost.NEIGHBOUR && fix.score - self >= REAL_WORD_LEAD) caseLike(word, fix.word, lang) to fix.cost else null
        }
        val ranked = candidates(lower, lang, prev, next)
        val best = ranked.firstOrNull() ?: return null
        if (sure) {
            if (dict.rank(best.word) >= topRank && user.count(best.word) == 0) return null
            if (lang == Lang.TH && best.cost > (if (best.context >= STRONG_CONTEXT) thaiContextMaxCost else thaiMaxCost)) return null
            // Thai: the fix must be a common word (the list has many rare ones a slip can land on), and a
            // three-letter typo only when it is one slipped key from exactly one word.
            if (lang == Lang.TH && dict.rank(best.word) >= THAI_TOP_RANK) return null
            // Thai typed letters that begin a real word are more likely a word cut short than a slip,
            // unless the words on both sides clearly call for the fix (ส่ว between แล้ว and มา is ส่ง, not ส่วน).
            if (lang == Lang.TH && dict.hasPrefix(lower) && !(prev != null && next != null && best.context >= STRONG_CONTEXT)) return null
            // A missing letter is the riskiest guess (many words are one letter longer), so it needs a bigger lead.
            val need = if (best.cost <= 0.6) margin else margin * RISKY
            val second = ranked.getOrNull(1)
            if (lang == Lang.TH && lower.length < 4) {
                if (best.cost > EditCost.NEIGHBOUR) return null
                // Several close words: only the words around it can decide, and then by a double lead.
                val decided = best.context > 0 && (second == null || best.score - second.score >= need * 2)
                if (second != null && !decided) return null
            }
            if (second != null && best.score - second.score < need) return null
        }
        return caseLike(word, best.word, lang) to best.cost
    }

    /**
     * Close dictionary words, best first: few mistakes, common, words Kris uses, and words that often sit
     * next to [prev] and [next] (Thai corpus pairs and pairs Kris has typed).
     */
    fun candidates(lower: String, lang: Lang, prev: String? = null, next: String? = null): List<Candidate> {
        val dict = if (lang == Lang.TH) th else en
        // Thai is never fixed past one whole mistake, so there is no point searching further (and it is much faster).
        val limit = EditCost.limit(lower.length).let { if (lang == Lang.TH) minOf(it, thaiContextMaxCost) else it }
        return dict.within(lower, limit).map { (w, cost) ->
            val r = dict.rank(w)
            val freq = if (r == Int.MAX_VALUE) -12.0 else -ln(1.0 + r)
            val context = contextWeight * (ln(1.0 + pairCount(prev, w, lang)) + ln(1.0 + pairCount(w, next, lang)))
            Candidate(w, cost, freq - PER_MISTAKE * cost + 3 * ln(1.0 + user.count(w)) / ln(2.0) + context, context)
        }.sortedByDescending { it.score }
    }

    private fun pairCount(a: String?, b: String?, lang: Lang): Int {
        if (a == null || b == null) return 0
        val corpus = if (lang == Lang.TH) pairs?.count(a, b) ?: 0 else 0
        return corpus + 20 * user.pairCount(a, b)   // one pair Kris typed counts like 20 corpus sightings
    }

    fun misspelling(word: String, lang: Lang): String? =
        if (lang == Lang.TH) misspell[word] else misspellEn[word.lowercase()]

    private fun caseLike(typed: String, fix: String, lang: Lang) =
        if (lang == Lang.EN && typed[0].isUpperCase()) fix.replaceFirstChar(Char::uppercaseChar) else fix

    companion object {
        /** Score lost per whole key mistake (about a 50x drop in how common the word must be). */
        const val PER_MISTAKE = 4.0
        /** How far ahead the best guess must be to replace a word on its own. */
        const val MARGIN = 1.25
        /** Lead multiplier when the best guess needs a whole mistake or more. */
        const val RISKY = 2.5
        const val THAI_TOP_RANK = 8_000
        /** Score per unit of ln(pair count) for the words on either side. */
        const val CONTEXT = 1.0
        /** Context worth about a pair seen 50+ times. */
        const val STRONG_CONTEXT = 4.0
        /** Listed English words rarer than this can still be treated as typos of a much more common word. */
        const val RARE = 30_000
        const val REAL_WORD_LEAD = 3.0

        /** Thai words begin with a consonant or a leading vowel, never with a mark or a following vowel. */
        fun canStartThaiWord(c: Char) = c in '\u0E01'..'\u0E2E' || c in "\u0E40\u0E41\u0E42\u0E43\u0E44\u0E24\u0E26"
    }
}
