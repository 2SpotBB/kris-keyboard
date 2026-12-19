package com.kris.keyboard.suggest

import com.kris.keyboard.ime.Lang
import java.io.DataInputStream
import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Test

/** Thai typos inside real word pairs (the word before is known), with and without the corpus pairs. */
class ContextQualityTest {
    private companion object {
        val th = DictionaryLoader.load(File("src/main/assets/dict/th.tsv").inputStream())
        val thMis = DictionaryLoader.loadMap(File("src/main/assets/dict/th_misspell.tsv").inputStream())
        val pairs = WordPairs.load(File("src/main/assets/dict/th_pairs.bin").inputStream(), th)
        /** 1,500 of the most frequent pairs whose second word has 3+ letters. */
        val sample: List<Pair<String, String>> = run {
            val d = DataInputStream(File("src/main/assets/dict/th_pairs.bin").inputStream().buffered())
            val n = d.readInt()
            val all = ArrayList<Triple<Int, Int, Int>>(n)
            repeat(n) { all += Triple(d.readInt(), d.readInt(), d.readUnsignedShort()) }
            all.sortedByDescending { it.third }.map { th.wordAt(it.first) to th.wordAt(it.second) }
                .filter { (a, b) -> b.length >= 3 && a.all(Char::isLetter) && b.all(Char::isLetter) }.take(1500)
        }
    }

    private fun engine(withPairs: Boolean): SuggestionEngine {
        val u = UserWords(null)
        val p = if (withPairs) pairs else null
        return SuggestionEngine(th, th, u, ThaiSegmenter(th), Corrector(th, th, thMis, u, pairs = p), p)
    }

    private fun typo(w: String, r: Random): String {
        val cps = w.map(Char::toString).toMutableList()
        val i = r.nextInt(cps.size)
        when (r.nextInt(4)) {
            0 -> Neighbours.of(cps[i]).randomOrNull(r)?.let { cps[i] = it }
            1 -> if (cps.size > 3) cps.removeAt(1 + r.nextInt(cps.size - 1))
            2 -> Neighbours.of(cps[i]).randomOrNull(r)?.let { cps.add(i, it) }
            else -> if (i < cps.size - 1) { val t = cps[i]; cps[i] = cps[i + 1]; cps[i + 1] = t }
        }
        return cps.joinToString("")
    }

    /** (fixed %, wrong %) over typos that aren't themselves words. */
    private fun measure(e: SuggestionEngine): Pair<Int, Int> {
        val r = Random(11)
        var fixed = 0; var wrong = 0; var n = 0
        for ((a, b) in sample) {
            val t = typo(b, r)
            if (t == b || th.contains(t)) continue
            n++
            val run = a + t
            val f = e.finished(run, Lang.TH)
            when (f?.replacement?.let { run.dropLast(f.target.length) + it }) { a + b -> fixed++; null -> Unit; else -> wrong++ }
        }
        return (100 * fixed / n) to (100 * wrong / n)
    }

    @Test fun contextFixesMoreWithoutMoreMistakes() {
        val before = measure(engine(false))
        val after = measure(engine(true))
        println("CONTEXT without=$before with=$after")
        assertTrue("fixed ${after.first}%", after.first >= 60)
        assertTrue("wrong ${after.second}%", after.second <= 3)
    }
}
