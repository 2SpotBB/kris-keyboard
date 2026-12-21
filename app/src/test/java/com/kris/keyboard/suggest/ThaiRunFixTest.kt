package com.kris.keyboard.suggest

import com.kris.keyboard.ime.Lang
import java.io.DataInputStream
import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unspaced Thai runs with more than one typo, on the real dictionary and word pairs. */
class ThaiRunFixTest {
    private companion object {
        val th = DictionaryLoader.load(File("src/main/assets/dict/th.tsv").inputStream())
        val thMis = DictionaryLoader.loadMap(File("src/main/assets/dict/th_misspell.tsv").inputStream())
        val pairs = WordPairs.load(File("src/main/assets/dict/th_pairs.bin").inputStream(), th)
        fun engine(): SuggestionEngine {
            val u = UserWords(null)
            return SuggestionEngine(th, th, u, ThaiSegmenter(th), Corrector(th, th, thMis, u, pairs = pairs), pairs)
        }
        val common: List<Pair<String, String>> = run {
            val d = DataInputStream(File("src/main/assets/dict/th_pairs.bin").inputStream().buffered())
            val n = d.readInt()
            val all = ArrayList<Triple<Int, Int, Int>>(n)
            repeat(n) { all += Triple(d.readInt(), d.readInt(), d.readUnsignedShort()) }
            all.sortedByDescending { it.third }.map { th.wordAt(it.first) to th.wordAt(it.second) }
                .filter { (a, b) -> a.length >= 2 && b.length >= 3 && a.all(Char::isLetter) && b.all(Char::isLetter) }.take(1200)
        }
    }

    /** The whole run after the keyboard's fix (or unchanged). */
    private fun fixed(run: String, e: SuggestionEngine = engine()): String {
        val f = e.finished(run, Lang.TH) ?: return run
        return f.replacement?.let { run.dropLast(f.target.length) + it } ?: run
    }

    // Kris, 21 Dec: typed with ว for ง and ิ for อ in one unspaced run; nothing was fixed.
    @Test fun twoSlipsInOneRunAreBothFixed() = assertEquals("แล้วส่งมาให้หน่อย", fixed("แล้วส่วมาให้หนิ่ย"))
    @Test fun twoSlipsWithTheMarksInTypedOrder() = assertEquals("แล้วส่งมาให้หน่อย", fixed("แล้วส่วมาให้หน่ิย"))
    @Test fun slipOntoTheStartOfAnotherWordIsFixedByItsNeighbours() =
        assertEquals("แล้วส่งมาให้หน่อย", fixed("แล้วส่วมาให้หน่อย"))   // was "แล้วส่วนให้หน่อย": dropped มา
    @Test fun slipAtTheEndOfTheRun() = assertEquals("แล้วส่งมาให้หน่อย", fixed("แล้วส่งมาให้หนิ่ย"))
    @Test fun correctRunIsLeftAlone() = assertEquals("แล้วส่งมาให้หน่อย", fixed("แล้วส่งมาให้หน่อย"))
    @Test fun realWordCutShortIsNotTurnedIntoAnother() = assertEquals("ส่ว", fixed("ส่ว"))

    @Test fun learnsTheCorrectedWords() {
        val f = engine().finished("แล้วส่วมาให้หนิ่ย", Lang.TH)!!
        assertEquals(listOf("แล้ว", "ส่ง", "มา", "ให้", "หน่อย"), f.learn)
    }

    private fun slip(w: String, r: Random): String {
        val cps = w.map(Char::toString).toMutableList()
        val i = r.nextInt(cps.size)
        Neighbours.of(cps[i]).randomOrNull(r)?.let { cps[i] = it }
        return cps.joinToString("")
    }

    @Test fun twoTypoRunsQualityAndSpeed() {
        val e = engine()
        val r = Random(5)
        var n = 0; var both = 0; var wrong = 0
        val t0 = System.nanoTime()
        for (k in 0 until 600) {
            val (a, b) = common[r.nextInt(common.size)]
            val (c, d) = common[r.nextInt(common.size)]
            val tb = slip(b, r); val td = slip(d, r)
            if (tb == b || td == d || th.contains(tb) || th.contains(td)) continue
            val want = a + b + c + d
            val run = a + tb + c + td
            n++
            val got = fixed(run, e)
            if (got == want) both++ else if (got != run && !want.startsWith(got.take(a.length + b.length)) && !got.endsWith(c + d)) wrong++
        }
        val ms = (System.nanoTime() - t0) / 1_000_000.0 / n
        println("two-typo runs: n=$n both=${100 * both / n}% wrong=${100 * wrong / n}% ${"%.1f".format(ms)} ms/run")
        assertTrue("both fixed ${100 * both / n}%", 100 * both / n >= 25)
        assertTrue("wrong ${100 * wrong / n}%", 100 * wrong / n <= 5)
        assertTrue("$ms ms per run", ms < 40)
    }
}
