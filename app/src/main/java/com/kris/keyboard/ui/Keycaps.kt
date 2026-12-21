package com.kris.keyboard.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import com.kris.keyboard.layout.KeyStyle

/** The outline of a key for its style and the theme's keycap. */
fun keyShape(style: KeyStyle, keycap: Keycap): Shape = when (keycap) {
    Keycap.APPLE -> RoundedCornerShape(6.dp)
    Keycap.MECHANICAL -> RoundedCornerShape(7.dp)
    Keycap.KEYCAP_3D -> RoundedCornerShape(8.dp)
    Keycap.FLAT -> if (style == KeyStyle.Pill || style == KeyStyle.Enter) RoundedCornerShape(50) else RoundedCornerShape(9.dp)
}

/** Height of a mechanical keycap's dark side, below its top. */
val SKIRT = 5.dp

/**
 * A mechanical keycap: light spilling out from under the key and a lit strip along its bottom in the key's
 * rainbow colour, a dark side, and the raised top in [top]. The key's own text and icons take the same colour
 * ([recolor] false keeps them, e.g. emoji). Without lighting it draws the same keycap in white light.
 */
fun Modifier.mechanicalKey(shape: Shape, top: Color, row: Int, recolor: Boolean = true): Modifier = composed {
    val ctx = LocalLighting.current
    val centre = remember { FloatArray(1) { 0.5f } }
    val glow = ctx?.lighting?.glow?.coerceIn(0, 10) ?: 4
    fun colour(): Color = ctx?.let { Color.hsv(neonHue(centre[0], row, it.clock.phase.floatValue), 0.9f, 1f) } ?: Color.White
    var m = this
        .onGloballyPositioned { c ->
            val rootWidth = c.findRootCoordinates().size.width.coerceAtLeast(1)
            centre[0] = (c.positionInRoot().x + c.size.width / 2f) / rootWidth
        }
        .drawBehind {
            val col = colour()
            val skirt = SKIRT.toPx()
            val inset = 1.5.dp.toPx()
            val body = shape.createOutline(size, layoutDirection, this)
            // Underglow: soft rings of light, shifted down, as if the LED sits under the key.
            translate(top = 2.dp.toPx()) {
                for (i in 3 downTo 1) {
                    if (glow == 0) break
                    drawOutline(body, col.copy(alpha = 0.11f * glow / 6f / i), style = Stroke(width = (1f + i * glow * 0.8f).dp.toPx()))
                }
            }
            // The keycap's side, with a faint lit rim.
            drawOutline(body, Color(0xFF050507))
            drawOutline(body, col.copy(alpha = 0.45f), style = Stroke(width = 1.dp.toPx()))
            // The lit strip under the top, like light leaking between cap and switch.
            drawRoundRect(
                col, topLeft = Offset(size.width * 0.14f, size.height - skirt * 0.55f),
                size = Size(size.width * 0.72f, 1.8.dp.toPx()), cornerRadius = CornerRadius(1.dp.toPx()),
            )
            // The raised top, with a hairline highlight on its upper edge.
            val capSize = Size(size.width - inset * 2, size.height - skirt - inset)
            val cap = shape.createOutline(capSize, layoutDirection, this)
            translate(left = inset, top = inset) {
                drawOutline(cap, top)
                drawOutline(cap, Color.White.copy(alpha = 0.07f), style = Stroke(width = 1.dp.toPx()))
            }
        }
        .padding(bottom = SKIRT)
    if (recolor && ctx != null) {
        m = m.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent { drawContent(); drawRect(colour(), blendMode = BlendMode.SrcIn) }
    }
    m
}

/** An iPhone-style key: the key colour with a 1 dp shadow under it. */
fun Modifier.appleKey(shape: Shape, fill: Color, shadow: Color): Modifier = this
    .drawBehind {
        translate(top = 1.dp.toPx()) { drawOutline(shape.createOutline(size, layoutDirection, this), shadow) }
    }
    .background(fill, shape)

/**
 * A sculpted 3D gaming keycap: a big halo of the key's rainbow colour spilling out from underneath, shaded sloping
 * sides, and a smaller top face that catches the light at its upper edge. Letters take the key's colour.
 */
fun Modifier.keycap3d(shape: Shape, row: Int, recolor: Boolean = true, top: Color? = null): Modifier = composed {
    val ctx = LocalLighting.current
    val centre = remember { FloatArray(1) { 0.5f } }
    val glow = ctx?.lighting?.glow?.coerceIn(0, 10) ?: 4
    fun colour(): Color = ctx?.let { Color.hsv(neonHue(centre[0], row, it.clock.phase.floatValue), 0.9f, 1f) } ?: Color.White
    var m = this
        .onGloballyPositioned { c ->
            val rootWidth = c.findRootCoordinates().size.width.coerceAtLeast(1)
            centre[0] = (c.positionInRoot().x + c.size.width / 2f) / rootWidth
        }
        .drawBehind {
            val col = colour()
            val body = shape.createOutline(size, layoutDirection, this)
            // Light from underneath: wide soft rings that fill the gaps between keys, strongest at the bottom.
            translate(top = 3.dp.toPx()) {
                for (i in 7 downTo 1) {
                    if (glow == 0) break
                    drawOutline(body, col.copy(alpha = 0.075f * glow / 6f / (0.5f + i * 0.5f)), style = Stroke(width = (2f + i * glow * 0.6f).dp.toPx()))
                }
            }
            // Sloping sides: lit a little on top, falling into shadow at the base; a faint coloured rim.
            drawOutline(body, Brush.verticalGradient(listOf(Color(0xFF2C2C33), Color(0xFF09090B)), startY = 0f, endY = size.height))
            drawOutline(body, col.copy(alpha = 0.30f), style = Stroke(width = 1.dp.toPx()))
            // The top face: narrower and higher than the base, lighter at its upper edge.
            val side = 3.5.dp.toPx()
            val topGap = 2.dp.toPx()
            val bottomGap = 7.dp.toPx()
            val capSize = Size(size.width - side * 2, size.height - topGap - bottomGap)
            val cap = RoundedCornerShape(6.dp).createOutline(capSize, layoutDirection, this)
            translate(left = side, top = topGap) {
                val face = if (top == null) listOf(Color(0xFF34343C), Color(0xFF1A1A1F))
                else listOf(androidx.compose.ui.graphics.lerp(top, Color.White, 0.14f), androidx.compose.ui.graphics.lerp(top, Color.Black, 0.22f))
                drawOutline(cap, Brush.verticalGradient(face, startY = 0f, endY = capSize.height))
                drawOutline(cap, Color.White.copy(alpha = 0.10f), style = Stroke(width = 1.dp.toPx()))
            }
        }
        .padding(bottom = 5.dp)
    if (recolor && ctx != null) {
        m = m.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent { drawContent(); drawRect(colour(), blendMode = BlendMode.SrcIn) }
    }
    m
}
