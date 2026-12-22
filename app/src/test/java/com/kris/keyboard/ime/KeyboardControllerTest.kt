package com.kris.keyboard.ime

import com.kris.keyboard.layout.KeyAction.*
import com.kris.keyboard.layout.LayoutId
import org.junit.Assert.assertEquals
import org.junit.Test

class KeyboardControllerTest {
    private var now = 0L
    private val out = FakeTextOutput()
    private val c = KeyboardController(out, { now })

    private fun type(s: String) = s.forEach { c.onKey(Text(it.toString())); now += 100 }
    private fun english(field: FieldKind = FieldKind.TEXT) {
        c.onStartInput(field, startOfField = true)
        c.onKey(SwitchLanguage)
    }

    @Test fun numberFieldOpensNumpad() {
        c.onStartInput(FieldKind.NUMBER, true); assertEquals(LayoutId.NUMPAD, c.state.value.layout)
    }
    @Test fun phoneFieldOpensNumpad() {
        c.onStartInput(FieldKind.PHONE, true); assertEquals(LayoutId.NUMPAD, c.state.value.layout)
    }
    @Test fun textFieldOpensThaiByDefault() {
        c.onStartInput(FieldKind.TEXT, true); assertEquals(LayoutId.TH, c.state.value.layout)
    }
    @Test fun languageToggleSurvivesNextField() {
        c.onStartInput(FieldKind.TEXT, true); c.onKey(SwitchLanguage)
        c.onStartInput(FieldKind.TEXT, false)
        assertEquals(Lang.EN, c.state.value.lang); assertEquals(LayoutId.EN, c.state.value.layout)
    }
    @Test fun shiftOnceThenLetterReturnsOff() {
        c.onStartInput(FieldKind.TEXT, false)
        c.onKey(Shift); assertEquals(ShiftState.ONCE, c.state.value.shift)
        assertEquals(LayoutId.TH_SHIFT, c.state.value.layout)
        now += 500; c.onKey(Text("ฉ"))
        assertEquals(ShiftState.OFF, c.state.value.shift); assertEquals(LayoutId.TH, c.state.value.layout)
    }
    @Test fun doubleTapShiftLocks() {
        c.onStartInput(FieldKind.TEXT, false)
        c.onKey(Shift); now += 200; c.onKey(Shift)
        assertEquals(ShiftState.LOCKED, c.state.value.shift)
        c.onKey(Text("ฉ")); assertEquals(ShiftState.LOCKED, c.state.value.shift)
    }
    @Test fun slowSecondShiftTapTurnsOff() {
        c.onStartInput(FieldKind.TEXT, false)
        c.onKey(Shift); now += 500; c.onKey(Shift)
        assertEquals(ShiftState.OFF, c.state.value.shift)
    }
    @Test fun autoCapAtFieldStartInEnglish() {
        english(); assertEquals(ShiftState.ONCE, c.state.value.shift)
        assertEquals(LayoutId.EN_SHIFT, c.state.value.layout)
    }
    @Test fun autoCapAfterSentenceEnd() {
        english(); type("Hi.")
        c.onKey(Space); assertEquals(ShiftState.ONCE, c.state.value.shift)
    }
    @Test fun noAutoCapInThai() {
        c.onStartInput(FieldKind.TEXT, true); assertEquals(ShiftState.OFF, c.state.value.shift)
    }
    @Test fun noAutoCapInEmailField() {
        english(FieldKind.EMAIL); assertEquals(ShiftState.OFF, c.state.value.shift)
    }
    @Test fun doubleSpaceInsertsFullStop() {
        english(); type("hi"); c.onKey(Space); now += 200; c.onKey(Space)
        assertEquals("hi. ", out.toString())
    }
    @Test fun slowDoubleSpaceKeepsTwoSpaces() {
        english(); type("hi"); c.onKey(Space); now += 600; c.onKey(Space)
        assertEquals("hi  ", out.toString())
    }
    @Test fun noDoubleSpaceFullStopInThai() {
        c.onStartInput(FieldKind.TEXT, true); type("ดี"); c.onKey(Space); now += 200; c.onKey(Space)
        assertEquals("ดี  ", out.toString())
    }
    @Test fun noDoubleSpaceFullStopInUrlField() {
        english(FieldKind.URL); type("a"); c.onKey(Space); now += 200; c.onKey(Space)
        assertEquals("a  ", out.toString())
    }
    @Test fun deleteWithSelectionRemovesOnlySelection() {
        val o = FakeTextOutput("hello").apply { selStart = 1; selEnd = 3 }
        val k = KeyboardController(o, { 0L }); k.onStartInput(FieldKind.TEXT, false)
        k.onKey(Delete); assertEquals("hlo", o.toString())
    }
    @Test fun deleteRemovesWholeEmoji() {
        val o = FakeTextOutput("ok👍🏽")
        val k = KeyboardController(o, { 0L }); k.onStartInput(FieldKind.TEXT, false)
        k.onKey(Delete); assertEquals("ok", o.toString())
    }
    @Test fun deleteSendsKeyEventWhenAppGivesNoText() {
        val o = object : FakeTextOutput("abc") { override fun before(max: Int) = "" }
        val k = KeyboardController(o, { 0L }); k.onStartInput(FieldKind.TEXT, false)
        k.onKey(Delete); assertEquals(1, o.backspaces)
    }
    @Test fun symbolsAndBack() {
        c.onStartInput(FieldKind.TEXT, false)
        c.onKey(ToSymbols); assertEquals(LayoutId.NUMPAD, c.state.value.layout)
        c.onKey(MoreSymbols); assertEquals(LayoutId.SYMBOLS, c.state.value.layout)
        c.onKey(MoreSymbols); assertEquals(LayoutId.NUMPAD, c.state.value.layout)
        c.onKey(ToLetters); assertEquals(LayoutId.TH, c.state.value.layout)
    }
    @Test fun enterIsSent() {
        c.onStartInput(FieldKind.TEXT, false); c.onKey(Enter); assertEquals(1, out.enters)
    }

