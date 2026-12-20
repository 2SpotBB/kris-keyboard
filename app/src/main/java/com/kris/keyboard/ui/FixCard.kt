package com.kris.keyboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kris.keyboard.suggest.FixMode
import com.kris.keyboard.suggest.FixState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics

private val Blue = Color(0xFFA8C7FA)

/** The ✨ แก้ result card (reference UI: Autocorrect · ✨ แก้ with Gemini). */
@Composable
fun FixCard(
    state: FixState,
    colors: KeyboardColors,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
    /** What was asked for; a ready result carries its own. */
    mode: FixMode = FixMode.SPELLING,
) {
    val m = (state as? FixState.Ready)?.mode ?: mode
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 2.dp)
            .background(Color(0xFF262A33), RoundedCornerShape(14.dp))
            .border(1.dp, Color(0xFF3B4555), RoundedCornerShape(14.dp))
            .neon(RoundedCornerShape(14.dp), -1, recolor = false)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val header = when (state) {
            is FixState.Ready -> when (m) {
                FixMode.SPELLING -> "Gemini แก้ให้ ${state.diff.changes} จุด"
                FixMode.TO_ENGLISH -> "แปลเป็นภาษาอังกฤษ"
                FixMode.TO_THAI -> "แปลเป็นภาษาไทย"
            }
            FixState.Working -> if (m == FixMode.SPELLING) "กำลังตรวจ…" else "กำลังแปล…"
            FixState.NoChanges -> if (m == FixMode.SPELLING) "ไม่มีอะไรต้องแก้" else "ไม่มีอะไรต้องแปล"
            is FixState.Error -> state.message
            FixState.Idle, is FixState.Choosing -> ""
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(KeyIcons.Sparkle, null, tint = Blue, modifier = Modifier.size(14.dp))
            Text(header, color = Blue, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 6.dp))
        }
        if (state is FixState.Ready) {
            if (m == FixMode.SPELLING) {
                Text(fixHighlight(state.fixed, state.diff, colors), color = colors.text, fontSize = 16.sp, lineHeight = 24.sp)
            } else {
                Text(state.fixed, color = colors.text, fontSize = 16.sp, lineHeight = 24.sp)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            Pill(if (state is FixState.Ready) "ยกเลิก" else "ปิด", colors.letterKey, colors.text, onDismiss)
            if (state is FixState.Ready) Pill("ใช้ข้อความนี้", Blue, Color(0xFF0B1D3A), onApply)
        }
    }
}

/** The ✨ action row in the strip: fix spelling, translate, close. */
@Composable
fun FixActions(translate: FixMode, colors: KeyboardColors, onPick: (FixMode) -> Unit, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(KeyIcons.Sparkle, null, tint = Blue, modifier = Modifier.size(18.dp))
        Action("แก้คำผิด", "fix:spelling") { onPick(FixMode.SPELLING) }
        Action(if (translate == FixMode.TO_ENGLISH) "แปล → EN" else "แปล → ไทย", "fix:translate") { onPick(translate) }
        Box(Modifier.weight(1f))
        Box(
            Modifier.size(40.dp).testTag("fix:close").neon(CircleShape, -1)
                .semantics { role = Role.Button; contentDescription = "Close" }
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) { Text("✕", color = colors.hint, fontSize = 16.sp) }
    }
}

@Composable
private fun Action(label: String, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.testTag(tag).background(Color(0xFF2B3547), RoundedCornerShape(17.dp)).neon(RoundedCornerShape(17.dp), -1)
            .semantics { role = Role.Button }
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
    ) { Text(label, color = Blue, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
}

@Composable
private fun Pill(label: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(
        Modifier.background(bg, RoundedCornerShape(18.dp)).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) { Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
}

/** The fixed sentence with every changed letter in bold on a clear blue tint, readable in both themes. */
fun fixHighlight(fixed: String, diff: com.kris.keyboard.suggest.Diff, colors: KeyboardColors): androidx.compose.ui.text.AnnotatedString =
    buildAnnotatedString {
        append(fixed)
        diff.spans.forEach {
            addStyle(
                SpanStyle(background = Blue.copy(alpha = 0.42f), fontWeight = FontWeight.Bold, color = colors.text),
                it.first, minOf(it.last + 1, fixed.length),
            )
        }
    }
