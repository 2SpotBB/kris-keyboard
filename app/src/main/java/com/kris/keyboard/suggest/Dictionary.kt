package com.kris.keyboard.suggest

import java.io.InputStream
import java.util.PriorityQueue

/** Word list with weights; [rank] is the word's position in the source list (0 = most common). */
class Dictionary(entries: Sequence<Pair<String, Int>>) {
    private val weights = HashMap<String, Int>()
    private val ranks = HashMap<String, Int>()
    private val sorted: Array<String>
    private val byRank = ArrayList<String>()

    init {
        var i = 0
        for ((w, weight) in entries) {
            if (w.isEmpty() || w in weights) continue
            weights[w] = weight
            ranks[w] = i++
            byRank += w
        }
        sorted = weights.keys.toTypedArray().also { it.sort() }
    }

    val size: Int get() = sorted.size
    fun contains(w: String) = w in weights
    fun weight(w: String) = weights[w] ?: 0
    fun rank(w: String) = ranks[w] ?: Int.MAX_VALUE
    /** The word at position [rank] in the source list. */
    fun wordAt(rank: Int): String = byRank[rank]

    /** Up to [limit] words starting with [prefix], heaviest first; the prefix itself first if it is a word. */
    fun complete(prefix: String, limit: Int, score: (String) -> Double = { weight(it).toDouble() }): List<String> {
        if (prefix.isEmpty() || limit <= 0) return emptyList()
        var i = lowerBound(prefix)
        val heap = PriorityQueue<Pair<String, Double>>(compareBy { it.second })
        while (i < sorted.size && sorted[i].startsWith(prefix)) {
            val w = sorted[i++]
            if (w == prefix) continue
            heap.add(w to score(w))
            if (heap.size > limit) heap.poll()
        }
        val rest = heap.sortedByDescending { it.second }.map { it.first }
        return (if (contains(prefix)) listOf(prefix) + rest else rest).take(limit)
    }

    /** True when some word starts with [prefix] (including the word itself). */
    fun hasPrefix(prefix: String): Boolean {
        val i = lowerBound(prefix)
        return i < sorted.size && sorted[i].startsWith(prefix)
    }

    internal fun sortedWords(): Array<String> = sorted

    /** Index of the first word that does not start with [prefix], at or after where [prefix] would sort. */
    internal fun upperBound(prefix: String): Int {
        var i = lowerBound(prefix)
        var lo = i
        var hi = sorted.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (sorted[mid].startsWith(prefix)) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private fun lowerBound(key: String): Int {
        var lo = 0
        var hi = sorted.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (sorted[mid] < key) lo = mid + 1 else hi = mid
        }
        return lo
    }
}

object DictionaryLoader {
    fun load(stream: InputStream): Dictionary = stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
        Dictionary(lines.mapNotNull { line ->
            val tab = line.indexOf('\t')
            if (tab <= 0) null else line.substring(0, tab) to (line.substring(tab + 1).trim().toIntOrNull() ?: 0)
        }.toList().asSequence())
    }

    fun loadMap(stream: InputStream): Map<String, String> = stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
        lines.mapNotNull { l -> l.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
    }
}
