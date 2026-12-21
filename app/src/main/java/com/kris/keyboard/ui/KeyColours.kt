package com.kris.keyboard.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.kris.keyboard.layout.KeyAction
import com.kris.keyboard.layout.KeySpec
import com.kris.keyboard.layout.KeyStyle

/** A colour the owner can give a group of keys; [DEFAULT] keeps the theme's own colour. */
enum class KeyTint(val color: Color?, val label: String) {
    DEFAULT(null, "Theme"),
    ORANGE(Color(0xFFE8743B), "Orange"),
    RED(Color(0xFFD9483B), "Red"),
    BLUE(Color(0xFF3B82D9), "Blue"),
    GREEN(Color(0xFF2A8F5F), "Green"),
}

/** How the Thai vowel and tone-mark keys are shaded against the consonant keys. */
enum class VowelShade { SAME, LIGHTER, DARKER }

/** The same theme with the owner's key colours: Enter and Shift, the space bar, and the Thai vowel keys. */
fun KeyboardColors.withKeyColours(accent: KeyTint, space: KeyTint, vowels: VowelShade): KeyboardColors =
    copy(accentTint = accent, spaceTint = space, vowelShade = vowels)

/** A Thai vowel or tone mark: ะ ั า ำ, the marks above and below, เ แ โ ใ ไ, and ็ ่ ้ ๊ ๋ ์. Not ๆ or ฯ. */
fun isThaiVowelKey(spec: KeySpec): Boolean {
    val c = (spec.action as? KeyAction.Text)?.text?.singleOrNull() ?: return false
    return c in '\u0E30'..'\u0E3A' || c in '\u0E40'..'\u0E44' || c in '\u0E47'..'\u0E4E'
}

/** White when it reads well on [bg], otherwise near-black (as on an orange keycap). */
private fun legendOn(bg: Color): Color {
    val white = 1.05f / (bg.luminance() + 0.05f)
    return if (white >= 3.5f) Color.White else Color(0xFF1B1B1F)
}

private const val SHADE = 0.25f

/** The key's fill and the colour of its letter or icon. */
fun KeyboardColors.keyFill(spec: KeySpec, shiftOn: Boolean): Pair<Color, Color> {
    // Shift that is on keeps the theme's "on" look, so its state is never hidden by a tint.
    if (shiftOn) return shiftOnKey to shiftOnIcon
    val accent = accentTint.color
    if (accent != null && (spec.action == KeyAction.Enter || spec.action == KeyAction.Shift)) return accent to legendOn(accent)
    val space = spaceTint.color
    if (space != null && spec.action == KeyAction.Space) return space to legendOn(space)
    if (vowelShade != VowelShade.SAME && spec.style == KeyStyle.Letter && isThaiVowelKey(spec)) {
        // White keys can't get lighter and black keys can't get darker: go the other way so the shade still shows.
        val lighter = when (vowelShade) {
            VowelShade.LIGHTER -> letterKey.luminance() < 0.8f
            else -> letterKey.luminance() < 0.02f
        }
        val fill = if (lighter) lerp(letterKey, Color.White, SHADE) else lerp(letterKey, Color.Black, if (letterKey.luminance() > 0.8f) 0.14f else SHADE)
        return fill to text
    }
    return when (spec.style) {
        KeyStyle.Letter -> letterKey to text
        KeyStyle.Enter -> enterKey to enterIcon
        else -> functionKey to text
    }
}
