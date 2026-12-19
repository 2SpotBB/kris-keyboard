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
            val th = am.open("dict/th.tsv").use(DictionaryLoader::load)
            val en = am.open("dict/en.tsv").use(DictionaryLoader::load)
            val misspell = am.open("dict/th_misspell.tsv").use(DictionaryLoader::loadMap)
            val misspellEn = am.open("dict/en_misspell.tsv").use(DictionaryLoader::loadMap)
            val pairs = runCatching { am.open("dict/th_pairs.bin").use { WordPairs.load(it, th) } }.getOrNull()
            val user = userWords(context)
            TypingAssist(SuggestionEngine(th, en, user, ThaiSegmenter(th), Corrector(th, en, misspell, user, misspellEn = misspellEn, pairs = pairs), pairs), user)
        }.also { assist = it }
    }
}
