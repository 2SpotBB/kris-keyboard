package com.kris.keyboard.ime

import com.kris.keyboard.layout.KeyAction.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Typing scenarios against the real bundled word lists. */
class RealDictionaryTypingTest {
    private val kit: Pair<com.kris.keyboard.suggest.TypingAssist, com.kris.keyboard.suggest.UserWords> = com.kris.keyboard.suggest.EvalKit.assist()
    private val user = kit.component2()
    private val assist: com.kris.keyboard.suggest.TypingAssist = kit.component1()
    private val out = FakeTextOutput()
    private val c = KeyboardController(out, { 0L }, assist = assist)
    private fun type(s: String) = s.forEach { c.onKey(Text(it.toString())) }
    private fun thai(s: String): String { c.onStartInput(FieldKind.TEXT, false); type(s); c.onKey(Space); return out.toString() }
    private fun english(s: String): String {
        c.onStartInput(FieldKind.TEXT, false); c.onKey(SwitchLanguage); type(s); c.onKey(Space); return out.toString()
    }

    @Test fun brandAndLoanwordsLeftAlone() {
        for (w in listOf("ลาซาด้า", "มีตติ้ง", "ถ่านไฟแช็ก", "ช้อปปี้", "เฟซบุ๊ก")) {
            out.text.clear(); out.selStart = 0; out.selEnd = 0
            assertEquals(w, thai(w).trimEnd())
        }
    }
    @Test fun misspellingsThatAreAlsoInTheWordListAreFixed() {
        assertEquals("โอกาส ", thai("โอกาศ"))
    }
    @Test fun misspellingThatIsAPrefixIsFixed() {
        assertEquals("สถานการณ์ ", thai("สถานการ"))
    }
    @Test fun commonEnglishTyposFixed() {
        assertEquals("the ", english("teh"))
    }
    @Test fun recieveFixed() = assertEquals("receive ", english("recieve"))
    @Test fun acronymsLeftAlone() = assertEquals("PIMS ", english("PIMS"))
    @Test fun restoredWordIsLearnedAndFixIsNot() {
        english("hellp"); c.onKey(Delete)
        assertEquals(com.kris.keyboard.suggest.UserWords.TRUSTED, user.count("hellp")); assertEquals(0, user.count("hello"))
    }
    @Test fun thaiRunTeachesItsWords() {
        thai("ไปประชุมพรุ่งนี้")
        assertTrue(user.count("ประชุม") >= 1); assertTrue(user.count("พรุ่งนี้") >= 1)
    }
    @Test fun markLedFragmentsNotLearned() {
        thai("ลาซาด้า"); assertEquals(0, user.count("้า")); assertEquals(0, user.count("ด้า"))
    }
    @Test fun instantReorderRespectsSwitch() {
        assist.autocorrect = false; c.onStartInput(FieldKind.TEXT, false); type("ก\u0E48\u0E34")
        assertEquals("ก\u0E48\u0E34", out.toString())
    }

    @Test fun typoInTheMiddleOfAnUnspacedThaiSentenceIsFixed() {
        assertEquals("วันนี้ประชาชนมาเยอะ ", thai("วันนี้ประชาขนมาเยอะ"))
    }

    @Test fun deleteUndoesAMidSentenceFix() {
        thai("วันนี้ประชาขนมาเยอะ")
        c.onKey(Delete)
        assertEquals("วันนี้ประชาขนมาเยอะ", out.toString())
    }

    @Test fun shortWordIsFixedWhenTheWordBeforeSettlesIt() {
        // น่ง is one slip from ส่ง, นั่ง and นิ่ง; after ฉัน the corpus pairs make นั่ง the clear choice.
        assertEquals("ฉันนั่ง ", thai("ฉันน่ง"))
    }

    @Test fun krisSentenceIsFixedByContext() {
        assertEquals("วันนี้นั่งทำโปรแกรม ", thai("วันนี้น่งทำโปรแกรม"))
    }

    @Test fun thaiNextWordsComeFromTheCorpus() {
        c.onStartInput(FieldKind.TEXT, false); type("นั่ง"); c.onKey(Space)
        assertTrue(assist.suggest(out.textBeforeCursor(64), Lang.TH).words.isNotEmpty())
    }
}
