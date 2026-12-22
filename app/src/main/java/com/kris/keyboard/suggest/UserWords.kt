package com.kris.keyboard.suggest

import java.io.File

/** Words and word pairs Kris typed, kept only on the phone. File lines: `w<TAB>word<TAB>count` or `p<TAB>prev<TAB>word<TAB>count`. */
class UserWords(private val file: File?, private val cap: Int = 20_000) {
    private val words = HashMap<String, Int>()
    private val pairs = HashMap<String, HashMap<String, Int>>()
    @Volatile private var dirty = false

    init { load() }

    private var pairCount = 0
    val size: Int @Synchronized get() = words.size + pairCount

    @Synchronized fun count(word: String): Int = words[word] ?: 0

    @Synchronized fun learn(word: String, previous: String?) {
        if (word.isBlank() || word.length > 40) return
        words[word] = (words[word] ?: 0) + 1
        if (previous != null && previous.isNotBlank()) {
            val m = pairs.getOrPut(previous) { HashMap() }
            if (word !in m) pairCount++
            m[word] = (m[word] ?: 0) + 1
        }
        dirty = true
        if (size > cap) trim()
    }

    /** Kris put this spelling back after a correction: it is his word from now on. */
    @Synchronized fun trust(word: String) {
        if (word.isBlank() || word.length > 40) return
        words[word] = maxOf(words[word] ?: 0, TRUSTED)
        dirty = true
    }

    /** Forgets a word entirely. */
    @Synchronized fun forget(word: String) { if (words.remove(word) != null) dirty = true }
    @Synchronized fun all(): List<String> = words.keys.toList()

    companion object {
        /** Uses after which an unlisted word is believed. Fewer may just be a typo that slipped through. */
        const val TRUSTED = 3
    }

    /** Takes back one use of [word] (an autocorrection Kris undid). */
    @Synchronized fun unlearn(word: String) {
        val n = (words[word] ?: return) - 1
        if (n <= 0) words.remove(word) else words[word] = n
        dirty = true
    }

    @Synchronized fun withPrefix(prefix: String, limit: Int): List<String> =
        if (prefix.isEmpty()) emptyList()
        else words.entries.filter { it.key.startsWith(prefix) && it.key != prefix }
            .sortedByDescending { it.value }.take(limit).map { it.key }

    @Synchronized fun pairCount(previous: String, word: String): Int = pairs[previous]?.get(word) ?: 0

    @Synchronized fun next(previous: String, limit: Int): List<String> =
        pairs[previous]?.entries?.sortedByDescending { it.value }?.take(limit)?.map { it.key } ?: emptyList()

    @Synchronized fun clear() {
        words.clear(); pairs.clear(); pairCount = 0; dirty = false
        file?.delete()
    }

    @Synchronized fun save() {
        val f = file ?: return
        if (!dirty && f.exists()) return
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.bufferedWriter(Charsets.UTF_8).use { w ->
            words.forEach { (k, v) -> w.write("w\t$k\t$v\n") }
            pairs.forEach { (p, m) -> m.forEach { (k, v) -> w.write("p\t$p\t$k\t$v\n") } }
        }
        tmp.renameTo(f)
        dirty = false
    }

    /** Drops the least-used words (and their pairs) in one pass until under 90% of [cap]. */
    private fun trim() {
        val excess = size - cap * 9 / 10
        if (excess <= 0) return
        val drop = HashSet<String>()
        var freed = 0
        for ((w, _) in words.entries.sortedBy { it.value }) {
            if (freed >= excess) break
            drop += w
            freed += 1 + (pairs[w]?.size ?: 0)
        }
        drop.forEach { words.remove(it) }
        val it = pairs.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (e.key in drop) { it.remove(); continue }
            e.value.keys.removeAll(drop)
            if (e.value.isEmpty()) it.remove()
        }
        pairCount = pairs.values.sumOf { it.size }
    }

    private fun load() {
        val f = file ?: return
        if (!f.exists()) return
        f.forEachLine(Charsets.UTF_8) { line ->
            val p = line.split('\t')
            when {
                p.size == 3 && p[0] == "w" -> words[p[1]] = p[2].toIntOrNull() ?: 1
                p.size == 4 && p[0] == "p" -> { pairs.getOrPut(p[1]) { HashMap() }[p[2]] = p[3].toIntOrNull() ?: 1; pairCount++ }
            }
        }
    }
}
