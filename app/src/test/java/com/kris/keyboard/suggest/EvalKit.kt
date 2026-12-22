package com.kris.keyboard.suggest

import java.io.File

/** The shipped word lists and models, loaded once for tests. */
object EvalKit {
    private fun f(n: String) = File("src/main/assets/dict/$n").inputStream()
    val thM = LanguageModel.load(f("th_lm.tsv"), f("th_pairs.bin")); val enM = LanguageModel.load(f("en_lm.tsv"), f("en_pairs.bin"))
    val th = thM.dictionary(); val en = enM.dictionary()
    val never = File("src/main/assets/dict/never_suggest.txt").readText().split(Regex("\\s+")).toSet()
    private val plain = Decoder(thM, UserWords(null), true)
    fun allKnown(g: String, l: com.kris.keyboard.ime.Lang) = if (l == com.kris.keyboard.ime.Lang.EN) (enM.id(g).let { it >= 0 && it < 25000 }) else plain.plain(g, null).parts.all { it.known && thM.logp(thM.id(it.word)) > -14 }
    fun assist(): Pair<TypingAssist, UserWords> {
        val u = UserWords(null)
        return TypingAssist(engine(u), u) to u
    }
    fun engine(u: UserWords) = SuggestionEngine(th, en, u, ThaiSegmenter(th), thM, enM, DictionaryLoader.loadMap(f("th_misspell.tsv")),
            DictionaryLoader.loadMap(f("en_misspell.tsv")), never)
}
