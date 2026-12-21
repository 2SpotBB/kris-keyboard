package com.kris.keyboard.suggest

/**
 * Keyboard-aware edit distance. A slip onto a neighbouring key, a doubled or neighbouring extra
 * letter, and two swapped letters cost less than an unrelated mistake.
 */
object EditCost {
    const val NEIGHBOUR = 0.5
    const val OTHER_KEY = 1.0
    const val MISSING = 1.0
    /** A doubled letter typed once (helo → hello). */
    const val MISSING_DOUBLE = 0.4
    /** A Thai vowel or tone mark left out (น่ง → นั่ง): small marks are easy to miss. */
    const val MISSING_MARK = 0.3

    fun isThai(c: Char) = c in '\u0E00'..'\u0E7F'
    fun near(typed: Char, wanted: Char) = wanted.toString() in Neighbours.of(typed.toString())
    fun isThaiMark(c: Char) = c == '\u0E31' || c in '\u0E34'..'\u0E3A' || c in '\u0E47'..'\u0E4E'
    const val EXTRA_NEAR = 0.5
    const val EXTRA = 1.0
    const val SWAP = 0.4

    fun substitute(typed: Char, wanted: Char): Double =
        if (typed == wanted) 0.0 else if (wanted.toString() in Neighbours.of(typed.toString())) NEIGHBOUR else OTHER_KEY

    /** Cost of an extra [c] typed between [prev] and [next] (either may be absent). */
    fun extra(c: Char, prev: Char?, next: Char?): Double {
        fun near(o: Char?) = o != null && (o == c || o.toString() in Neighbours.of(c.toString()))
        return if (near(prev) || near(next)) EXTRA_NEAR else EXTRA
    }

    /** Largest total cost worth correcting for a typed word of [length] characters. */
    fun limit(length: Int): Double = when {
        length <= 2 -> 0.0
        length == 3 -> 0.6
        length <= 5 -> 1.0
        length <= 8 -> 1.6
        else -> 2.0
    }
}

/** Every dictionary word within [maxCost] of [typed], with its cost. Walks the sorted list, skipping dead prefixes. */
fun Dictionary.within(typed: String, maxCost: Double): List<Pair<String, Double>> {
    val n = typed.length
    if (n == 0 || maxCost <= 0.0) return emptyList()
    val extraCost = DoubleArray(n) { i -> EditCost.extra(typed[i], typed.getOrNull(i - 1), typed.getOrNull(i + 1)) }
    // rows[d][j]: cost of turning typed[0 until j] into the first d letters of the current word.
    val rows = ArrayList<DoubleArray>()
    rows += DoubleArray(n + 1).also { r -> for (j in 1..n) r[j] = r[j - 1] + extraCost[j - 1] }
    val out = ArrayList<Pair<String, Double>>()
    val words = sortedWords()
    var prev = ""
    var i = 0
    while (i < words.size) {
        val w = words[i]
        var common = 0
        val lim = minOf(prev.length, w.length)
        while (common < lim && prev[common] == w[common]) common++
        var dead = -1
        var prevBest = rows[common].minOrNull() ?: 0.0
        for (d in common + 1..w.length) {
            val c = w[d - 1]
            val up = rows[d - 1]
            val row = if (rows.size > d) rows[d] else DoubleArray(n + 1).also { rows += it }
            val missing = when {
                d > 1 && w[d - 2] == c -> EditCost.MISSING_DOUBLE
                EditCost.isThaiMark(c) -> EditCost.MISSING_MARK
                else -> EditCost.MISSING
            }
            row[0] = up[0] + missing
            var best = row[0]
            for (j in 1..n) {
                var v = up[j - 1] + EditCost.substitute(typed[j - 1], c)
                v = minOf(v, up[j] + missing, row[j - 1] + extraCost[j - 1])
                if (d > 1 && j > 1) {
                    val t1 = typed[j - 2]; val t2 = typed[j - 1]; val w1 = w[d - 2]
                    if (t2 == w1 && t1 == c) v = minOf(v, rows[d - 2][j - 2] + EditCost.SWAP)
                    // Thai: two keys in the wrong order where one also slipped to its neighbour (หนิ่ย for หน่อย).
                    else if (EditCost.isThai(c) && ((t2 == w1 && EditCost.near(t1, c)) || (t1 == c && EditCost.near(t2, w1))))
                        v = minOf(v, rows[d - 2][j - 2] + EditCost.SWAP + EditCost.NEIGHBOUR)
                }
                row[j] = v
                if (v < best) best = v
            }
            // A swap reaches back one row, so a row only proves a dead end when the one before it does too.
            if (best > maxCost && prevBest + EditCost.SWAP > maxCost) { dead = d; break }
            prevBest = best
        }
        if (dead > 0) {
            // No word starting with w[0 until dead] can come within reach: jump past all of them.
            i = upperBound(w.substring(0, dead))
            prev = w.substring(0, dead - 1)
            continue
        }
        val cost = rows[w.length][n]
        if (cost <= maxCost) out += w to cost
        prev = w
        i++
    }
    return out
}
