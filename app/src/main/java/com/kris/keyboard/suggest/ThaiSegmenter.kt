package com.kris.keyboard.suggest

/** Finds where the word being typed starts in Thai text, which has no spaces between words. */
class ThaiSegmenter(private val dict: Dictionary, private val window: Int = WINDOW) {

    private fun isThai(c: Char) = c in '\u0E00'..'\u0E7F'

    /** The unfinished (or just-finished) word at the end of [before]; "" if the text does not end in Thai. */
    fun currentPiece(before: String): String {
        val run = trailingRun(before)
        if (run.isEmpty()) return ""
        val starts = wordStarts(run)
        var b = starts.firstOrNull { dict.hasPrefix(run.substring(it)) } ?: starts.last()
        // A word never starts with a mark or a following vowel: pull the start back to its consonant.
        while (b > 0 && !EditCost.canStartThaiWord(run[b])) b--
        return run.substring(b)
    }

    /** The Thai text at the end of [before], up to the window. */
    fun run(before: String): String = trailingRun(before)

    /** Dictionary words found in [run]; the second value is true when every part of it is a known word. */
    fun words(run: String): Pair<List<String>, Boolean> {
        val starts = wordStarts(run)
        val words = mutableListOf<String>()
        var allKnown = true
        starts.forEachIndexed { i, b ->
            val w = run.substring(b, starts.getOrElse(i + 1) { run.length })
            if (dict.contains(w)) words += w else allKnown = false
        }
        return words to allKnown
    }

    /** The complete dictionary word at the end of [before], or null if the last piece is unfinished. */
    fun lastWord(before: String): String? = currentPiece(before).takeIf { it.isNotEmpty() && dict.contains(it) }

    private fun trailingRun(before: String): String {
        var i = before.length
        while (i > 0 && isThai(before[i - 1]) && before.length - i < window) i--
        return before.substring(i)
    }

    /** Greedy longest-match starts of words; an unmatched stretch counts as one chunk. */
    private fun wordStarts(run: String): List<Int> {
        val starts = mutableListOf<Int>()
        var pos = 0
        var inUnmatched = false
        while (pos < run.length) {
            var end = -1
            for (e in run.length downTo pos + 1) if (dict.contains(run.substring(pos, e))) { end = e; break }
            if (end > 0) {
                starts += pos; pos = end; inUnmatched = false
            } else {
                if (!inUnmatched) starts += pos
                inUnmatched = true; pos++
            }
        }
        return starts
    }

    /** The longest dictionary word of two or more letters that [text] starts with. */
    fun firstWord(text: String): String? {
        for (e in minOf(text.length, 20) downTo 2) text.substring(0, e).let { if (dict.contains(it)) return it }
        return null
    }

    /** Positions b where run[0 until b] splits completely into dictionary words (0 always counts). */
    fun knownPrefixEnds(run: String): List<Int> {
        val ok = BooleanArray(run.length + 1).also { it[0] = true }
        for (b in 1..run.length) for (a in 0 until b) if (ok[a] && dict.contains(run.substring(a, b))) { ok[b] = true; break }
        return (0..run.length).filter { ok[it] }
    }

    /** Positions a where run[a until end] splits completely into dictionary words (the end always counts). */
    fun knownSuffixStarts(run: String): List<Int> {
        val n = run.length
        val ok = BooleanArray(n + 1).also { it[n] = true }
        for (a in n - 1 downTo 0) for (b in n downTo a + 1) if (ok[b] && dict.contains(run.substring(a, b))) { ok[a] = true; break }
        return (0..n).filter { ok[it] }
    }

    companion object {
        /** Letters of a run looked at. Thai is typed without spaces, so this has to cover a whole sentence. */
        const val WINDOW = 80
    }
}
