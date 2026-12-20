package com.kris.keyboard.shortcuts

import android.content.Context
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Typing [trigger] then Space types [text]. */
data class Shortcut(val trigger: String, val text: String)

/** Kris's text shortcuts, kept only in the app's private files on the phone. */
class ShortcutStore(private val file: File?) {
    private val _items = MutableStateFlow<List<Shortcut>>(emptyList())
    val items: StateFlow<List<Shortcut>> = _items

    init { _items.value = load() }

    @Synchronized fun find(token: String): Shortcut? =
        if (token.isEmpty()) null else _items.value.firstOrNull { it.trigger.equals(token, ignoreCase = true) }

    /** Adds or replaces the shortcut for [trigger]; false when the trigger or text isn't usable. */
    @Synchronized fun put(trigger: String, text: String): Boolean {
        val t = trigger.trim()
        val body = text.trim()
        if (t.isEmpty() || t.length > MAX_TRIGGER || t.any(Char::isWhitespace)) return false
        if (body.isEmpty() || body.length > MAX_TEXT) return false
        _items.value = _items.value.filterNot { it.trigger.equals(t, ignoreCase = true) } + Shortcut(t, body)
        save()
        return true
    }

    @Synchronized fun remove(trigger: String) {
        _items.value = _items.value.filterNot { it.trigger.equals(trigger, ignoreCase = true) }
        save()
    }

    private fun load(): List<Shortcut> {
        val f = file ?: return DEFAULTS
        if (!f.exists()) return DEFAULTS
        return runCatching {
            val a = JSONArray(f.readText())
            (0 until a.length()).map { a.getJSONObject(it) }.map { Shortcut(it.getString("trigger"), it.getString("text")) }
        }.getOrElse { DEFAULTS }
    }

    private fun save() {
        val f = file ?: return
        val a = JSONArray().also { a -> _items.value.forEach { a.put(JSONObject().put("trigger", it.trigger).put("text", it.text)) } }
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(a.toString())
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    companion object {
        const val MAX_TRIGGER = 20
        const val MAX_TEXT = 2000
        /** Examples Kris asked for; he can edit or delete them. */
        val DEFAULTS = listOf(
            Shortcut("@@", "someone@example.com"),
            Shortcut("addr", "1 Example Road"),
        )

        @Volatile private var shared: ShortcutStore? = null
        /** One store for the keyboard and Settings (same app process). */
        fun get(context: Context): ShortcutStore = shared ?: synchronized(this) {
            shared ?: ShortcutStore(File(context.applicationContext.filesDir, "shortcuts.json")).also { shared = it }
        }
    }
}
