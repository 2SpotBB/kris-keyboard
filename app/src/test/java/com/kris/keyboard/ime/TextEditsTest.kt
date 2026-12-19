package com.kris.keyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Test

class TextEditsTest {
    @Test fun thaiToneMarkDeletesOneCodePoint() = assertEquals(1, TextEdits.charsToDelete("ป่"))
    @Test fun latinLetter() = assertEquals(1, TextEdits.charsToDelete("abc"))
    @Test fun emojiWithSkinTone() = assertEquals(4, TextEdits.charsToDelete("hi👍🏽"))
    @Test fun familyEmoji() = assertEquals(8, TextEdits.charsToDelete("👨‍👩‍👧"))
    @Test fun emptyText() = assertEquals(0, TextEdits.charsToDelete(""))
    @Test fun thaiLetter() = assertEquals(1, TextEdits.charsToDelete("เก"))

    @Test fun flagIsOneEmoji() = assertEquals(4, TextEdits.charsToDelete("ok🇹🇭"))
    @Test fun familyIsOneEmoji() = assertEquals("👨‍👩‍👧‍👦".length, TextEdits.charsToDelete("x👨‍👩‍👧‍👦"))
}
