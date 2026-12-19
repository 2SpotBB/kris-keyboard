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
            .padding(start = 3.dp, end = 3.dp, top = 4.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            if (layout.id == LayoutId.NUMPAD) NumpadStrip(colors, onKey, onHaptic) else strip()
        }
        if (overlay != null) {
            overlay(keyHeight * layout.rows.size + 9.dp * (layout.rows.size - 1))
            return@Column
        }
        layout.rows.forEachIndexed { rowIndex, row ->
            Row(
                Modifier.fillMaxWidth().height(keyHeight),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val inset = if (rowIndex == layout.insetRow) layout.rowInset else 0f
                if (inset > 0f) Spacer(Modifier.weight(inset))
                row.forEach { spec ->
                    KeyButton(
                        spec = spec,
                        face = KeyFace(faceLabel(spec, state), state.shift, letterSize),
                        colors = colors,
                        modifier = Modifier.weight(spec.width).fillMaxHeight(),
                        onKey = onKey,
                        onHaptic = onHaptic,
                        rollover = rollover,
                    )
                }
                if (inset > 0f) Spacer(Modifier.weight(inset))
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
