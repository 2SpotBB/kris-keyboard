package com.kris.keyboard.suggest

import com.kris.keyboard.ime.Lang
import kotlin.math.ln

/** Ranked words for the strip (most likely first) and, when the typed word looks wrong, its [correction]. */
data class Suggestions(val words: List<String>, val correction: String? = null, val piece: String = "") {
    companion object { val NONE = Suggestions(emptyList()) }
}

/** A finished word: [target] is the text to replace with [replacement] (if any); [learn] lists words to learn. */
data class Finished(val target: String, val replacement: String?, val learn: List<String>)

/** Longest unknown Thai stretch worth trying to fix. */
private const val MAX_SPAN = 14

class SuggestionEngine(
    private val th: Dictionary,
    private val en: Dictionary,
    private val user: UserWords,
    private val segmenter: ThaiSegmenter,
    private val corrector: Corrector,
    private val pairs: WordPairs? = null,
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
            else finished(before, Lang.TH, sure = false)?.replacement
        return Suggestions(withCorrection(words, correction, limit), correction, piece)
    }

    /** The word being typed: cheap, for replacing it with a picked suggestion. */
    /** Breaks a token into words, peeling Thai words off its end; other text stays one word. */
    fun split(token: String): List<String> {
        val parts = ArrayDeque<String>()
        var rest = token
        while (rest.isNotEmpty()) {
            val p = segmenter.currentPiece(rest)
            if (p.isEmpty() || p.length == rest.length) { parts.addFirst(rest); break }
            parts.addFirst(p)
            rest = rest.dropLast(p.length)
        }
        return parts.toList()
    }

    fun piece(before: String, lang: Lang): String =
        if (lang == Lang.EN) englishToken(before) else segmenter.currentPiece(before)

    /** What to do with the word just finished by a space, punctuation or Enter. Cheap: no completion search. */
    fun finished(before: String, lang: Lang, sure: Boolean = true): Finished? {
        if (lang == Lang.EN) {
            val token = englishToken(before).ifEmpty { return null }
            val prev = englishToken(before.dropLast(token.length).trimEnd()).lowercase().ifEmpty { null }
            val fix = if (sure) corrector.correct(token, Lang.EN, prev) else corrector.guess(token, Lang.EN, prev)
            return Finished(token, fix, listOf(token))
        }
        val run = segmenter.run(before).ifEmpty { return null }
        val piece = segmenter.currentPiece(before)
        val (words, allKnown) = segmenter.words(run)
        corrector.misspelling(run, Lang.TH)?.let { return Finished(run, it, listOf(it)) }
        corrector.misspelling(piece, Lang.TH)?.let { return Finished(piece, it, words.dropLast(1) + it) }
        if (allKnown || th.contains(run)) return Finished(run, null, words)
        // Thai has no spaces, so a typo can sit anywhere in the run. Try each unknown stretch that has
        // known words (or the run's edges) on both sides. Fewest mistakes wins; on a near tie the longer
        // stretch wins, so a typo early in a long word isn't "fixed" by trimming its end.
        val starts = segmenter.knownPrefixEnds(run)
        val ends = segmenter.knownSuffixStarts(run).toSet()
        var best: Triple<Pair<Int, Int>, String, Double>? = null
        val spans = starts.flatMap { b -> ends.filter { it > b }.map { b to it } }
            .filter { (b, e) -> e - b in 3..MAX_SPAN && Corrector.canStartThaiWord(run[b]) }
            .sortedByDescending { (b, e) -> e - b }
        for ((b, e) in spans) {
            val bit = run.substring(b, e)
            val prev = segmenter.words(run.substring(0, b)).first.lastOrNull()
            val next = segmenter.words(run.substring(e)).first.firstOrNull()
            val fix = (if (sure) corrector.correct(bit, Lang.TH, prev, next) else corrector.guess(bit, Lang.TH, prev, next)) ?: continue
            val cost = corrector.candidates(bit, Lang.TH).firstOrNull { it.word == fix }?.cost ?: 0.0
            if (best == null || cost < best.third - 0.15) best = Triple(b to e, fix, cost)
        }
        val (span, fix) = best?.let { it.first to it.second } ?: return Finished(run, null, words)
        val (b, e) = span
        val head = segmenter.words(run.substring(0, b)).first
        val tail = run.substring(e)
        return Finished(run.substring(b), fix + tail, head + fix + segmenter.words(tail).first)
    }

    private fun englishToken(before: String): String {
        var i = before.length
        while (i > 0 && (before[i - 1].isLetter() || before[i - 1] == '\'') && before[i - 1] !in '\u0E00'..'\u0E7F') i--
        return before.substring(i)
    }

    private fun english(before: String, limit: Int): Suggestions {
        val token = englishToken(before)
        if (token.isEmpty()) return nextWords(before, limit)
        val lower = token.lowercase()
        val words = merge(en.complete(lower, limit) { score(en, it) }, user.withPrefix(token, limit), en, limit)
            .map { if (token[0].isUpperCase() && it[0].isLowerCase()) it.replaceFirstChar(Char::uppercaseChar) else it }
        val correction = if (en.hasPrefix(lower) || user.withPrefix(token, 1).isNotEmpty()) null
            else corrector.guess(token, Lang.EN)
        return Suggestions(withCorrection(words, correction, limit), correction, token)
    }

    private fun nextWords(before: String, limit: Int): Suggestions {
        val prev = before.trimEnd().split(' ', '\n').lastOrNull()?.takeIf { it.isNotEmpty() } ?: return Suggestions.NONE
        val thaiPrev = segmenter.lastWord(prev) ?: prev
        val corpus = pairs?.next(thaiPrev, limit).orEmpty()
        return Suggestions((user.next(thaiPrev, limit) + corpus).distinct().take(limit))
    }

    private fun merge(dict: List<String>, mine: List<String>, d: Dictionary, limit: Int): List<String> =
        (dict + mine).distinct().sortedByDescending { score(d, it) }.take(limit)

    private fun withCorrection(words: List<String>, correction: String?, limit: Int) =
        if (correction == null) words else (listOf(correction) + words).distinct().take(limit)
}
