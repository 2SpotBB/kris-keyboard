package com.kris.keyboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.window.Popup
import com.kris.keyboard.ime.ShiftState
import com.kris.keyboard.layout.KeyAction
import com.kris.keyboard.layout.KeySpec
import com.kris.keyboard.layout.KeyStyle
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerId
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val LONG_PRESS_MS = 400L
internal const val REPEAT_START_MS = 400L
internal const val REPEAT_MS = 60L
internal const val REPEAT_FAST_MS = 30L
internal const val REPEAT_FAST_AFTER_MS = 1000L

/** A key's pending action; fires at most once. */
class Committer(private val action: () -> Unit) {
    var fired = false
    fun fire() {
        if (!fired) { fired = true; action() }
    }
}

/** Rollover: pressing a new key commits the previous key still held, so fast typing keeps press order. */
class Rollover {
    private var pending: Committer? = null
    fun press(next: Committer?) {
        pending?.fire()
        pending = next
    }
    fun release(c: Committer) {
        if (pending === c) pending = null
    }
}

private suspend fun AwaitPointerEventScope.awaitRelease(id: PointerId) {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: return
        if (!change.pressed) return
    }
}

/** Distances for the Space-bar cursor slide and the Delete word slide. */
object SlideLook {
    val SPACE_START = 12.dp
    val SPACE_STEP = 9.dp
    val DELETE_START = 16.dp
    val DELETE_STEP = 28.dp
}

/** Characters to move for a slide of [dx] px: none inside the dead zone, then one per [step]. */
internal fun cursorSteps(dx: Float, start: Float, step: Float): Int {
    val past = kotlin.math.abs(dx) - start
    if (past <= 0f) return 0
    val n = (past / step).toInt()
    return if (dx < 0) -n else n
}

/** Words selected for a leftward slide of [left] px: 0 inside the dead zone, then one more per [step]. */
internal fun slideWords(left: Float, start: Float, step: Float): Int =
    if (left <= start) 0 else ((left - start) / step).toInt() + 1

/** What a key shows: the layout's label, adjusted for language and state. */
data class KeyFace(val label: String, val shift: ShiftState = ShiftState.OFF, val letterSize: TextUnit = 24.sp)

object KeyLook {
    /** Size of the small digit shown in a key's corner. */
    val HINT_SIZE = 12.sp
    /** Size of the hold-for punctuation mark drawn beside a key's main mark. */
    val MARK_HINT_SIZE = 18.sp
    /** Space between keys; it belongs to the keys' touch areas, so taps there still count. */
    val GAP_X = 4.dp
    val GAP_Y = 9.dp
}

