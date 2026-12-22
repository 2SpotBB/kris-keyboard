package com.kris.keyboard.suggest

import android.content.Context
import java.io.File

/** Dictionaries and learned words, loaded once per process and shared by the keyboard and Settings. */
object AssistHolder {
    @Volatile private var assist: TypingAssist? = null
    @Volatile private var words: UserWords? = null

    fun userWords(context: Context): UserWords = words ?: synchronized(this) {
        words ?: UserWords(File(context.applicationContext.filesDir, "user_words.tsv")).also { words = it }
    }

    /** Slow (reads ~2 MB of word lists): call off the main thread. */
    fun load(context: Context): TypingAssist = assist ?: synchronized(this) {
        assist ?: run {
            val am = context.applicationContext.assets
            fun model(lang: String) = am.open("dict/${lang}_lm.tsv").use { w -> am.open("dict/${lang}_pairs.bin").use { p -> LanguageModel.load(w, p) } }
            val thModel = model("th"); val enModel = model("en")
            val th = thModel.dictionary(); val en = enModel.dictionary()
            val misspell = am.open("dict/th_misspell.tsv").use(DictionaryLoader::loadMap)
            val misspellEn = am.open("dict/en_misspell.tsv").use(DictionaryLoader::loadMap)
            val never = am.open("dict/never_suggest.txt").bufferedReader().readText().split(Regex("\\s+")).toSet()
            val user = userWords(context)
            TypingAssist(SuggestionEngine(th, en, user, ThaiSegmenter(th), thModel, enModel, misspell, misspellEn, never).also { engine ->
                // Once: older versions saved every missed typo as a word, which stopped it ever being corrected.
                val done = File(context.applicationContext.filesDir, "words_cleaned_v1")
                if (!done.exists()) runCatching { engine.cleanUserWords(); user.save(); done.createNewFile() }
            }, user)
        }.also { assist = it }
    }
}
