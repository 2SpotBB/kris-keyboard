package com.kris.keyboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.kris.keyboard.ime.KeyboardState
import com.kris.keyboard.ime.Lang
import com.kris.keyboard.layout.KeyAction
import com.kris.keyboard.layout.KeySpec
import com.kris.keyboard.layout.KeyboardLayout
import com.kris.keyboard.layout.LayoutId
import com.kris.keyboard.layout.Layouts

@Composable
fun KeyboardView(
    layout: KeyboardLayout,
    state: KeyboardState,
    colors: KeyboardColors,
    keyHeight: Dp,
    strip: @Composable () -> Unit,
    onKey: (KeyAction) -> Unit,
    onHaptic: () -> Unit,
    overlay: (@Composable (Dp) -> Unit)? = null,
    letterSize: TextUnit = 24.sp,
) {
    val rollover = remember { Rollover() }
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.board)
            .navigationBarsPadding()
            .padding(start = 1.dp, end = 1.dp, top = 4.dp, bottom = 8.dp - KeyLook.GAP_Y / 2),
    ) {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            if (layout.id == LayoutId.NUMPAD) NumpadStrip(colors, onKey, onHaptic) else strip()
        }
        if (overlay != null) {
            Spacer(Modifier.height(KeyLook.GAP_Y))
            overlay(keyHeight * layout.rows.size + KeyLook.GAP_Y * (layout.rows.size - 1))
            return@Column
        }
        // Keys touch edge to edge: the gaps you see are drawn inside each key's touch area, so a tap
        // between two keys goes to the nearer one instead of doing nothing.
        val gap = PaddingValues(horizontal = KeyLook.GAP_X / 2, vertical = KeyLook.GAP_Y / 2)
        layout.rows.forEachIndexed { rowIndex, row ->
            Row(Modifier.fillMaxWidth().height(keyHeight + KeyLook.GAP_Y)) {
                val inset = if (rowIndex == layout.insetRow) layout.rowInset else 0f
                row.forEachIndexed { i, spec ->
                    // An inset row's empty edges belong to its first and last keys.
                    val extra = (if (i == 0) inset else 0f) + (if (i == row.lastIndex) inset else 0f) + spec.padEnd
                    KeyButton(
                        spec = spec,
                        face = KeyFace(faceLabel(spec, state), state.shift, letterSize),
                        colors = colors,
                        modifier = Modifier.weight(spec.width + extra).fillMaxHeight(),
                        onKey = onKey,
                        onHaptic = onHaptic,
                        rollover = rollover,
                        gap = gap,
                        keyFraction = spec.width / (spec.width + extra),
                        lightRow = rowIndex,
                        keyAlign = when {
                            extra == 0f -> Alignment.Center
                            spec.padEnd > 0f -> Alignment.CenterStart
                            i == 0 && row.size > 1 -> Alignment.CenterEnd
                            else -> Alignment.CenterStart
                        },
                    )
                }
            }
        }
    }
}

private fun faceLabel(spec: KeySpec, state: KeyboardState): String = when (spec.action) {
    KeyAction.ToLetters -> if (state.lang == Lang.TH) "กขค" else "ABC"
    KeyAction.Space -> if (state.layout == LayoutId.NUMPAD || state.layout == LayoutId.SYMBOLS) "space"
        else if (state.lang == Lang.TH) "ไทย" else "English"
    else -> spec.label
}

@Composable
private fun NumpadStrip(colors: KeyboardColors, onKey: (KeyAction) -> Unit, onHaptic: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Layouts.numpadStrip.forEach { spec ->
            KeyButton(
                spec = spec,
                face = KeyFace(spec.label),
                colors = colors.copy(letterKey = colors.board),
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onKey = onKey,
                onHaptic = onHaptic,
            )
        }
    }
}
