package com.kris.keyboard.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kris.keyboard.shortcuts.Shortcut

/** Settings → Shortcuts: tap a row to edit it, Remove to delete, the fields below to add. */
@Composable
fun ShortcutsSection(items: List<Shortcut>, onSave: (String, String) -> Boolean, onRemove: (String) -> Unit) {
    var trigger by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Type the shortcut, then space. Delete right after puts it back.", fontSize = 13.sp)
        items.forEach { s ->
            Row(
                Modifier.fillMaxWidth().testTag("shortcut:row:" + s.trigger)
                    .clickable { trigger = s.trigger; text = s.text; error = false }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(s.trigger, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.width(72.dp))
                Text(s.text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                TextButton(onClick = { onRemove(s.trigger) }, modifier = Modifier.testTag("shortcut:remove:" + s.trigger)) {
                    Text("Remove")
                }
            }
        }
        OutlinedTextField(
            value = trigger, onValueChange = { trigger = it; error = false }, singleLine = true,
            label = { Text("Shortcut (no spaces), e.g. ty") },
            modifier = Modifier.fillMaxWidth().testTag("shortcut:trigger"),
        )
        OutlinedTextField(
            value = text, onValueChange = { text = it; error = false },
            label = { Text("Types this") },
            modifier = Modifier.fillMaxWidth().testTag("shortcut:text"),
        )
        if (error) Text("Use a shortcut with no spaces (up to 20 letters) and some text.",
            color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        Button(
            enabled = trigger.isNotBlank() && text.isNotBlank(),
            onClick = {
                if (onSave(trigger, text)) { trigger = ""; text = "" } else error = true
            },
            modifier = Modifier.testTag("shortcut:save"),
        ) { Text("Save shortcut") }
    }
}
