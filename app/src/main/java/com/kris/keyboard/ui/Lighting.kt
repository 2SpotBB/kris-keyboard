package com.kris.keyboard.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember

/** Animated "gamer keyboard" lighting: a rainbow that flows across the keyboard. [speed] 1–10, [glow] 0–10. */
data class Lighting(val speed: Int = 4, val glow: Int = 6) {
    /** One full trip round the colour wheel: 7.5 s at speed 4, 3 s at speed 10. */
    val periodMs: Long get() = 30_000L / speed.coerceIn(1, 10)
}

/**
 * Hue (0–360) of a lit element whose centre is at [x] (share of the keyboard width) in key row [row], at
 * [phase] (0–1) of the cycle. The rainbow spans the board left to right and flows leftward with time.
 */
fun neonHue(x: Float, row: Int, phase: Float): Float = ((300f * x + 25f * row - 360f * phase) % 360f + 360f) % 360f

/** Lets through at most one frame every [minFrameMs] (30 a second by default), whatever the screen's rate. */
class FrameGate(private val minFrameMs: Long = 33) {
    private var next = -1.0

    fun shouldDraw(frameNanos: Long): Boolean {
        val ms = frameNanos / 1e6
        if (next < 0) { next = ms + minFrameMs; return true }
        if (ms < next - 4) return false
        next = if (ms - next > minFrameMs) ms + minFrameMs else next + minFrameMs
        return true
    }
}

/** The one clock all lit elements read. Its phase is read only while drawing, so frames redraw but never recompose. */
class LightingClock {
    internal val phase = mutableFloatStateOf(0f)

    suspend fun run(periodMs: Long) {
        val gate = FrameGate()
        var start = -1L
        while (true) {
            withFrameNanos { now ->
                if (start < 0) start = now - (phase.floatValue * periodMs * 1_000_000).toLong()
                if (gate.shouldDraw(now)) phase.floatValue = (((now - start) / 1_000_000.0 / periodMs) % 1.0).toFloat()
            }
        }
    }

    fun advanceForTest(by: Float) { phase.floatValue = (phase.floatValue + by) % 1f }
}

class LightingContext(val lighting: Lighting, val clock: LightingClock)

val LocalLighting = compositionLocalOf<LightingContext?> { null }

/** Runs the lighting clock while [content] is on screen; nothing runs, or is drawn differently, without it. */
@Composable
fun ProvideLighting(lighting: Lighting?, clock: LightingClock, animate: Boolean = true, content: @Composable () -> Unit) {
    if (lighting == null) { content(); return }
    if (animate) LaunchedEffect(lighting.periodMs) { clock.run(lighting.periodMs) }
    CompositionLocalProvider(LocalLighting provides LightingContext(lighting, clock), content = content)
}

/**
 * Neon look for one element: a glowing outline in the rainbow colour for its place on the keyboard, and its own
 * text and icons recoloured to match ([recolor] false for things that must keep their colours, such as emoji).
 * Does nothing under the ordinary themes.
 */
fun Modifier.neon(shape: Shape, row: Int, recolor: Boolean = true, outline: Boolean = true): Modifier = composed {
    val ctx = LocalLighting.current ?: return@composed this
    val centre = remember { FloatArray(1) { 0.5f } }
    val glow = ctx.lighting.glow.coerceIn(0, 10)
    fun colour() = Color.hsv(neonHue(centre[0], row, ctx.clock.phase.floatValue), 0.9f, 1f)
    var m = this
        .onGloballyPositioned { c ->
            val rootWidth = c.findRootCoordinates().size.width.coerceAtLeast(1)
            centre[0] = (c.positionInRoot().x + c.size.width / 2f) / rootWidth
        }
        .drawBehind {
            if (!outline) return@drawBehind
            val col = colour()
            val outline: Outline = shape.createOutline(size, layoutDirection, this)
            // Glow: wider, fainter strokes round the outline (cheaper than a blur on every frame).
            for (i in 3 downTo 1) {
                if (glow == 0) break
                drawOutline(outline, col.copy(alpha = 0.10f * glow / 6f / i), style = Stroke(width = (1.5f + i * glow * 0.9f).dp.toPx()))
            }
            drawOutline(outline, col, style = Stroke(width = 1.5.dp.toPx()))
        }
    if (recolor) {
        m = m.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent { drawContent(); drawRect(colour(), size = Size(size.width, size.height), blendMode = BlendMode.SrcIn) }
    }
    m
}
