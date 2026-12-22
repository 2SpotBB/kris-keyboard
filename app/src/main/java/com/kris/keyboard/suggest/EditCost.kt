package com.kris.keyboard.suggest

/** Facts about Thai letters that decide how costly a key slip is. */
object EditCost {
    fun isThaiMark(c: Char) = c == '\u0E31' || c in '\u0E34'..'\u0E3A' || c in '\u0E47'..'\u0E4E'

    /** Thai words begin with a consonant or a leading vowel, never with a mark or a following vowel. */
    fun canStartThaiWord(c: Char) = c in '\u0E01'..'\u0E2E' || c in "\u0E40\u0E41\u0E42\u0E43\u0E44"
}
