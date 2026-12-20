package com.kris.keyboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kris.keyboard.voice.VoiceState

private const val BARS = 32
/** Live text shown in the panel: the last this many characters. */
private const val LIVE_CHARS = 120
private val Recording = Color(0xFFD9443A)

/** Replaces the keys while listening or transcribing (reference UI: Voice dictation). */
@Composable
fun VoicePanel(
    state: VoiceState,
    colors: KeyboardColors,
    height: Dp,
    onStop: () -> Unit,
    onCancel: () -> Unit,
    onKeyboard: () -> Unit,
    autoStopMs: Long = 1500,
    /** Words heard so far in live dictation; null when not live. */
    live: com.kris.keyboard.voice.LiveText? = null,
) {
    val levels = remember { mutableStateListOf<Int>().apply { repeat(BARS) { add(0) } } }
    if (state is VoiceState.Recording) {
        LaunchedEffect(state) {
            levels.removeAt(0)
            levels.add(state.level)
        }
    }
    val accent = colors.shiftOnKey
    Column(
        Modifier.fillMaxWidth().height(height).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (state is VoiceState.Recording) {
                Box(Modifier.size(8.dp).background(Recording, CircleShape))
                Text("  Listening · Thai + English", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Box(Modifier.weight(1f))
                Text(clock(state.elapsedMs) + " / 2:00", color = colors.hint, fontSize = 14.sp)
            } else {
                Text(if (live != null) "Finishing…" else "Transcribing…", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
        if (live != null) {
            // Settled words in the normal colour, the guess still changing in grey; the end stays in view.
            val shown = androidx.compose.ui.text.buildAnnotatedString {
                val all = live.final + live.interim
                val from = (all.length - LIVE_CHARS).coerceAtLeast(0)
                val cut = minOf(from, live.final.length)
                if (from > 0) append("…")
                append(live.final.substring(cut))
                pushStyle(androidx.compose.ui.text.SpanStyle(color = colors.hint))
                append(live.interim.substring((from - live.final.length).coerceAtLeast(0)))
                pop()
            }
            Text(
                if (shown.isEmpty()) androidx.compose.ui.text.AnnotatedString("Speak — words appear here") else shown,
                color = if (shown.isEmpty()) colors.hint else colors.text, fontSize = 17.sp, lineHeight = 24.sp, maxLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("voice:live"),
            )
        }
        Row(
            Modifier.fillMaxWidth().height(if (live != null) 36.dp else 72.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            levels.forEach { level ->
                val max = if (live != null) 32 else 68
                val h = if (state is VoiceState.Recording) (6 + level / 25).coerceIn(6, max) else 6
                // Under Neon RGB the bar is recoloured, so the lighting goes before its fill.
                Box(Modifier.width(5.dp).height(h.dp).neon(RoundedCornerShape(3.dp), 1, outline = false)
                    .background(if (LocalLighting.current != null) Color.White else accent, RoundedCornerShape(3.dp)))
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton("Cancel dictation", "voice:cancel", 52, colors.functionKey, onCancel) {
                Text("✕", color = colors.text, fontSize = 18.sp)
            }
            RoundButton("Stop and transcribe", "voice:stop", 76, accent,
                if (state is VoiceState.Recording) onStop else ({})) {
                Box(Modifier.size(24.dp).background(colors.shiftOnIcon, RoundedCornerShape(5.dp)))
            }
            RoundButton("Back to keyboard", "voice:keyboard", 52, colors.functionKey, onKeyboard) {
                Icon(KeyIcons.Keyboard, null, tint = colors.text, modifier = Modifier.size(22.dp))
            }
        }
        Text(
            "Tap stop, or pause for ${pauseText(autoStopMs)}.",
            color = colors.hint, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun RoundButton(label: String, tag: String, sizeDp: Int, bg: Color, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(sizeDp.dp).background(bg, CircleShape).neon(CircleShape, 2).testTag(tag)
            .semantics { role = Role.Button; contentDescription = label }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

private fun clock(ms: Long): String {
    val s = (ms / 1000).toInt()
    return "%d:%02d".format(s / 60, s % 60)
}

/** "1.5 seconds", "2 seconds". */
fun pauseText(ms: Long): String {
    val secs = ms / 1000.0
    val n = if (ms % 1000 == 0L) (ms / 1000).toString() else String.format(java.util.Locale.US, "%.1f", secs)
    return "$n seconds"
}
