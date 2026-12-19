package com.kris.keyboard.suggest

import com.kris.keyboard.ime.Lang
import kotlin.math.ln

/** Ranked words for the strip (most likely first) and, when the typed word looks wrong, its [correction]. */
data class Suggestions(val words: List<String>, val correction: String? = null, val piece: String = "") {
    companion object { val NONE = Suggestions(emptyList()) }
}

class SuggestionEngine(
    private val th: Dictionary,
    private val en: Dictionary,
    private val user: UserWords,
    private val segmenter: ThaiSegmenter,
    private val corrector: Corrector,
) {
    private fun score(dict: Dictionary, w: String): Double {
        val r = dict.rank(w)
        val base = if (r == Int.MAX_VALUE) -12.0 else -ln(1.0 + r)
        return base + 3 * ln(1.0 + user.count(w)) / ln(2.0)
    }

    fun suggest(before: String, lang: Lang, limit: Int = 3): Suggestions {
        if (lang == Lang.EN) return english(before, limit)
        val piece = segmenter.currentPiece(before)
        if (piece.isEmpty()) return nextWords(before, limit)
        val words = merge(th.complete(piece, limit) { score(th, it) }, user.withPrefix(piece, limit), th, limit)
        val correction = if (th.hasPrefix(piece) || user.withPrefix(piece, 1).isNotEmpty()) null
            else corrector.correct(piece, Lang.TH)
        return Suggestions(withCorrection(words, correction, limit), correction, piece)
    }

    private fun english(before: String, limit: Int): Suggestions {
        var i = before.length
        while (i > 0 && (before[i - 1].isLetter() || before[i - 1] == '\'') && before[i - 1] !in '\u0E00'..'\u0E7F') i--
        val token = before.substring(i)
        if (token.isEmpty()) return nextWords(before, limit)
        val lower = token.lowercase()
        val words = merge(en.complete(lower, limit) { score(en, it) }, user.withPrefix(token, limit), en, limit)
            .map { if (token[0].isUpperCase() && it[0].isLowerCase()) it.replaceFirstChar(Char::uppercaseChar) else it }
        val correction = if (en.hasPrefix(lower) || user.withPrefix(token, 1).isNotEmpty()) null
            else corrector.correct(token, Lang.EN)
        return Suggestions(withCorrection(words, correction, limit), correction, token)
    }

    private fun nextWords(before: String, limit: Int): Suggestions {
        val prev = before.trimEnd().split(' ', '\n').lastOrNull()?.takeIf { it.isNotEmpty() } ?: return Suggestions.NONE
        val thaiPrev = segmenter.lastWord(prev) ?: prev
        return Suggestions(user.next(thaiPrev, limit))
    }

    private fun merge(dict: List<String>, mine: List<String>, d: Dictionary, limit: Int): List<String> =
        (dict + mine).distinct().sortedByDescending { score(d, it) }.take(limit)

    private fun withCorrection(words: List<String>, correction: String?, limit: Int) =
        if (correction == null) words else (listOf(correction) + words).distinct().take(limit)
}
