package com.kris.keyboard.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import com.kris.keyboard.layout.KeyStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class KeycapTest {
    @Test fun neonUsesMechanicalKeycaps() = assertEquals(Keycap.MECHANICAL, KeyboardColors.Neon.keycap)
    @Test fun appleThemes() {
        assertEquals(Keycap.APPLE, KeyboardColors.AppleLight.keycap)
        assertEquals(Keycap.APPLE, KeyboardColors.AppleDark.keycap)
        assertEquals(null, KeyboardColors.AppleLight.lighting)
    }
    @Test fun plainThemesStayFlat() = assertEquals(Keycap.FLAT, KeyboardColors.Dark.keycap)

    @Test fun shapes() {
        assertEquals(RoundedCornerShape(50), keyShape(KeyStyle.Enter, Keycap.FLAT))
        assertEquals(RoundedCornerShape(9.dp), keyShape(KeyStyle.Letter, Keycap.FLAT))
        assertEquals(RoundedCornerShape(6.dp), keyShape(KeyStyle.Enter, Keycap.APPLE))
        assertEquals(RoundedCornerShape(6.dp), keyShape(KeyStyle.Pill, Keycap.APPLE))
        assertEquals(RoundedCornerShape(7.dp), keyShape(KeyStyle.Pill, Keycap.MECHANICAL))
    }

    @Test fun neon3d() {
        assertEquals(Keycap.KEYCAP_3D, KeyboardColors.Neon3D.keycap)
        assertEquals(true, KeyboardColors.Neon3D.lighting != null)
        assertEquals(true, KeyboardColors.Neon3D.boldLetters)
        assertEquals(RoundedCornerShape(8.dp), keyShape(KeyStyle.Pill, Keycap.KEYCAP_3D))
    }
}
