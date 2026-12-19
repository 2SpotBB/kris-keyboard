package com.kris.keyboard.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThaiSegmenterTest {
    private val dict = Dictionary(sequenceOf("พรุ่งนี้" to 9, "ประชุม" to 8, "ไป" to 7, "ประ" to 1, "นี้" to 5))
    private val seg = ThaiSegmenter(dict)

    @Test fun pieceAfterCompleteWords() = assertEquals("ประชุ", seg.currentPiece("พรุ่งนี้ประชุ"))
    @Test fun wholeRunWhenNoWordMatches() = assertEquals("ฮฮฮ", seg.currentPiece("ฮฮฮ"))
    @Test fun stopsAtSpaceAndLatin() = assertEquals("ประชุ", seg.currentPiece("ok ประชุ"))
    @Test fun emptyWhenLastCharNotThai() = assertEquals("", seg.currentPiece("ประชุม "))
    @Test fun completeWordIsItsOwnPiece() = assertEquals("ประชุม", seg.currentPiece("ไปประชุม"))
    @Test fun lastCompleteWord() = assertEquals("ประชุม", seg.lastWord("ไปประชุม"))
    @Test fun lastWordNullForUnfinishedPiece() = assertNull(seg.lastWord("ไปประชุ"))
}
