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

class WordsBackTest {
    private val thai = { t: String -> if (t == "ฉันกินข้าว") listOf("ฉัน", "กิน", "ข้าว") else listOf(t) }

    @Test fun oneWordWithTrailingSpaces() = assertEquals("world  ".length, TextEdits.wordsBack("hello world  ", 1))
    @Test fun twoWords() = assertEquals("hello world".length, TextEdits.wordsBack("hello world", 2))
    @Test fun moreWordsThanTextTakesAll() = assertEquals("a b".length, TextEdits.wordsBack("a b", 5))
    @Test fun zeroWords() = assertEquals(0, TextEdits.wordsBack("a b", 0))
    @Test fun emptyText() = assertEquals(0, TextEdits.wordsBack("", 2))
    @Test fun onlySpaces() = assertEquals(3, TextEdits.wordsBack("   ", 1))
    @Test fun stopsAtNewline() = assertEquals("two".length, TextEdits.wordsBack("one\ntwo", 1))
    @Test fun twoWordsAcrossNewline() = assertEquals("one\ntwo".length, TextEdits.wordsBack("one\ntwo", 2))
    @Test fun thaiRunSplitsIntoWords() {
        assertEquals("ข้าว".length, TextEdits.wordsBack("ฉันกินข้าว", 1, thai))
        assertEquals("กินข้าว".length, TextEdits.wordsBack("ฉันกินข้าว", 2, thai))
        assertEquals("ok ฉันกินข้าว".length, TextEdits.wordsBack("ok ฉันกินข้าว", 4, thai))
    }
}
