package com.kris.keyboard.suggest

import com.kris.keyboard.ime.Lang
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Autocorrect measured on generated typos of the most common words, against the real word lists. */
class AutocorrectQualityTest {
    private companion object {
        val th = EvalKit.th; val en = EvalKit.en
        val engine = EvalKit.engine(UserWords(null))
        fun words(d: Dictionary, n: Int, minLen: Int) = (0 until d.size).asSequence().map(d::wordAt)
            .filter { it.length >= minLen && it.all(Char::isLetter) }.take(n).toList()
        val enWords = words(en, 2000, 4)
        val thWords = words(th, 2000, 3)
    }

    private fun typos(w: String, r: Random): List<Pair<String, String>> {
        val cps = w.map(Char::toString)
        val out = mutableListOf<Pair<String, String>>()
        val i = r.nextInt(cps.size)
        Neighbours.of(cps[i]).randomOrNull(r)?.let { n -> out += "neighbour" to cps.toMutableList().also { it[i] = n }.joinToString("") }
        if (cps.size > 3) out += "missing" to cps.toMutableList().also { it.removeAt(1 + r.nextInt(cps.size - 1)) }.joinToString("")
        Neighbours.of(cps[i]).randomOrNull(r)?.let { n -> out += "extra" to cps.toMutableList().also { it.add(i, n) }.joinToString("") }
        if (cps.size > 2) { val j = r.nextInt(cps.size - 1); out += "swap" to cps.toMutableList().also { val t = it[j]; it[j] = it[j + 1]; it[j + 1] = t }.joinToString("") }
        return out
    }

    /** kind → (fixed %, wrong %). Typos that are themselves dictionary words are skipped. */
    private fun measure(lang: Lang, ws: List<String>): Map<String, Pair<Int, Int>> {
        val d = if (lang == Lang.EN) en else th
        val r = Random(7)
        val n = HashMap<String, IntArray>()
        for (w in ws) for ((kind, t) in typos(w, r)) {
            if (d.contains(t)) continue
            val s = n.getOrPut(kind) { IntArray(3) }
            // Thai fixes the tail of a run; judge the whole run after the fix.
            val f = engine.finished(t, lang)
            when (f?.replacement?.let { t.dropLast(f.target.length) + it }) { w -> s[0]++; null -> s[2]++; else -> s[1]++ }
        }
        return n.mapValues { (_, s) -> val tot = s.sum(); (100 * s[0] / tot) to (100 * s[1] / tot) }
            .also { println("$lang $it") }
    }

    // Before this rewrite: English missing/extra letters 0% fixed; Thai about 6% of any kind.
    @Test fun englishFixesEveryKindOfTypo() {
        measure(Lang.EN, enWords).forEach { (kind, fw) ->
            if (kind == "missing") {      // ambiguous by nature (fot: for or foot?) — be careful, not eager
                assertTrue("$kind fixed ${fw.first}%", fw.first >= 25)
                assertTrue("$kind wrong ${fw.second}%", fw.second <= 10)
            } else {
                assertTrue("$kind fixed ${fw.first}%", fw.first >= 80)
                assertTrue("$kind wrong ${fw.second}%", fw.second <= 2)
            }
        }
    }

    @Test fun thaiFixesTyposWithoutBreakingWords() {
        measure(Lang.TH, thWords).forEach { (kind, fw) ->
            assertTrue("$kind fixed ${fw.first}%", fw.first >= if (kind == "missing") 25 else 50)
            assertTrue("$kind wrong ${fw.second}%", fw.second <= if (kind == "missing") 14 else 8)   // single words, no context to help
        }
    }

    @Test fun correctWordsAreNeverChanged() {
        assertEquals(emptyList<String>(), enWords.filter { it != "dont" && engine.finished(it, Lang.EN)?.replacement != null })
        assertEquals(emptyList<String>(), thWords.filter { engine.finished(it, Lang.TH)?.replacement != null })
    }

    @Test fun kriscasesAreFixed() {
        val cases = mapOf("autocorrc" to "autocorrect", "keybaord" to "keyboard",
            "becuase" to "because", "tomorow" to "tomorrow", "realy" to "really", "thnaks" to "thanks", "waht" to "what")
        cases.forEach { (t, w) -> assertEquals(t, w, engine.finished(t, Lang.EN)?.replacement) }
    }

    @Test fun unsureGuessStillShowsInTheStrip() {
        assertEquals("autocorrect", engine.suggest("autocorrc", Lang.EN).correction)
        assertEquals("please", engine.suggest("pleae", Lang.EN).correction)   // not sure enough to replace on its own
        assertEquals("keyboard", engine.suggest("keybaord", Lang.EN).correction)
    }

    @Test fun fastEnough() {
        val t = System.nanoTime()
        val sample = enWords.take(300).map { it.dropLast(1) + "q" } + thWords.take(300).map { it + "ฆ" }
        sample.forEachIndexed { i, s -> engine.finished(s, if (i < 300) Lang.EN else Lang.TH) }
        val avgMs = (System.nanoTime() - t) / 1e6 / sample.size
        println("TIMING average $avgMs ms")
        assertTrue("average $avgMs ms", avgMs < 10)
    }
}
