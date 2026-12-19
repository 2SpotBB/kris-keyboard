package com.kris.keyboard.voice

/** US dollars per million tokens; [audioIn] is null when the audio price isn't known. */
data class ModelPrice(val textIn: Double, val audioIn: Double?, val out: Double)

sealed interface ModelList {
    data class Ok(val ids: List<String>) : ModelList
    data object BadKey : ModelList
    data class Unreachable(val message: String) : ModelList
}

object Models {
    private val UNUSABLE = listOf("tts", "image", "live", "embedding", "robotics", "computer-use", "audio-dialog", "native-audio")

    fun isTranscribe(id: String) = "transcribe" in id

    private fun usable(id: String) = id.startsWith("gemini") && UNUSABLE.none { it in id }

    /** Models that can take dictation: transcribe models first, then the others A–Z. */
    fun forDictation(ids: List<String>): List<String> =
        ids.filter(::usable).sortedWith(compareBy<String>({ !isTranscribe(it) }, { it }))

    /** Text models for ✨ แก้. */
    fun forFix(ids: List<String>): List<String> = ids.filter { usable(it) && !isTranscribe(it) }.sorted()

    /** Published Gemini API prices, Dec 2026. Longest matching name wins (flash-lite before flash). */
    private val PRICES = listOf(
        "gemini-3.5-transcribe" to ModelPrice(2.0, 2.0, 12.0),
        "gemini-3.5-flash-lite" to ModelPrice(0.30, 0.30, 2.50),
        "gemini-3.5-flash" to ModelPrice(1.50, null, 9.00),
    ).sortedByDescending { it.first.length }

    fun price(id: String): ModelPrice? =
        PRICES.firstOrNull { (name, _) -> id == name || id.startsWith("$name-") }?.second
}
