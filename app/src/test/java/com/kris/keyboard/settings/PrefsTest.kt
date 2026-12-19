package com.kris.keyboard.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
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
        assertEquals(46, prefs.keyHeightDp.first())
        assertEquals(true, prefs.vibrate.first())
        assertEquals(true, prefs.nextWord.first())
        assertEquals(true, prefs.cleanUpSpeech.first())
        assertEquals("gemini-3.5-transcribe", prefs.model.first())
        assertEquals(
            listOf("Example"),
            prefs.vocabulary.first(),
        )
    }

    @Test fun keyHeightIsClamped() = scope.runTest {
        prefs.setKeyHeightDp(80); assertEquals(56, prefs.keyHeightDp.first())
        prefs.setKeyHeightDp(10); assertEquals(40, prefs.keyHeightDp.first())
    }
}
