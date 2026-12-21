package com.kris.keyboard.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kris.keyboard.ime.Lang
import com.kris.keyboard.ui.KeyTint
import com.kris.keyboard.ui.ThemeMode
import com.kris.keyboard.ui.VowelShade
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore("settings")

class Prefs(private val store: DataStore<Preferences>) {

    val theme: Flow<ThemeMode> = read(THEME) { v -> ThemeMode.entries.firstOrNull { it.name == v } ?: ThemeMode.SYSTEM }
    /** Key height for one language; falls back to the old shared setting, then the default. */
    fun keyHeightDp(lang: Lang): Flow<Int> =
        store.data.map { it[heightKey(lang)] ?: it[KEY_HEIGHT] ?: DEFAULT_KEY_HEIGHT }
    fun letterSizeSp(lang: Lang): Flow<Int> = store.data.map { it[letterKey(lang)] ?: DEFAULT_LETTER_SIZE }
    val vibrate: Flow<Boolean> = store.data.map { it[VIBRATE] ?: true }
    val nextWord: Flow<Boolean> = store.data.map { it[NEXT_WORD] ?: true }
    val cleanUpSpeech: Flow<Boolean> = store.data.map { it[CLEAN_UP] ?: true }
    val model: Flow<String> = store.data.map { it[MODEL]?.takeIf(String::isNotBlank) ?: DEFAULT_MODEL }
    val vocabulary: Flow<List<String>> =
        store.data.map { p -> p[VOCAB]?.split('\n')?.filter { it.isNotBlank() } ?: DEFAULT_VOCABULARY }
    val autoStopMs: Flow<Int> = store.data.map { it[AUTO_STOP] ?: DEFAULT_AUTO_STOP }
    val autocorrect: Flow<Boolean> = store.data.map { it[AUTOCORRECT] ?: true }
    val fixModel: Flow<String> = store.data.map { it[FIX_MODEL]?.takeIf(String::isNotBlank) ?: DEFAULT_FIX_MODEL }
    val encryptedApiKey: Flow<String?> = store.data.map { it[API_KEY] }
    /** Key colours: Enter and Shift, the space bar, and the shade of the Thai vowel keys. */
    val accentTint: Flow<KeyTint> = read(ACCENT_TINT) { v -> KeyTint.entries.firstOrNull { it.name == v } ?: KeyTint.DEFAULT }
    val spaceTint: Flow<KeyTint> = read(SPACE_TINT) { v -> KeyTint.entries.firstOrNull { it.name == v } ?: KeyTint.DEFAULT }
    val vowelShade: Flow<VowelShade> = read(VOWEL_SHADE) { v -> VowelShade.entries.firstOrNull { it.name == v } ?: VowelShade.SAME }
    suspend fun setAccentTint(v: KeyTint) = store.edit { it[ACCENT_TINT] = v.name }
    suspend fun setSpaceTint(v: KeyTint) = store.edit { it[SPACE_TINT] = v.name }
    suspend fun setVowelShade(v: VowelShade) = store.edit { it[VOWEL_SHADE] = v.name }
    /** Quick buttons in the strip: one tap types these. Empty hides the button. */
    val quickAddress: Flow<String> = store.data.map { it[QUICK_ADDRESS] ?: DEFAULT_ADDRESS }
    val quickPayment: Flow<String> = store.data.map { it[QUICK_PAYMENT] ?: "" }
    suspend fun setQuickAddress(v: String) = store.edit { it[QUICK_ADDRESS] = v.trim() }
    suspend fun setQuickPayment(v: String) = store.edit { it[QUICK_PAYMENT] = v.trim() }
    /** Live dictation: words appear while speaking (Gemini Live API). */
    val liveDictation: Flow<Boolean> = store.data.map { it[LIVE] ?: true }
    val liveModel: Flow<String> = store.data.map { it[LIVE_MODEL]?.takeIf(String::isNotBlank) ?: DEFAULT_LIVE_MODEL }
    suspend fun setLiveDictation(v: Boolean) = store.edit { it[LIVE] = v }
    suspend fun setLiveModel(v: String) = store.edit { it[LIVE_MODEL] = v.trim() }

    suspend fun setTheme(v: ThemeMode) = store.edit { it[THEME] = v.name }

