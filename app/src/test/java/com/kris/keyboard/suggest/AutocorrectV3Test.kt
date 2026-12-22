package com.kris.keyboard.suggest

import com.kris.keyboard.ime.FakeTextOutput
import com.kris.keyboard.ime.FieldKind
import com.kris.keyboard.ime.KeyboardController
import com.kris.keyboard.ime.Lang
import com.kris.keyboard.layout.KeyAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shipped language model, driven through the real keyboard controller. */
class AutocorrectV3Test {
    private val kit = EvalKit.assist()
    private val user = kit.second
    private fun type(text: String, lang: Lang, live: Boolean = false, end: Boolean = true): String {
        val out = FakeTextOutput()
        val c = KeyboardController(out, { 0L }, assist = kit.first)
        c.onStartInput(FieldKind.TEXT, false, lang = lang)
        for (ch in text) {
            c.onKey(if (ch == ' ') KeyAction.Space else KeyAction.Text(ch.toString()))
            if (live) c.findSettled()?.let(c::applySettled)
        }
        if (end) c.onKey(KeyAction.Space)
        return out.toString().trim()
    }
    private fun th(t: String) = type(t, Lang.TH)
    private fun en(t: String) = type(t, Lang.EN)

    @Test fun krisThaiCases() {
        assertEquals("แล้วส่งมาให้หน่อย", th("แล้วส่วมาให้หนิ่ย"))
        assertEquals("แล้วส่งมาให้หน่อย", th("แล้วส่วมาให้หน่อย"))
        assertEquals("ฉันนั่งทำงาน", th("ฉันน่งทำงาน"))
    }
    @Test fun threeSlipsInTwoShortWords() {
        assertEquals("ลองถามมันดู ควรสั่ง", th("ลองถามมันดู คสรสั้ว"))
        assertEquals("ควรสั่ง", th("ควรสั้ว")); assertEquals("สั่ง", th("สั้ง"))
    }
    @Test fun stripOffersTheWholeFixAndTapReplacesIt() {
        val out = FakeTextOutput(); val c = KeyboardController(out, { 0L }, assist = kit.first)
        c.onStartInput(FieldKind.TEXT, false, lang = Lang.TH)
        "คสรสั้ว".forEach { c.onKey(KeyAction.Text(it.toString())) }
        assertEquals("ควรสั่ง", c.suggestions().words.first())
        c.pickSuggestion("ควรสั่ง"); assertEquals("ควรสั่ง", out.toString())
    }
    @Test fun longRunsAreNotDamaged() = listOf(
        "ใกล้สิ้นปีตำรวจเขาจะขยันหน่อยครับทำยอด", "รอที่จะพบกับรอยยิ้มของคุณ", "ปิดเทอมใหญ่นี้มีที่ฝึกงานรึยัง",
        "ตะลึงกับเวทีและธีมงานสุดอลังการ", "ครัวปิดเที่ยงคืน", "โอนพร้อมเพย์ให้หน่อย", "ปตท", "แล้วส่งมาให้หน่อย",
    ).forEach { assertEquals(it, th(it)); assertEquals(it, type(it, Lang.TH, live = true)) }

    @Test fun aMissedTypoIsNotLearnedAsAWord() {
        repeat(2) { user.learn("meetign", null) }                    // what older versions stored
        assertEquals("the meeting", en("the meetign"))
    }
    @Test fun oldLearnedTyposAreCleanedButNamesStay() {
        repeat(5) { user.learn("meetign", null); user.learn("Nalamwong", null) }
        EvalKit.engine(user).cleanUserWords()
        assertEquals(0, user.count("meetign")); assertEquals(5, user.count("Nalamwong"))
    }
    @Test fun undoneCorrectionIsRespectedFromThenOn() {
        val out = FakeTextOutput(); val c = KeyboardController(out, { 0L }, assist = kit.first)
        c.onStartInput(FieldKind.TEXT, false, lang = Lang.EN)
        "meetign".forEach { c.onKey(KeyAction.Text(it.toString())) }
        c.onKey(KeyAction.Space); assertEquals("meeting ", out.toString())
        c.onKey(KeyAction.Delete); assertEquals("meetign", out.toString())
        assertEquals("meetign", en("meetign"))
    }
    @Test fun previousWordDecides() {
        assertEquals("see you tomorrow", en("see yiu tomorow"))
        assertEquals("I don't know", en("I dont knoe"))
        assertEquals("the government", en("the goverment"))
        assertEquals("their", en("thier")); assertEquals("receive", en("recieve"))
    }
    @Test fun goodEnglishIsLeftAlone() = listOf("form follows function", "I will send the file from my phone",
        "KPMG", "please review the design doc before lunch", "it was a quiet night").forEach { assertEquals(it, en(it)) }

    @Test fun fixedWhileStillTyping() =
        assertEquals("แล้วส่งมาให้หน่อย", type("แล้วส่วมาให้หน่อย", Lang.TH, live = true, end = false))

    @Test fun nothingIsTurnedIntoARudeWord() {
        val e = EvalKit.engine(UserWords(null))
        listOf("shitr" to Lang.EN, "fucj" to Lang.EN, "duck" to Lang.EN, "เกยื" to Lang.TH, "ควบ" to Lang.TH).forEach { (t, l) ->
            assertTrue(t, e.finished(t, l)?.replacement !in EvalKit.never)
        }
    }
}