    @Test fun deleteRemovesLongestZwjEmojiWhole() {
        val kiss = "👩🏽‍❤️‍💋‍👨🏿"
        val out = FakeTextOutput("hello there friend $kiss")
        val k = KeyboardController(out, { 0L }); k.onStartInput(FieldKind.TEXT, false)
        k.onKey(com.kris.keyboard.layout.KeyAction.Delete)
        assertEquals("hello there friend ", out.text.toString())
    }

    @Test fun insertedEmojiIsDeletedWholeAndEndsShiftOnce() {
        val out = FakeTextOutput("Hi ")
        val k = KeyboardController(out, { 0L }); k.onStartInput(FieldKind.TEXT, false)
        k.onKey(com.kris.keyboard.layout.KeyAction.Shift)
        k.insert("👋🏽")
        assertEquals("Hi 👋🏽", out.text.toString())
        assertEquals(ShiftState.OFF, k.state.value.shift)
        k.onKey(com.kris.keyboard.layout.KeyAction.Delete)
        assertEquals("Hi ", out.text.toString())
    }
}

class SlideEditTest {
    private val out = FakeTextOutput("hello big world")
    private val c = KeyboardController(out, { 0L })

    @Test fun moveCursorLeftAndRight() {
        c.onKey(com.kris.keyboard.layout.KeyAction.MoveCursor(-3))
        assertEquals(12, out.selStart)
        c.onKey(com.kris.keyboard.layout.KeyAction.MoveCursor(1))
        assertEquals(13, out.selStart)
    }

    @Test fun slideSelectsWordsBackThenDeletes() {
        c.onKey(com.kris.keyboard.layout.KeyAction.SelectWordsBack(1))
        assertEquals(10 to 15, out.selStart to out.selEnd)
        c.onKey(com.kris.keyboard.layout.KeyAction.SelectWordsBack(2))
        assertEquals(6 to 15, out.selStart to out.selEnd)
        c.onKey(com.kris.keyboard.layout.KeyAction.SelectWordsBack(1))
        assertEquals(10 to 15, out.selStart to out.selEnd)
        c.onKey(com.kris.keyboard.layout.KeyAction.DeleteSelectedWords)
        assertEquals("hello big ", out.toString())
        assertEquals(10 to 10, out.selStart to out.selEnd)
    }