    /** Neon RGB: how fast the colours flow (1–10) and how strong the glow is (0–10). */
    val neonSpeed: Flow<Int> = store.data.map { it[NEON_SPEED] ?: 4 }
    val neonGlow: Flow<Int> = store.data.map { it[NEON_GLOW] ?: 6 }
    suspend fun setNeonSpeed(v: Int) = store.edit { it[NEON_SPEED] = v.coerceIn(1, 10) }
    suspend fun setNeonGlow(v: Int) = store.edit { it[NEON_GLOW] = v.coerceIn(0, 10) }
    suspend fun setKeyHeightDp(lang: Lang, v: Int) =
        store.edit { it[heightKey(lang)] = v.coerceIn(MIN_KEY_HEIGHT, MAX_KEY_HEIGHT) }
    suspend fun setLetterSizeSp(lang: Lang, v: Int) =
        store.edit { it[letterKey(lang)] = v.coerceIn(MIN_LETTER_SIZE, MAX_LETTER_SIZE) }
    suspend fun setVibrate(v: Boolean) = store.edit { it[VIBRATE] = v }
    suspend fun setNextWord(v: Boolean) = store.edit { it[NEXT_WORD] = v }
    suspend fun setCleanUpSpeech(v: Boolean) = store.edit { it[CLEAN_UP] = v }
    suspend fun setModel(v: String) = store.edit { it[MODEL] = v.trim() }
    suspend fun setVocabulary(v: List<String>) = store.edit { it[VOCAB] = v.map(String::trim).filter(String::isNotEmpty).joinToString("\n") }
    suspend fun setAutoStopMs(v: Int) = store.edit { it[AUTO_STOP] = v.coerceIn(MIN_AUTO_STOP, MAX_AUTO_STOP) }
    suspend fun setAutocorrect(v: Boolean) = store.edit { it[AUTOCORRECT] = v }
    suspend fun setFixModel(v: String) = store.edit { it[FIX_MODEL] = v.trim() }
    suspend fun setEncryptedApiKey(v: String?) = store.edit { if (v == null) it.remove(API_KEY) else it[API_KEY] = v }

    private fun <T> read(key: Preferences.Key<String>, parse: (String?) -> T): Flow<T> = store.data.map { parse(it[key]) }

    companion object {
        const val DEFAULT_KEY_HEIGHT = 46
        const val MIN_KEY_HEIGHT = 40
        const val MAX_KEY_HEIGHT = 56
        const val DEFAULT_FIX_MODEL = "gemini-3.5-flash-lite"
        const val DEFAULT_LIVE_MODEL = "gemini-3.5-transcribe-live"
        /** Empty: the owner types their own in Settings → Quick buttons. */
        const val DEFAULT_ADDRESS = ""
        private val QUICK_ADDRESS = stringPreferencesKey("quick_address")
        private val QUICK_PAYMENT = stringPreferencesKey("quick_payment")
        private val LIVE = booleanPreferencesKey("live_dictation")
        private val LIVE_MODEL = stringPreferencesKey("live_model")
        private val AUTOCORRECT = booleanPreferencesKey("autocorrect")
        private val FIX_MODEL = stringPreferencesKey("fix_model")
        const val DEFAULT_AUTO_STOP = 1_500
        const val MIN_AUTO_STOP = 1_000
        const val MAX_AUTO_STOP = 3_000
        private val AUTO_STOP = intPreferencesKey("auto_stop_ms")
        const val DEFAULT_LETTER_SIZE = 24
        const val MIN_LETTER_SIZE = 16
        const val MAX_LETTER_SIZE = 32
        private fun heightKey(lang: Lang) = intPreferencesKey("key_height_dp_" + lang.name.lowercase())
        private fun letterKey(lang: Lang) = intPreferencesKey("letter_size_sp_" + lang.name.lowercase())
        const val DEFAULT_MODEL = "gemini-3.5-transcribe"
        /** Empty: names for dictation are added in Settings. */
        val DEFAULT_VOCABULARY = emptyList<String>()

        private val THEME = stringPreferencesKey("theme")
        private val ACCENT_TINT = stringPreferencesKey("accent_tint")
        private val SPACE_TINT = stringPreferencesKey("space_tint")
        private val VOWEL_SHADE = stringPreferencesKey("vowel_shade")
        private val NEON_SPEED = intPreferencesKey("neon_speed")
        private val NEON_GLOW = intPreferencesKey("neon_glow")
        private val KEY_HEIGHT = intPreferencesKey("key_height_dp")
        private val VIBRATE = booleanPreferencesKey("vibrate")
        private val NEXT_WORD = booleanPreferencesKey("next_word")
        private val CLEAN_UP = booleanPreferencesKey("clean_up_speech")
        private val MODEL = stringPreferencesKey("model")
        private val VOCAB = stringPreferencesKey("vocabulary")
        private val API_KEY = stringPreferencesKey("api_key_enc")

        /** One Prefs per process, shared by the keyboard and the settings screen. */
        fun of(context: Context): Prefs = instance ?: synchronized(this) {
            instance ?: Prefs(context.applicationContext.settingsStore).also { instance = it }
        }
        @Volatile private var instance: Prefs? = null
    }
}
