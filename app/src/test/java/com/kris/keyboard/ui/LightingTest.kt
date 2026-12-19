package com.kris.keyboard.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import com.kris.keyboard.ime.FieldKind
import com.kris.keyboard.ime.KeyboardState
import com.kris.keyboard.ime.Lang
import com.kris.keyboard.ime.ShiftState
import com.kris.keyboard.layout.KeyAction
import com.kris.keyboard.layout.LayoutId
import com.kris.keyboard.layout.Layouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LightingTest {
    @get:Rule val rule = createComposeRule()

    @Test fun rainbowSpansTheBoardAndFlowsWithTime() {
        assertEquals(0f, neonHue(x = 0f, row = 0, phase = 0f), 0.001f)
        assertEquals(150f, neonHue(x = 0.5f, row = 0, phase = 0f), 0.001f)
        assertEquals(175f, neonHue(x = 0.5f, row = 1, phase = 0f), 0.001f)
        assertEquals(60f, neonHue(x = 0.5f, row = 0, phase = 0.25f), 0.001f)      // 150 − 90
        assertEquals(270f, neonHue(x = 0f, row = 0, phase = 0.25f), 0.001f)       // wraps round
    }

    @Test fun speedSetsTheCycleLength() {
        assertEquals(7_500L, Lighting(speed = 4, glow = 6).periodMs)
        assertEquals(3_000L, Lighting(speed = 10, glow = 6).periodMs)
        assertEquals(30_000L, Lighting(speed = 1, glow = 6).periodMs)
    }

    @Test fun clockDrawsAtMostThirtyFramesASecond() {
        val clock = FrameGate(minFrameMs = 33)
        val ms = 0L until 1000L step 8          // a 120 Hz screen offers a frame every ~8 ms
        val drawn = ms.count { clock.shouldDraw(it * 1_000_000) }
        assertTrue("drew $drawn frames", drawn in 28..31)
    }

    @Test fun onlyNeonHasLighting() {
        assertNotNull(KeyboardColors.Neon.lighting)
        assertNull(KeyboardColors.Dark.lighting)
        assertNull(KeyboardColors.Light.lighting)
    }

    @Test fun neonKeyboardDrawsAndTypes() {
        val typed = mutableListOf<KeyAction>()
        rule.setContent {
            KeyboardView(Layouts.get(LayoutId.EN), KeyboardState(LayoutId.EN, Lang.EN, ShiftState.OFF, FieldKind.TEXT),
                KeyboardColors.Neon, 46.dp, strip = {}, onKey = { typed += it }, onHaptic = {})
        }
        rule.onNodeWithTag("key:q").performClick(); rule.waitForIdle()
        assertEquals(listOf<KeyAction>(KeyAction.Text("q")), typed)
    }

    @Test fun phaseChangesDoNotRecomposeKeys() {
        var keyCompositions = 0
        val clock = LightingClock()
        rule.setContent {
            ProvideLighting(Lighting(4, 6), clock, animate = false) {   // the test moves the clock by hand
                KeyCompositionProbe { keyCompositions++ }
            }
        }
        rule.waitForIdle()
        val before = keyCompositions
        repeat(5) { clock.advanceForTest(0.05f); rule.waitForIdle() }
        assertEquals(before, keyCompositions)
        assertFalse(before == 0)
    }
}

@androidx.compose.runtime.Composable
private fun KeyCompositionProbe(onCompose: () -> Unit) {
    onCompose()
    androidx.compose.foundation.layout.Box(
        androidx.compose.ui.Modifier.size(40.dp).neon(androidx.compose.foundation.shape.RoundedCornerShape(8.dp), 0),
    ) { androidx.compose.material3.Text("q") }
}