    @Test fun releaseAtZeroDeletesNothing() {
        c.onKey(com.kris.keyboard.layout.KeyAction.SelectWordsBack(1))
        c.onKey(com.kris.keyboard.layout.KeyAction.SelectWordsBack(0))
        c.onKey(com.kris.keyboard.layout.KeyAction.DeleteSelectedWords)
        assertEquals("hello big world", out.toString())
        assertEquals(15 to 15, out.selStart to out.selEnd)
    }

    @Test fun fieldThatCannotSelectStillDeletesWords() {
        val blind = object : FakeTextOutput("one two") { override fun selectBack(chars: Int) = false }
        val k = KeyboardController(blind, { 0L })
        k.onKey(com.kris.keyboard.layout.KeyAction.SelectWordsBack(1))
        k.onKey(com.kris.keyboard.layout.KeyAction.DeleteSelectedWords)
        assertEquals("one ", blind.toString())
    }

    @Test fun deleteWithoutSlideIsIgnored() {
        c.onKey(com.kris.keyboard.layout.KeyAction.DeleteSelectedWords)
        assertEquals("hello big world", out.toString())
    }
}

class ShortcutTypingTest {
    private var now = 0L
    private val out = FakeTextOutput()
    private val c = KeyboardController(out, { now }).also {
        it.shortcuts = { t -> mapOf("@@" to "me@mail.com", "addr" to "12 Example Rd.")[t.lowercase()] }
    }
    private fun type(s: String) = s.forEach { c.onKey(com.kris.keyboard.layout.KeyAction.Text(it.toString())); now += 100 }

    @Test fun spaceExpandsTrigger() {
        c.onStartInput(FieldKind.TEXT, true)
        type("mail @@"); c.onKey(com.kris.keyboard.layout.KeyAction.Space)
        assertEquals("mail me@mail.com ", out.toString())
    }

    @Test fun deleteRightAfterPutsTriggerBack() {
        c.onStartInput(FieldKind.TEXT, true)
        type("addr"); c.onKey(com.kris.keyboard.layout.KeyAction.Space)
        c.onKey(com.kris.keyboard.layout.KeyAction.Delete)
        assertEquals("addr", out.toString())
        c.onKey(com.kris.keyboard.layout.KeyAction.Space)
        assertEquals("addr ", out.toString())
    }

    @Test fun notInsideAWord() {
        c.onStartInput(FieldKind.TEXT, true)
        type("xaddr"); c.onKey(com.kris.keyboard.layout.KeyAction.Space)
        assertEquals("xaddr ", out.toString())
    }

    @Test fun neverInPasswordFields() {
        c.onStartInput(FieldKind.PASSWORD, true)
        type("@@"); c.onKey(com.kris.keyboard.layout.KeyAction.Space)
        assertEquals("@@ ", out.toString())
    }

    @Test fun worksInEmailFields() {
        c.onStartInput(FieldKind.EMAIL, true)
        type("@@"); c.onKey(com.kris.keyboard.layout.KeyAction.Space)
        assertEquals("me@mail.com ", out.toString())
    }

    @Test fun offeredAsSuggestionAndPicked() {
        c.onStartInput(FieldKind.TEXT, true)
        type("@@")
        assertEquals("me@mail.com", c.shortcutHere())
        c.pickShortcut()
        assertEquals("me@mail.com ", out.toString())
        assertEquals(null, c.shortcutHere())
    }
}

class StartLanguageTest {
    private val out = FakeTextOutput()
    private val c = KeyboardController(out, { 0L })

    @Test fun newFieldStartsInEnglish() {
        c.onStartInput(FieldKind.TEXT, true, lang = Lang.EN)
        assertEquals(Lang.EN, c.state.value.lang)
        c.onKey(com.kris.keyboard.layout.KeyAction.SwitchLanguage)
        assertEquals(Lang.TH, c.state.value.lang)
        c.onStartInput(FieldKind.TEXT, true, lang = Lang.EN)
        assertEquals(Lang.EN, c.state.value.lang)
        assertEquals(com.kris.keyboard.layout.LayoutId.EN_SHIFT, c.state.value.layout)
    }

    @Test fun restartKeepsTheLanguage() {
        c.onStartInput(FieldKind.TEXT, true, lang = Lang.EN)
        c.onKey(com.kris.keyboard.layout.KeyAction.SwitchLanguage)
        c.onStartInput(FieldKind.TEXT, false)
        assertEquals(Lang.TH, c.state.value.lang)
    }
}