@Composable
fun KeyButton(
    spec: KeySpec,
    face: KeyFace,
    colors: KeyboardColors,
    modifier: Modifier = Modifier,
    onKey: (KeyAction) -> Unit,
    onHaptic: () -> Unit,
    rollover: Rollover = remember { Rollover() },
    /** Space between the drawn key and the edge of its touch area; the whole area still takes taps. */
    gap: PaddingValues = PaddingValues(0.dp),
    /** Share of the touch area's width the drawn key takes (less than 1 beside an inset row). */
    keyFraction: Float = 1f,
    /** Where the drawn key sits when it is narrower than its touch area. */
    keyAlign: Alignment = Alignment.Center,
    /** Row number for the Neon RGB lighting (the strip is -1). */
    lightRow: Int = 0,
) {
    if (spec.style == KeyStyle.Blank) {
        // Empty, untappable space; may carry a quiet label such as the app name.
        Box(modifier.testTag("blank"), contentAlignment = Alignment.Center) {
            if (spec.label.isNotEmpty()) {
                Text(
                    spec.label, color = colors.hint, fontSize = 13.sp, softWrap = false,
                    modifier = Modifier.wrapContentWidth(unbounded = true),
                )
            }
        }
        return
    }
    val currentOnKey by rememberUpdatedState(onKey)
    var popupOpen by remember { mutableStateOf(false) }
    var popupIndex by remember { mutableIntStateOf(0) }

    val shiftOn = spec.action == KeyAction.Shift && face.shift != ShiftState.OFF
    val (bg, fg) = colors.keyFill(spec, shiftOn)
    // A key the owner coloured or shaded: Neon 3D paints its keycap top in that colour too.
    val tinted = bg != colors.withKeyColours(KeyTint.DEFAULT, KeyTint.DEFAULT, VowelShade.SAME).keyFill(spec, shiftOn).first
    val shape = keyShape(spec.style, colors.keycap)

    Box(
        modifier
            .testTag("key:" + spec.label)
            .semantics {
                role = Role.Button
                contentDescription = face.label
                if (spec.action == KeyAction.Shift) {
                    stateDescription = when (face.shift) {
                        ShiftState.OFF -> "off"
                        ShiftState.ONCE -> "on"
                        ShiftState.LOCKED -> "locked"
                    }
                }
            }
            .pointerInput(spec) {
                coroutineScope {
                    val gestureScope = this
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        onHaptic()
                        if (spec.action == KeyAction.Delete) {
                            rollover.press(null)
                            currentOnKey(KeyAction.Delete)
                            val job: Job = gestureScope.launch {
                                delay(REPEAT_START_MS)
                                var held = REPEAT_START_MS
                                while (true) {
                                    currentOnKey(KeyAction.Delete)
                                    val step = if (held >= REPEAT_FAST_AFTER_MS) REPEAT_FAST_MS else REPEAT_MS
                                    delay(step)
                                    held += step
                                }
                            }
                            // Slide left: stop repeating and select whole words; release deletes them.
                            val start = SlideLook.DELETE_START.toPx()
                            val step = SlideLook.DELETE_STEP.toPx()
                            var sliding = false
                            var words = 0
                            try {
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    val dx = change.position.x - down.position.x
                                    if (!sliding && dx < -start) { sliding = true; job.cancel() }
                                    if (sliding) {
                                        change.consume()
                                        val n = slideWords(-dx, start, step)
                                        if (n != words) { words = n; onHaptic(); currentOnKey(KeyAction.SelectWordsBack(n)) }
                                    }
                                    if (!change.pressed) break
                                }
                            } finally {
                                job.cancel()
                            }
                            if (sliding) currentOnKey(KeyAction.DeleteSelectedWords)
                            return@awaitEachGesture
                        }
                        if (spec.action == KeyAction.Space) {
                            // Tap = space; slide sideways = move the cursor, one character per step.
                            val commit = Committer { currentOnKey(KeyAction.Space) }
                            rollover.press(commit)
                            val start = SlideLook.SPACE_START.toPx()
                            val step = SlideLook.SPACE_STEP.toPx()
                            var sliding = false
                            var moved = 0
                            try {
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    val dx = change.position.x - down.position.x
                                    if (!sliding && kotlin.math.abs(dx) > start && !commit.fired) { sliding = true; commit.fired = true }
                                    if (sliding) {
                                        change.consume()
                                        val target = cursorSteps(dx, start, step)
                                        if (target != moved) { currentOnKey(KeyAction.MoveCursor(target - moved)); moved = target; onHaptic() }
                                    }
                                    if (!change.pressed) break
                                }
                                if (!sliding) commit.fire()
                            } finally {
                                rollover.release(commit)
                            }
                            return@awaitEachGesture
                        }
                        val commit = Committer { currentOnKey(spec.action) }
                        rollover.press(commit)
                        try {
                            var timedOut = false
                            val up = try {
                                withTimeout(LONG_PRESS_MS) { waitForUpOrCancellation() }
                            } catch (e: PointerEventTimeoutCancellationException) {
                                timedOut = true
                                null
                            }
                            if (!timedOut) {
                                // Released, or the finger drifted off the key: either way it was a tap.
                                if (up == null) awaitRelease(down.id)
                                commit.fire()
                                return@awaitEachGesture
                            }
                            if (commit.fired) return@awaitEachGesture
                            if (spec.longPress.isEmpty() && spec.holdAction != null) {
                                commit.fired = true
                                onHaptic()
                                currentOnKey(spec.holdAction)
                                awaitRelease(down.id)
                                return@awaitEachGesture
                            }
                            if (spec.longPress.isEmpty()) {
                                awaitRelease(down.id)
                                commit.fire()
                                return@awaitEachGesture
                            }
                            commit.fired = true
                            popupIndex = 0
                            popupOpen = true
                            val slot = size.width.toFloat().coerceAtLeast(1f)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val dx = change.position.x - down.position.x
                                popupIndex = (dx / slot).toInt().coerceIn(0, spec.longPress.lastIndex)
                                if (!change.pressed) {
                                    currentOnKey(KeyAction.Text(spec.longPress[popupIndex]))
                                    break
                                }
                            }
                        } finally {
                            popupOpen = false
                            rollover.release(commit)
                        }
                    }
                }
            },
        contentAlignment = keyAlign,
    ) {
        Box(
            Modifier.fillMaxWidth(keyFraction).fillMaxHeight().padding(gap).let { m ->
                when (colors.keycap) {
                    // Neon themes: only the light under the keys moves; letters and icons stay white.
                    Keycap.MECHANICAL -> m.mechanicalKey(shape, bg, lightRow, recolor = false)
                    Keycap.KEYCAP_3D -> m.keycap3d(shape, lightRow, recolor = false, top = bg.takeIf { tinted })
                    Keycap.APPLE -> m.appleKey(shape, bg, colors.keyShadow)
                    Keycap.FLAT -> m.background(bg, shape).neon(shape, lightRow, recolor = spec.action != KeyAction.Emoji)
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            KeyContent(spec, face, fg, shiftOn, colors.boldLetters, sideHint = spec.hint?.takeIf { it.none(Char::isLetterOrDigit) })
            // A digit hint sits in the corner. A punctuation hint (the comma on the full-stop key) is drawn
            // beside the main mark on the same baseline instead: up in the corner a comma reads as an apostrophe.
            spec.hint?.takeIf { it.any(Char::isLetterOrDigit) }?.let {
                Text(
                    it,
                    color = colors.hint,
                    fontSize = KeyLook.HINT_SIZE,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 4.dp),
                )
            }
        }
        if (popupOpen) {
            Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, -140)) {
                Row(
                    Modifier.background(colors.popup, RoundedCornerShape(10.dp)).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    spec.longPress.forEachIndexed { i, option ->
                        Box(
                            Modifier.size(40.dp, 48.dp)
                                .background(if (i == popupIndex) colors.functionKey else Color.Transparent, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) { Text(option, color = colors.text, fontSize = 24.sp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyContent(spec: KeySpec, face: KeyFace, fg: Color, shiftOn: Boolean, bold: Boolean = false, sideHint: String? = null) {
    when (spec.action) {
        KeyAction.Shift -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(if (shiftOn) KeyIcons.ShiftOn else KeyIcons.Shift, null, tint = fg, modifier = Modifier.size(24.dp))
            if (face.shift == ShiftState.LOCKED) {
                Box(Modifier.offset(y = 1.dp).size(14.dp, 2.dp).background(fg))
            }
        }
        KeyAction.Delete -> Icon(KeyIcons.Delete, null, tint = fg, modifier = Modifier.size(24.dp))
        KeyAction.SwitchLanguage -> Icon(KeyIcons.Globe, null, tint = fg, modifier = Modifier.size(22.dp))
        KeyAction.Enter -> Icon(KeyIcons.Enter, null, tint = fg, modifier = Modifier.size(24.dp))
        // Bloody Bunny (2Spot's own character) instead of a smiley; it keeps its colours in every theme.
        KeyAction.Emoji -> androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(com.kris.keyboard.R.drawable.bb_key), null,
            modifier = Modifier.size(22.dp).testTag("emoji:bb"),
        )
        else -> run {
            if (KeyLabels.inkCentred(face.label)) {
                // Thai marks and floating symbols: centred on the key by their drawn shape, marks enlarged.
                val scale = KeyLabels.scale(face.label)
                InkCentredLabel(
                    face.label, fg, face.letterSize * scale, bold, Modifier.fillMaxSize(),
                    minInk = if (scale > 1f) KeyLabels.MARK_MIN_INK else 0f,
                    maxInk = if (scale > 1f) KeyLabels.MARK_MAX_INK else 0f,
                )
                return@run
            }
            if (sideHint != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(face.label, color = fg, fontSize = face.letterSize, maxLines = 1, modifier = Modifier.alignByBaseline(),
                        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
                    Text(sideHint, color = fg.copy(alpha = 0.6f), fontSize = KeyLook.MARK_HINT_SIZE, maxLines = 1,
                        modifier = Modifier.alignByBaseline().testTag("hint:$sideHint"))
                }
                return@run
            }
            val small = spec.action == KeyAction.Space || spec.style == KeyStyle.Pill || face.label.length > 2
            Text(
                face.label,
                color = if (spec.action == KeyAction.Space) fg.copy(alpha = 0.75f) else fg,
                fontSize = if (small) 15.sp else face.letterSize * KeyLabels.scale(face.label),
                fontWeight = when {
                    bold -> FontWeight.Bold
                    spec.style == KeyStyle.Pill -> FontWeight.Medium
                    else -> FontWeight.Normal
                },
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.wrapContentSize(),
            )
        }
    }
}
