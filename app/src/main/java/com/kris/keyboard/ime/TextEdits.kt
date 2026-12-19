package com.kris.keyboard.ime

import java.text.BreakIterator

object TextEdits {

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
