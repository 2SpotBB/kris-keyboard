package com.kris.keyboard.suggest

import com.kris.keyboard.ime.Lang
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionEngineTest {
    private val th = Dictionary(sequenceOf("ประชุม" to 9, "ประชาชน" to 8, "ประชุมใหญ่" to 3, "พรุ่งนี้" to 7, "ไป" to 6))
    private val en = Dictionary(sequenceOf("the" to 9, "meeting" to 8, "meet" to 7, "meetup" to 2, "hello" to 5))
    private val user = UserWords(null)
    private fun engine(t: Dictionary = th, e: Dictionary = en) =
        SuggestionEngine(t, e, user, ThaiSegmenter(t), Corrector(t, e, emptyMap(), user))

    @Test fun splitPeelsThaiWords() = assertEquals(listOf("พรุ่งนี้", "ไป", "ประชุม"), engine().split("พรุ่งนี้ไปประชุม"))
    @Test fun splitKeepsEnglishWhole() = assertEquals(listOf("meeting"), engine().split("meeting"))
    @Test fun englishCompletions() = assertEquals(listOf("meeting", "meet", "meetup"), engine().suggest("See you at the mee", Lang.EN).words)
    @Test fun capitalisedStaysCapitalised() = assertEquals("Meeting", engine().suggest("Mee", Lang.EN).words[0])
    @Test fun thaiCompletionsUseSegmenter() =
        assertEquals(listOf("ประชุม", "ประชุมใหญ่"), engine().suggest("พรุ่งนี้ประชุ", Lang.TH).words)
    @Test fun nextWordAfterSpace() {
        user.learn("you", "thank"); user.learn("you", "thank")
        assertEquals(listOf("you"), engine().suggest("thank ", Lang.EN).words)
    }
    @Test fun correctionShownWhenNoCompletion() {
        val s = engine().suggest("hellp", Lang.EN)
        assertEquals("hello", s.correction); assertEquals("hello", s.words[0])
    }
    @Test fun noCorrectionWhilePrefixIsValid() = assertEquals(null, engine().suggest("mee", Lang.EN).correction)
    @Test fun userWordsRankHigher() {
        repeat(5) { user.learn("meetup", null) }
        assertEquals("meetup", engine().suggest("mee", Lang.EN).words[0])
    }
    @Test fun userOnlyWordsAreSuggested() {
        user.learn("KPMG", null); assertEquals(listOf("KPMG"), engine().suggest("KP", Lang.EN).words)
    }
    @Test fun fastOnFullDictionaries() {
        val t = DictionaryLoader.load(File("src/main/assets/dict/th.tsv").inputStream())
        val e = DictionaryLoader.load(File("src/main/assets/dict/en.tsv").inputStream())
        val eng = engine(t, e)
        eng.suggest("พรุ่งนี้ประชุ", Lang.TH); eng.suggest("con", Lang.EN)
        val start = System.nanoTime()
        repeat(50) { eng.suggest("พรุ่งนี้ประชุ", Lang.TH); eng.suggest("I will be in the con", Lang.EN) }
        val ms = (System.nanoTime() - start) / 1e6 / 100
        assertTrue("took $ms ms", ms < 5)
    }
}
