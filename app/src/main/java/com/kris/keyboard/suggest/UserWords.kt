package com.kris.keyboard.suggest

import java.io.File

/** Words and word pairs Kris typed, kept only on the phone. File lines: `w<TAB>word<TAB>count` or `p<TAB>prev<TAB>word<TAB>count`. */
class UserWords(private val file: File?, private val cap: Int = 20_000) {
    private val words = HashMap<String, Int>()
    private val pairs = HashMap<String, HashMap<String, Int>>()
    @Volatile private var dirty = false

    init { load() }

    val size: Int @Synchronized get() = words.size + pairs.values.sumOf { it.size }

    @Synchronized fun count(word: String): Int = words[word] ?: 0

    @Synchronized fun learn(word: String, previous: String?) {
        if (word.isBlank() || word.length > 40) return
        words[word] = (words[word] ?: 0) + 1
        if (previous != null && previous.isNotBlank()) {
            val m = pairs.getOrPut(previous) { HashMap() }
            m[word] = (m[word] ?: 0) + 1
        }
        dirty = true
        if (size > cap) trim()
    }

    @Synchronized fun withPrefix(prefix: String, limit: Int): List<String> =
        if (prefix.isEmpty()) emptyList()
        else words.entries.filter { it.key.startsWith(prefix) && it.key != prefix }
            .sortedByDescending { it.value }.take(limit).map { it.key }

    @Synchronized fun next(previous: String, limit: Int): List<String> =
        pairs[previous]?.entries?.sortedByDescending { it.value }?.take(limit)?.map { it.key } ?: emptyList()

    @Synchronized fun clear() {
        words.clear(); pairs.clear(); dirty = false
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

    /** Drops the least-used entries until under [cap]. */
    private fun trim() {
        val target = cap * 9 / 10
        val wordOrder = words.entries.sortedBy { it.value }.map { it.key }
        var i = 0
        while (size > target && i < wordOrder.size) {
            val w = wordOrder[i++]
            words.remove(w); pairs.remove(w); pairs.values.forEach { it.remove(w) }
        }
        pairs.entries.removeAll { it.value.isEmpty() }
    }

    private fun load() {
        val f = file ?: return
        if (!f.exists()) return
        f.forEachLine(Charsets.UTF_8) { line ->
            val p = line.split('\t')
            when {
                p.size == 3 && p[0] == "w" -> words[p[1]] = p[2].toIntOrNull() ?: 1
                p.size == 4 && p[0] == "p" -> pairs.getOrPut(p[1]) { HashMap() }[p[2]] = p[3].toIntOrNull() ?: 1
            }
        }
    }
}
