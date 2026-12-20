package com.kris.keyboard.ime

import com.kris.keyboard.layout.KeyAction.*
import com.kris.keyboard.suggest.Corrector
import com.kris.keyboard.suggest.Dictionary
import com.kris.keyboard.suggest.SuggestionEngine
import com.kris.keyboard.suggest.ThaiSegmenter
import com.kris.keyboard.suggest.TypingAssist
import com.kris.keyboard.suggest.UserWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistedTypingTest {
    private val th = Dictionary(sequenceOf("ประชุม" to 9, "พรุ่งนี้" to 8, "ปลา" to 7, "ไป" to 6))
    private val en = Dictionary(sequenceOf("the" to 9, "hello" to 8, "meeting" to 7, "world" to 6))
    private val user = UserWords(null)
    private val assist = TypingAssist(
        SuggestionEngine(th, en, user, ThaiSegmenter(th), Corrector(th, en, emptyMap(), user)), user,
    )
    private val out = FakeTextOutput()
    private val c = KeyboardController(out, { 0L }, assist = assist)

    private fun type(s: String) = s.forEach { c.onKey(Text(it.toString())) }
    private fun thai() = c.onStartInput(FieldKind.TEXT, startOfField = false)
    private fun english(field: FieldKind = FieldKind.TEXT) { c.onStartInput(field, false); c.onKey(SwitchLanguage) }

    @Test fun pickReplacesOnlyCurrentThaiPiece() {
        thai(); type("พรุ่งนี้ประชุ"); c.pickSuggestion("ประชุม")
        assertEquals("พรุ่งนี้ประชุม", out.toString())
    }
    @Test fun pickEnglishAddsSpace() {
        english(); type("mee"); c.pickSuggestion("meeting"); assertEquals("meeting ", out.toString())
    }
    @Test fun spaceAppliesCorrection() {
        english(); type("hellp"); c.onKey(Space); assertEquals("hello ", out.toString())
    }
    @Test fun thaiCorrectionOnSpace() {
        thai(); type("ปลส"); c.onKey(Space); assertEquals("ปลา ", out.toString())
    }
    @Test fun deleteAfterCorrectionRestores() {
        english(); type("hellp"); c.onKey(Space); c.onKey(Delete)
        assertEquals("hellp", out.toString())
    }
    @Test fun restoredWordNotCorrectedAgain() {
        english(); type("hellp"); c.onKey(Space); c.onKey(Delete); c.onKey(Space)
        assertEquals("hellp ", out.toString())
    }
    @Test fun instantToneReorder() {
        thai(); type("ก\u0E48\u0E34"); assertEquals("ก\u0E34\u0E48", out.toString())
    }
    @Test fun noCorrectionInPasswordField() {
        english(FieldKind.PASSWORD); type("hellp"); c.onKey(Space); assertEquals("hellp ", out.toString())
    }
    @Test fun noSuggestionsInPasswordField() {
        english(FieldKind.PASSWORD); type("mee"); assertTrue(c.suggestions().words.isEmpty())
    }
    @Test fun noLearningInPasswordField() {
        english(FieldKind.PASSWORD); type("secret"); c.onKey(Space); assertEquals(0, user.count("secret"))
    }
    private fun incognito() { c.onStartInput(FieldKind.TEXT, false, lang = Lang.EN, learning = false) }

    @Test fun incognitoLearnsNothingButStillHelps() {
        incognito(); type("world"); c.onKey(Space); type("hellp"); c.onKey(Space)
        assertEquals("world hello ", out.toString())
        type("mee"); c.pickSuggestion("meeting")
        assertEquals(0, user.size)
    }
    @Test fun incognitoUndoLeavesLearnedWordsAlone() {
        user.learn("hello", null)
        incognito(); type("hellp"); c.onKey(Space); c.onKey(Delete)
        assertEquals("hellp", out.toString())
        assertEquals(1, user.count("hello")); assertEquals(0, user.count("hellp"))
    }
    @Test fun learningResumesInTheNextOrdinaryField() {
        incognito(); type("world"); c.onKey(Space)
        c.onStartInput(FieldKind.TEXT, false, lang = Lang.EN); type("world"); c.onKey(Space)
        assertEquals(1, user.count("world"))
    }
    @Test fun learnsCommittedWords() {
        english(); type("world"); c.onKey(Space); type("hello"); c.onKey(Space)
        assertEquals(1, user.count("world")); assertEquals(listOf("hello"), user.next("world", 3))
    }
    @Test fun suggestionsFollowText() {
        english(); type("mee"); assertEquals("meeting", c.suggestions().words[0])
    }
    @Test fun autocorrectCanBeSwitchedOff() {
        assist.autocorrect = false; english(); type("hellp"); c.onKey(Space); assertEquals("hellp ", out.toString())
    }
}
