package com.kris.keyboard.suggest

import com.kris.keyboard.ime.Lang

/** What the keyboard controller needs from suggestions, autocorrect and learning. */
class TypingAssist(private val engine: SuggestionEngine, private val user: UserWords) {
    @Volatile var autocorrect: Boolean = true
    fun suggest(before: String, lang: Lang): Suggestions = engine.suggest(before, lang)
    fun learn(word: String, previous: String?) = user.learn(word, previous)
    /** Kris undid a correction: keep his spelling from now on. */
    fun trust(word: String) = user.trust(word)
    fun unlearn(word: String) = user.unlearn(word)
    fun piece(before: String, lang: Lang): String = engine.piece(before, lang)
    fun finished(before: String, lang: Lang): Finished? = engine.finished(before, lang)
    fun settled(before: String): Finished? = engine.settled(before)
    /** [token] broken into words: Thai by the dictionary, anything else as one word. */
    fun split(token: String): List<String> = engine.split(token)
}
