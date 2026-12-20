package com.kris.keyboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kris.keyboard.clipboard.Clip

/** Strip while the clipboard is open: title, Clear (keeps pins), close. */
@Composable
fun ClipboardTopBar(colors: KeyboardColors, onClear: () -> Unit, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(KeyIcons.Clipboard, null, tint = colors.hint, modifier = Modifier.size(20.dp))
        Text("  Clipboard", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Box(Modifier.weight(1f))
        Box(
            Modifier.testTag("clip:clear").clickable(onClick = onClear).padding(horizontal = 12.dp, vertical = 8.dp),
        ) { Text("Clear", color = colors.hint, fontSize = 14.sp) }
        Box(
            Modifier.size(40.dp).testTag("clip:close").neon(CircleShape, -1)
                .semantics { role = Role.Button; contentDescription = "Close clipboard" }
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) { Text("✕", color = colors.hint, fontSize = 16.sp) }
    }
}

/** Copied text in place of the keys: tap to paste, pin to keep, ✕ to remove. */
@Composable
fun ClipboardPanel(
    items: List<Clip>,
    colors: KeyboardColors,
    height: Dp,
    onPaste: (String) -> Unit,
    onPin: (String, Boolean) -> Unit,
    onRemove: (String) -> Unit,
    onAbc: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().height(height).padding(horizontal = 4.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (items.isEmpty()) {
                Text("Copied text appears here", color = colors.hint, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
            } else {
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(items, key = { it.text }) { clip -> ClipRow(clip, colors, onPaste, onPin, onRemove) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(48.dp).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.width(76.dp).fillMaxSize().background(colors.functionKey, RoundedCornerShape(50))
                    .neon(RoundedCornerShape(50), 3).testTag("clip:abc")
                    .semantics { role = Role.Button; contentDescription = "Back to keyboard" }
                    .clickable(onClick = onAbc),
                contentAlignment = Alignment.Center,
            ) { Text("ABC", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
        }
    }
}

@Composable
private fun ClipRow(clip: Clip, colors: KeyboardColors, onPaste: (String) -> Unit, onPin: (String, Boolean) -> Unit, onRemove: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(colors.letterKey, RoundedCornerShape(10.dp))
            .neon(RoundedCornerShape(10.dp), 1, recolor = false),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.weight(1f).testTag("clip:item")
                .semantics { role = Role.Button }
                .clickable { onPaste(clip.text) }.padding(horizontal = 12.dp, vertical = 10.dp),
        ) { Text(clip.text, color = colors.text, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        Box(
            Modifier.size(40.dp).testTag("clip:pin")
                .semantics { role = Role.Button; contentDescription = if (clip.pinned) "Unpin" else "Pin" }
                .clickable { onPin(clip.text, !clip.pinned) },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(32.dp).background(if (clip.pinned) colors.shiftOnKey else androidx.compose.ui.graphics.Color.Transparent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(KeyIcons.Pin, null, tint = if (clip.pinned) colors.shiftOnIcon else colors.hint, modifier = Modifier.size(19.dp))
            }
        }
        Box(
            Modifier.size(40.dp).testTag("clip:remove")
                .semantics { role = Role.Button; contentDescription = "Remove" }
                .clickable { onRemove(clip.text) },
            contentAlignment = Alignment.Center,
        ) { Text("✕", color = colors.hint, fontSize = 14.sp) }
    }
}
