package com.kris.keyboard.suggest

/** Finds where the word being typed starts in Thai text, which has no spaces between words. */
class ThaiSegmenter(private val dict: Dictionary, private val window: Int = 24) {

    private fun isThai(c: Char) = c in '\u0E00'..'\u0E7F'

    /** The unfinished (or just-finished) word at the end of [before]; "" if the text does not end in Thai. */
    fun currentPiece(before: String): String {
        val run = trailingRun(before)
        if (run.isEmpty()) return ""
        val starts = wordStarts(run)
        for (b in starts) if (dict.hasPrefix(run.substring(b))) return run.substring(b)
        return run.substring(starts.last())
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
}
