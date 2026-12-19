package com.kris.keyboard.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kris.keyboard.usage.Pricing
import com.kris.keyboard.voice.ModelList
import com.kris.keyboard.voice.Models

/** Usage prices after choosing a dictation model; unchanged when its audio price isn't known. */
fun withDictationPrice(p: Pricing, model: String): Pricing =
    Models.price(model)?.let { m -> m.audioIn?.let { p.copy(dictIn = it, dictOut = m.out) } } ?: p

/** Usage prices after choosing a ✨ แก้ model; unchanged when its price isn't known. */
fun withFixPrice(p: Pricing, model: String): Pricing =
    Models.price(model)?.let { p.copy(fixIn = it.textIn, fixOut = it.out) } ?: p

/** A model name you can type, plus a Choose button listing the models your key can use. */
@Composable
fun ModelPicker(
    label: String,
    value: String,
    filter: (List<String>) -> List<String>,
    load: suspend () -> ModelList,
    onModel: (String) -> Unit,
) {
    var text by remember(value) { mutableStateOf(value) }
    var open by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it; onModel(it.trim()) },
        label = { Text(label) },
        singleLine = true,
        trailingIcon = { TextButton(onClick = { open = true }) { Text("Choose") } },
        modifier = Modifier.fillMaxWidth(),
    )
    if (open) {
        var state by remember { mutableStateOf<ModelList?>(null) }
        LaunchedEffect(Unit) { state = load() }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = {
                when (val s = state) {
                    null -> Text("Asking Gemini for your models…")
                    ModelList.BadKey -> Text("Gemini rejected the API key. Save a working key first.")
                    is ModelList.Unreachable -> Text("Couldn't reach Gemini: ${s.message}")
                    is ModelList.Ok -> {
                        val ids = filter(s.ids)
                        if (ids.isEmpty()) Text("No suitable models found for this key.")
                        else Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                            ids.forEach { id ->
                                val price = Models.price(id)
                                Column(
                                    Modifier.fillMaxWidth()
                                        .clickable { text = id; onModel(id); open = false }
                                        .padding(vertical = 10.dp),
                                ) {
                                    Text(id, fontWeight = if (id == text) FontWeight.SemiBold else FontWeight.Normal)
                                    val note = buildList {
                                        if (Models.isTranscribe(id)) add("made for dictation")
                                        if (price != null) add("$${price.textIn} in · $${price.out} out per 1M")
                                    }.joinToString(" · ")
                                    if (note.isNotEmpty()) Text(note, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } },
        )
    }
}
