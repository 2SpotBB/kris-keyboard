package com.kris.keyboard.suggest

import com.kris.keyboard.ime.*
import com.kris.keyboard.layout.KeyAction
import java.io.File
import kotlin.random.Random
import org.junit.Test

/**
 * Accuracy on real chat text, for tuning: put dev_th.txt, dev_en.txt (one message a line) in the folder named by
 * KKB_EVAL and run with -i. Does nothing otherwise.
 */
class RealTextEval {
    private val DIR = File(System.getenv("KKB_EVAL") ?: "/nonexistent")
    private fun typo(w: String, r: Random): String {
        val c = w.toMutableList(); val i = r.nextInt(c.size)
        val nb = Neighbours.of(c[i].lowercase()).filter { it.length == 1 }.sorted()
        when (r.nextInt(100)) {
            in 0..54 -> if (nb.isNotEmpty()) c[i] = nb.random(r)[0]
            in 55..69 -> if (c.size > 2) c.removeAt(i)
            in 70..84 -> if (nb.isNotEmpty()) c.add(i + r.nextInt(2), nb.random(r)[0])
            else -> if (i < c.size - 1) { val t = c[i]; c[i] = c[i + 1]; c[i + 1] = t }
        }
        return c.joinToString("")
    }
    private var quiet = false; private var liveMax = 0L
    private val live = File(DIR, "live").exists(); private val send = File("/tmp/corp/send").exists()
    private fun run(file: String, lang: Lang, rate: Int) {
        val f = File(DIR, file); if (!f.exists()) return
        val (assist, _) = EvalKit.assist()
        val seg = ThaiSegmenter(EvalKit.th)
        val r = Random(17)
        var typos = 0; var fixed = 0; var left = 0; var worse = 0; var cleanChanged = 0; var cleanTokens = 0; var ns = 0L; var fin = 0; var real = 0; val exR = ArrayList<String>()
        val exW = ArrayList<String>(); val exC = ArrayList<String>(); val exL = ArrayList<String>()
        for (s in f.readLines()) {
            val out = FakeTextOutput(); val c = KeyboardController(out, { 0L }, assist = assist)
            c.onStartInput(FieldKind.TEXT, false, lang = lang)
            val want = s.split(' ').filter { it.isNotEmpty() }
            for (tok in want) {
                var typed = tok
                if (r.nextInt(100) < rate) {
                    if (lang == Lang.EN) { if (tok.trim(',', '\'').length >= 3) typed = typo(tok.trim(',', '\''), r) }
                    else {
                        val parts = seg.split2(tok)
                        val k = parts.indices.filter { parts[it].length >= 2 }.randomOrNull(r)
                        if (k != null) typed = parts.toMutableList().also { it[k] = typo(it[k], r) }.joinToString("")
                    }
                }
                val goal = if (lang == Lang.EN) tok.trim(',', '\'') else tok
                val before = out.toString()
                typed.forEach { ch -> c.onKey(KeyAction.Text(ch.toString())); if (live) { val t0 = System.nanoTime(); c.findSettled()?.let(c::applySettled); liveMax = maxOf(liveMax, System.nanoTime() - t0) } }
                val raw = before + typed
                val t = System.nanoTime(); if (send) c.insert(" ") else c.onKey(KeyAction.Space); ns += System.nanoTime() - t; fin++
                fun norm(x: String) = x.trim(' ', ',', '\'').lowercase().replace("'", "")
                val got = norm(out.toString().removePrefix(before)); val g = norm(goal); val ty = norm(raw.removePrefix(before))
                if (ty != g) { typos++; if (got == g) fixed++ else if (got == ty) { left++; exL += "$ty<$g" } else { worse++; exW += "$ty->$got<$g" } }
                else { cleanTokens++; if (got != g) { cleanChanged++; exC += "$g->$got"; if (EvalKit.allKnown(g, lang)) { real++; exR += "$g->$got" } } }
            }
        }
        println("EVAL $file typos=$typos fixed=${100.0 * fixed / typos}% left=${100.0 * left / typos}% wrong=${100.0 * worse / typos}% | clean=$cleanTokens changed=${100.0 * cleanChanged / cleanTokens}% goodwords=$real | ${ns / 1e6 / fin} ms livemax=${liveMax/1e6}")
        if (quiet) return
        println("EVALX good: " + exR)
        val q = Random(4)
        println("EVALX left: " + exL.shuffled(q).take(40)); println("EVALX wrong: " + exW.shuffled(q).take(30)); println("EVALX clean: " + exC.shuffled(q).take(60))
    }
    @Test fun all() {
        val set = File(DIR, "which").takeIf { it.exists() }?.readText()?.trim() ?: "dev"
        run("${set}_th.txt", Lang.TH, 35); run("${set}_en.txt", Lang.EN, 20)
    }
}

private fun ThaiSegmenter.split2(run: String): List<String> {
    val out = ArrayList<String>(); var p = 0
    while (p < run.length) { val w = firstWord(run.substring(p)); val n = w?.length ?: 1; out += run.substring(p, p + n); p += n }
    return out
}

