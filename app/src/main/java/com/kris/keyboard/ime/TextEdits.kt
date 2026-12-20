package com.kris.keyboard.ime

import java.text.BreakIterator

object TextEdits {

    /**
     * UTF-16 chars covering the last [words] words of [before], with the spaces after them.
     * Words are split by whitespace; [split] breaks a token further (Thai has no spaces).
     */
    fun wordsBack(before: String, words: Int, split: (String) -> List<String> = { listOf(it) }): Int {
        if (words <= 0 || before.isEmpty()) return 0
        var end = before.length
        var left = words
        while (left > 0 && end > 0) {
            var i = end
            while (i > 0 && before[i - 1].isWhitespace()) i--
            if (i == 0) return before.length
            var start = i
            while (start > 0 && !before[start - 1].isWhitespace()) start--
            val parts = split(before.substring(start, i)).filter { it.isNotEmpty() }
            if (parts.size <= 1 || parts.sumOf { it.length } != i - start) { end = start; left--; continue }
            var cut = i
            for (p in parts.asReversed()) {
                if (left == 0) break
                cut -= p.length; left--
            }
            end = cut
        }
        return before.length - end
    }

    /**
     * UTF-16 chars that one Delete removes from the end of [before]:
     * one code point for Thai (so ป่ becomes ป), one whole grapheme otherwise (whole emoji).
     */
    fun charsToDelete(before: String): Int {
        if (before.isEmpty()) return 0
        val last = before.codePointBefore(before.length)
        if (last in 0x0E00..0x0E7F) return Character.charCount(last)
        val it = BreakIterator.getCharacterInstance()
        it.setText(before)
        val start = it.preceding(before.length)
        return if (start == BreakIterator.DONE) before.length else before.length - start
    }
}
