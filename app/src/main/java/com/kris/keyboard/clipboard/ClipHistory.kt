package com.kris.keyboard.clipboard

import android.content.Context
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

data class Clip(val text: String, val pinned: Boolean, val at: Long)

/** Which copied text the keyboard keeps. */
object ClipFilter {
    /** Longer clips aren't kept: pasting part of them would be wrong, and the file stays small. */
    const val MAX_CHARS = 5_000
    private const val PREVIEW = 18

    /** The text to keep, or null: blank, too long, marked sensitive, or copied while a password field is open. */
    fun accept(text: CharSequence?, sensitive: Boolean, inPasswordField: Boolean): String? {
        if (sensitive || inPasswordField || text == null) return null
        val t = text.toString().trim()
        return t.takeIf { it.isNotEmpty() && it.length <= MAX_CHARS }
    }

    /** One short line for the paste chip. */
    fun preview(text: String): String {
        val line = text.trim().split(Regex("\\s+")).joinToString(" ")
        return if (line.length <= PREVIEW) line else line.take(PREVIEW) + "…"
    }
}

/** Copied text, newest first, pinned on top; kept on the phone until Kris clears it. */
class ClipHistory(private val file: File?, private val now: () -> Long = System::currentTimeMillis) {
    private val _items = MutableStateFlow<List<Clip>>(emptyList())
    val items: StateFlow<List<Clip>> = _items

    init { _items.value = order(load()) }

    @Synchronized fun add(text: String) {
        val old = _items.value.firstOrNull { it.text == text }
        val rest = _items.value.filter { it.text != text }
        var unpinned = 0
        val kept = (listOf(Clip(text, old?.pinned ?: false, now())) + order(rest)).filter { c ->
            c.pinned || ++unpinned <= MAX_UNPINNED
        }
        set(kept)
    }

    @Synchronized fun pin(text: String, pinned: Boolean) = set(_items.value.map { if (it.text == text) it.copy(pinned = pinned) else it })
    @Synchronized fun remove(text: String) = set(_items.value.filter { it.text != text })
    @Synchronized fun clearUnpinned() = set(_items.value.filter { it.pinned })

    private fun set(list: List<Clip>) { _items.value = order(list); save() }

    private fun order(list: List<Clip>) = list.sortedWith(compareByDescending<Clip> { it.pinned }.thenByDescending { it.at })

    private fun load(): List<Clip> {
        val f = file ?: return emptyList()
        if (!f.exists()) return emptyList()
        return runCatching {
            val a = JSONArray(f.readText())
            (0 until a.length()).map { a.getJSONObject(it) }
                .map { Clip(it.getString("text"), it.optBoolean("pinned"), it.optLong("at")) }
        }.getOrElse { emptyList() }
    }

    private fun save() {
        val f = file ?: return
        val a = JSONArray().also { a ->
            _items.value.forEach { a.put(JSONObject().put("text", it.text).put("pinned", it.pinned).put("at", it.at)) }
        }
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(a.toString())
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    companion object {
        const val MAX_UNPINNED = 20
        @Volatile private var shared: ClipHistory? = null
        fun get(context: Context): ClipHistory = shared ?: synchronized(this) {
            shared ?: ClipHistory(File(context.applicationContext.filesDir, "clipboard.json")).also { shared = it }
        }
    }
}
