package com.kris.keyboard.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kris.keyboard.ui.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore("settings")

class Prefs(private val store: DataStore<Preferences>) {

    val theme: Flow<ThemeMode> = read(THEME) { v -> ThemeMode.entries.firstOrNull { it.name == v } ?: ThemeMode.SYSTEM }
    val keyHeightDp: Flow<Int> = store.data.map { it[KEY_HEIGHT] ?: DEFAULT_KEY_HEIGHT }
    val vibrate: Flow<Boolean> = store.data.map { it[VIBRATE] ?: true }
    val nextWord: Flow<Boolean> = store.data.map { it[NEXT_WORD] ?: true }
    val cleanUpSpeech: Flow<Boolean> = store.data.map { it[CLEAN_UP] ?: true }
    val model: Flow<String> = store.data.map { it[MODEL]?.takeIf(String::isNotBlank) ?: DEFAULT_MODEL }
    val vocabulary: Flow<List<String>> =
        store.data.map { p -> p[VOCAB]?.split('\n')?.filter { it.isNotBlank() } ?: DEFAULT_VOCABULARY }
    val encryptedApiKey: Flow<String?> = store.data.map { it[API_KEY] }

    suspend fun setTheme(v: ThemeMode) = store.edit { it[THEME] = v.name }
    suspend fun setKeyHeightDp(v: Int) = store.edit { it[KEY_HEIGHT] = v.coerceIn(MIN_KEY_HEIGHT, MAX_KEY_HEIGHT) }
    suspend fun setVibrate(v: Boolean) = store.edit { it[VIBRATE] = v }
    suspend fun setNextWord(v: Boolean) = store.edit { it[NEXT_WORD] = v }
    suspend fun setCleanUpSpeech(v: Boolean) = store.edit { it[CLEAN_UP] = v }
    suspend fun setModel(v: String) = store.edit { it[MODEL] = v.trim() }
    suspend fun setVocabulary(v: List<String>) = store.edit { it[VOCAB] = v.map(String::trim).filter(String::isNotEmpty).joinToString("\n") }
    suspend fun setEncryptedApiKey(v: String?) = store.edit { if (v == null) it.remove(API_KEY) else it[API_KEY] = v }

    private fun <T> read(key: Preferences.Key<String>, parse: (String?) -> T): Flow<T> = store.data.map { parse(it[key]) }

    companion object {
        const val DEFAULT_KEY_HEIGHT = 46
        const val MIN_KEY_HEIGHT = 40
        const val MAX_KEY_HEIGHT = 56
        const val DEFAULT_MODEL = "gemini-3.5-transcribe"
        val DEFAULT_VOCABULARY = listOf("Example")

        private val THEME = stringPreferencesKey("theme")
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
