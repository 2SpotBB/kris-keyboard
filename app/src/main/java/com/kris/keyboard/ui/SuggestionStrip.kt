package com.kris.keyboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kris.keyboard.voice.VoiceChip

private val FixBlue = Color(0xFFA8C7FA)
private val FixBlueOnLight = Color(0xFF0B57D0)

/**
 * Share of the bar a suggestion gets: its visible length (Thai marks sit on other letters and take no width),
 * so a long word isn't cut short while a short one sits in empty space. Kept between 5 and 14.
 */
internal fun suggestionWeight(word: String): Float =
    word.count { it != '\u0E31' && it !in '\u0E34'..'\u0E3A' && it !in '\u0E47'..'\u0E4E' }.coerceIn(5, 14).toFloat()

/** True when the board is dark, so light-coloured icons show on it. */
private fun isDark(colors: KeyboardColors) = colors.board.red * 0.299f + colors.board.green * 0.587f + colors.board.blue * 0.114f < 0.5f

/** One tool button in the strip: narrow, but as tall as the strip so it is still easy to tap. */
@Composable
private fun StripButton(tag: String, description: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.width(30.dp).fillMaxHeight().testTag(tag)
            .semantics { role = Role.Button; contentDescription = description }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(28.dp).neon(CircleShape, -1), contentAlignment = Alignment.Center) { content() }
    }
}

/** Row above the keys: settings, a chip, three suggestions (best in the middle), the mic. */
@Composable
fun SuggestionStrip(
    chip: VoiceChip?,
    notice: String?,
    showMic: Boolean,
    colors: KeyboardColors,
    tookMs: Long? = null,
    onMic: () -> Unit,
    onUndo: () -> Unit,
    onRetry: () -> Unit,
    onSettings: () -> Unit,
    words: List<String> = emptyList(),
    onPick: (String) -> Unit = {},
    showFix: Boolean = false,
    onFix: () -> Unit = {},
    showClipboard: Boolean = false,
    onClipboard: () -> Unit = {},
    /** Preview of text just copied; tapping the chip pastes it. */
    pasteChip: String? = null,
    onPasteChip: () -> Unit = {},
    /** Quick buttons: tapping types the text; null or blank hides the button. */
    quickAddress: String? = null,
    quickPayment: String? = null,
    onQuick: (String) -> Unit = {},
) {
    Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 2.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        // Compact tool buttons: 30 dp apart, full-height touch areas, so the words get most of the bar.
        StripButton("settings", "Keyboard settings", onSettings) {
            Icon(KeyIcons.Settings, null, tint = colors.hint, modifier = Modifier.size(21.dp))
        }
        if (showClipboard) StripButton("clipboard", "Clipboard", onClipboard) {
            Icon(KeyIcons.Clipboard, null, tint = colors.hint, modifier = Modifier.size(20.dp))
        }
        if (showClipboard && !quickAddress.isNullOrBlank()) StripButton("quick:address", "Type address", { onQuick(quickAddress) }) {
            Icon(KeyIcons.Home, null, tint = colors.hint, modifier = Modifier.size(20.dp))
        }
        if (showClipboard && !quickPayment.isNullOrBlank()) StripButton("quick:pay", "Type payment number", { onQuick(quickPayment) }) {
            Text("$", color = colors.hint, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        }
        when {
            chip == VoiceChip.UNDO -> Chip(
                if (tookMs == null) "Undo" else "Undo · %.1f s".format(java.util.Locale.US, tookMs / 1000.0),
                "chip:undo", colors, onUndo,
            )
            chip == VoiceChip.RETRY -> Chip("Retry", "chip:retry", colors, onRetry)
            pasteChip != null -> Box(
                Modifier.testTag("chip:paste").background(colors.functionKey, RoundedCornerShape(17.dp)).neon(RoundedCornerShape(17.dp), -1)
                    .semantics { role = Role.Button; contentDescription = "Paste $pasteChip" }
                    .clickable(onClick = onPasteChip).padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(KeyIcons.Clipboard, null, tint = colors.text, modifier = Modifier.size(15.dp))
                    Text(" $pasteChip", color = colors.text, fontSize = 14.sp, maxLines = 1)
                }
            }
            // ✨ alone: tap for spelling fix or translate.
            showFix -> StripButton("chip:fix", "Fix spelling or translate with Gemini", onFix) {
                Icon(KeyIcons.Sparkle, null, tint = if (colors.lighting != null || isDark(colors)) FixBlue else FixBlueOnLight, modifier = Modifier.size(20.dp))
            }
        }
        if (notice != null) {
            Text(
                notice, color = colors.hint, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp).weight(1f),
            )
        } else if (words.isNotEmpty()) {
            val order = when (words.size) {
                1 -> listOf(0)
                2 -> listOf(1, 0)
                else -> listOf(1, 0, 2)
            }
            // Long suggestions together: slightly smaller letters, so more of each word shows.
            val crowded = words.sumOf { suggestionWeight(it).toDouble() } > 22
            Row(Modifier.weight(1f).fillMaxHeight().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                order.forEachIndexed { pos, idx ->
                    if (pos > 0) Box(Modifier.width(1.dp).size(1.dp, 20.dp).background(colors.letterKey))
                    val w = words[idx]
                    Box(
                        Modifier.weight(suggestionWeight(w)).fillMaxHeight().neon(RoundedCornerShape(8.dp), -1, outline = false).testTag("suggestion")
                            .semantics { contentDescription = w; role = Role.Button }
                            .clickable { onPick(w) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            w, color = colors.text, fontSize = if (crowded) 14.5.sp else 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = if (idx == 0) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (showMic) {
            Box(
                Modifier.size(40.dp).background(colors.letterKey, CircleShape).neon(CircleShape, -1).testTag("mic")
                    .semantics { role = Role.Button; contentDescription = "Dictate" }
                    .clickable(onClick = onMic),
                contentAlignment = Alignment.Center,
            ) { Icon(KeyIcons.Mic, null, tint = colors.text, modifier = Modifier.size(22.dp)) }
        }
    }
}

@Composable
private fun Chip(label: String, tag: String, colors: KeyboardColors, onClick: () -> Unit) {
    Box(
        Modifier.testTag(tag).background(colors.functionKey, RoundedCornerShape(17.dp)).neon(RoundedCornerShape(17.dp), -1)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
    ) { Text(label, color = colors.text, fontSize = 14.sp) }
}
