package com.kris.keyboard.emoji

import com.kris.keyboard.ime.FakeTextOutput
import com.kris.keyboard.ime.FieldKind
import com.kris.keyboard.ime.KeyboardController
import com.kris.keyboard.ime.Lang
import com.kris.keyboard.layout.KeyAction
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class EmojiSessionTest {
    private val app = FakeTextOutput("Hi ")
    private val main = KeyboardController(app, { 0L }).also { it.onStartInput(FieldKind.TEXT, false) }
    private val prefs = EmojiPrefs(File.createTempFile("emoji", ".json").also { it.delete() })
    private val s = EmojiSession(prefs, type = main::insert)
    private val data = EmojiData.parse(sequenceOf(
        "1\t👋\t👋🏻,👋🏼,👋🏽,👋🏾,👋🏿\twaving hand|wave\tโบกมือ",
        "8\t❤️\t\tred heart\tหัวใจสีแดง",
    )) { true }

    @Test fun searchKeysNeverReachTheApp() {
        s.open(); s.openSearch(Lang.EN)
        "wave".forEach { s.onSearchKey(KeyAction.Text(it.toString())) }
        s.onSearchKey(KeyAction.Enter); s.onSearchKey(KeyAction.Delete); s.onSearchKey(KeyAction.Space)
        assertEquals("wav ", s.query.value)
        assertEquals("Hi ", app.toString())
    }

    @Test fun searchUsesTheRememberedTone() {
        s.open(); s.pickTone("👋", "👋🏽")
        s.openSearch(Lang.EN); "wave".forEach { s.onSearchKey(KeyAction.Text(it.toString())) }
        assertEquals(listOf("👋🏽"), s.results(data))
    }

    @Test fun pickingAToneTypesItAndUpdatesToneState() {
        s.open()
        s.pickTone("👋", "👋🏿")
        assertEquals("👋🏿", s.tones.value["👋"])
        s.pickTone("👋", "👋🏽")
        assertEquals("👋🏽", s.tones.value["👋"])
        assertEquals("Hi 👋🏿👋🏽", app.toString())
        assertEquals(listOf("👋🏽", "👋🏿"), prefs.recents())
    }

    @Test fun shownRecentsStayPutWhileOpenAndRefreshOnReturn() {
        prefs.used("🔥")
        s.open()
        s.type("❤️")
        assertEquals(listOf("🔥"), s.shownRecents.value)     // grid doesn't jump under the finger
        s.openSearch(Lang.EN); s.type("👋"); s.backToPanel()
        assertEquals(listOf("👋", "❤️", "🔥"), s.shownRecents.value)
    }

    @Test fun incognitoTypesEmojiButRemembersNothing() {
        val hidden = EmojiSession(prefs, learning = { false }, type = main::insert)
        hidden.open(); hidden.type("🔥"); hidden.pickTone("👋", "👋🏽")
        assertEquals("Hi 🔥👋🏽", app.toString())
        assertEquals(emptyList<String>(), prefs.recents())
        assertEquals(emptyMap<String, String>(), prefs.allTones())
    }

    @Test fun closeResetsEverything() {
        s.open(); s.openSearch(Lang.TH); s.onSearchKey(KeyAction.Text("ห"))
        s.close()
        assertEquals(EmojiSession.Mode.OFF, s.mode.value)
        assertEquals("", s.query.value)
        s.openSearch(Lang.TH)
        assertEquals(Lang.TH, s.searchKeys.state.value.lang)
    }
}
