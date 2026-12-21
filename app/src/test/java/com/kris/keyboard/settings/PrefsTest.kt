package com.kris.keyboard.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.kris.keyboard.ime.Lang
import com.kris.keyboard.ui.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PrefsTest {
    @get:Rule val tmp = TemporaryFolder()
    private val scope = TestScope(UnconfinedTestDispatcher())
    private val prefs = Prefs(PreferenceDataStoreFactory.create(scope = scope) { tmp.newFile("p.preferences_pb") })

    @Test fun defaults() = scope.runTest {
        assertEquals(ThemeMode.SYSTEM, prefs.theme.first())
        assertEquals(true, prefs.vibrate.first())
        assertEquals(true, prefs.nextWord.first())
        assertEquals(true, prefs.cleanUpSpeech.first())
        assertEquals("gemini-3.5-transcribe", prefs.model.first())
        assertEquals(emptyList<String>(), prefs.vocabulary.first())   // nothing personal ships in the app
    }

    @Test fun thaiAndEnglishSizesAreIndependent() = scope.runTest {
        assertEquals(46, prefs.keyHeightDp(Lang.TH).first()); assertEquals(46, prefs.keyHeightDp(Lang.EN).first())
        assertEquals(24, prefs.letterSizeSp(Lang.TH).first()); assertEquals(24, prefs.letterSizeSp(Lang.EN).first())
        prefs.setKeyHeightDp(Lang.TH, 52); prefs.setLetterSizeSp(Lang.EN, 20)
        assertEquals(52, prefs.keyHeightDp(Lang.TH).first()); assertEquals(46, prefs.keyHeightDp(Lang.EN).first())
        assertEquals(20, prefs.letterSizeSp(Lang.EN).first()); assertEquals(24, prefs.letterSizeSp(Lang.TH).first())
    }

    @Test fun autoStopDefaultAndClamp() = scope.runTest {
        assertEquals(1_500, prefs.autoStopMs.first())
        prefs.setAutoStopMs(9_000); assertEquals(3_000, prefs.autoStopMs.first())
        prefs.setAutoStopMs(100); assertEquals(1_000, prefs.autoStopMs.first())
    }

    @Test fun letterSizeIsClamped() = scope.runTest {
        prefs.setLetterSizeSp(Lang.TH, 99); assertEquals(32, prefs.letterSizeSp(Lang.TH).first())
        prefs.setLetterSizeSp(Lang.TH, 1); assertEquals(16, prefs.letterSizeSp(Lang.TH).first())
    }

    @Test fun keyHeightIsClamped() = scope.runTest {
        prefs.setKeyHeightDp(Lang.EN, 80); assertEquals(56, prefs.keyHeightDp(Lang.EN).first())
        prefs.setKeyHeightDp(Lang.EN, 10); assertEquals(40, prefs.keyHeightDp(Lang.EN).first())
    }

    @Test fun neonThemeAndItsSettings() = scope.runTest {
        assertEquals(4, prefs.neonSpeed.first()); assertEquals(6, prefs.neonGlow.first())
        prefs.setTheme(ThemeMode.NEON); prefs.setNeonSpeed(9); prefs.setNeonGlow(0)
        assertEquals(ThemeMode.NEON, prefs.theme.first())
        assertEquals(9, prefs.neonSpeed.first()); assertEquals(0, prefs.neonGlow.first())
        prefs.setNeonSpeed(50); assertEquals(10, prefs.neonSpeed.first())
    }

    @Test fun liveDictationSettings() = scope.runTest {
        assertEquals(true, prefs.liveDictation.first())
        assertEquals("gemini-3.5-transcribe-live", prefs.liveModel.first())
        prefs.setLiveDictation(false); prefs.setLiveModel(" gemini-transcribe-live-1 ")
        assertEquals(false, prefs.liveDictation.first())
        assertEquals("gemini-transcribe-live-1", prefs.liveModel.first())
        prefs.setLiveModel(""); assertEquals("gemini-3.5-transcribe-live", prefs.liveModel.first())
    }

    @Test fun quickButtons() = scope.runTest {
        assertEquals("", prefs.quickAddress.first())           // nothing personal ships in the app
        assertEquals("", prefs.quickPayment.first())
        prefs.setQuickPayment(" 123-4-56789-0 "); prefs.setQuickAddress(" 1 Example Road ")
        assertEquals("123-4-56789-0", prefs.quickPayment.first())
        assertEquals("1 Example Road", prefs.quickAddress.first())
    }

    @Test fun keyColours() = scope.runTest {
        assertEquals(com.kris.keyboard.ui.KeyTint.DEFAULT, prefs.accentTint.first())
        assertEquals(com.kris.keyboard.ui.KeyTint.DEFAULT, prefs.spaceTint.first())
        assertEquals(com.kris.keyboard.ui.VowelShade.SAME, prefs.vowelShade.first())
        prefs.setAccentTint(com.kris.keyboard.ui.KeyTint.ORANGE); prefs.setSpaceTint(com.kris.keyboard.ui.KeyTint.BLUE)
        prefs.setVowelShade(com.kris.keyboard.ui.VowelShade.LIGHTER)
        assertEquals(com.kris.keyboard.ui.KeyTint.ORANGE, prefs.accentTint.first())
        assertEquals(com.kris.keyboard.ui.KeyTint.BLUE, prefs.spaceTint.first())
        assertEquals(com.kris.keyboard.ui.VowelShade.LIGHTER, prefs.vowelShade.first())
    }
}
