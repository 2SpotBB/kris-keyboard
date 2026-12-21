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
/** Longest stretch tried for a typo that has more trouble after it. */
private const val LOOSE_SPAN = 8
/** Most typos fixed in one unspaced run. */
private const val MAX_FIXES = 3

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
        val fix = fixRun(run, null, sure, MAX_FIXES) ?: return Finished(run, null, words)
        val head = segmenter.words(run.substring(0, fix.start)).first
        return Finished(run.substring(fix.start), fix.text, head + fix.words)
    }

    /** A change to a Thai run: everything from [start] becomes [text], which is made of [words]. */
    private class RunFix(val start: Int, val text: String, val words: List<String>)
    private class Hit(val b: Int, val e: Int, val fix: String, val cost: Double)

    /**
     * Thai has no spaces, so a typo can sit anywhere in the run, and there may be more than one.
     * First try each unknown stretch with known words (or the run's edges) on both sides: fewest mistakes wins,
     * and on a near tie the longer stretch wins, so a typo early in a long word isn't "fixed" by trimming its end.
     * If that finds nothing, the rest of the run has trouble too: fix the first stretch that is followed by a
     * known word, then carry on from there, up to [left] fixes.
     */
    private fun fixRun(run: String, before: String?, sure: Boolean, left: Int): RunFix? {
        if (run.isEmpty() || left <= 0 || segmenter.words(run).second) return null
        val starts = segmenter.knownPrefixEnds(run).filter { it < run.length && Corrector.canStartThaiWord(run[it]) }
        val ends = segmenter.knownSuffixStarts(run).toSet()
        fun prevAt(b: Int) = segmenter.words(run.substring(0, b)).first.lastOrNull() ?: before
        var best: Hit? = null
        val spans = starts.flatMap { b -> ends.filter { it > b }.map { b to it } }
            .filter { (b, e) -> e - b in 3..MAX_SPAN }
            .sortedByDescending { (b, e) -> e - b }
        for ((b, e) in spans) {
            val next = segmenter.words(run.substring(e)).first.firstOrNull()
            val (fix, cost) = corrector.fix(run.substring(b, e), Lang.TH, sure, prevAt(b), next) ?: continue
            if (best == null || cost < best.cost - 0.15) best = Hit(b, e, fix, cost)
        }
        best?.let { h ->
            val tail = run.substring(h.e)
            return RunFix(h.b, h.fix + tail, listOf(h.fix) + segmenter.words(tail).first)
        }
        if (left <= 1) return null
        // More than one typo: the first one sits right after the known words at the start of the run.
        for (b in starts.takeLast(2)) for (e in minOf(b + LOOSE_SPAN, run.length - 2) downTo b + 3) {
            val next = segmenter.firstWord(run.substring(e)) ?: continue
            val (fix, cost) = corrector.fix(run.substring(b, e), Lang.TH, sure, prevAt(b), next) ?: continue
            if (best == null || cost < best.cost - 0.15) best = Hit(b, e, fix, cost)
        }
        val h = best ?: return null
        val tail = run.substring(h.e)
        val more = fixRun(tail, h.fix, sure, left - 1)
        val (tailText, tailWords) = if (more == null) tail to segmenter.words(tail).first
            else (tail.substring(0, more.start) + more.text) to (segmenter.words(tail.substring(0, more.start)).first + more.words)
        return RunFix(h.b, h.fix + tailText, listOf(h.fix) + tailWords)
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
