package com.kris.keyboard.suggest

import com.kris.keyboard.ime.Lang

/** What the keyboard controller needs from suggestions, autocorrect and learning. */
class TypingAssist(private val engine: SuggestionEngine, private val user: UserWords) {
    @Volatile var autocorrect: Boolean = true
    fun suggest(before: String, lang: Lang): Suggestions = engine.suggest(before, lang)
    fun learn(word: String, previous: String?) = user.learn(word, previous)
    fun unlearn(word: String) = user.unlearn(word)
    fun piece(before: String, lang: Lang): String = engine.piece(before, lang)
    fun finished(before: String, lang: Lang): Finished? = engine.finished(before, lang)
}
