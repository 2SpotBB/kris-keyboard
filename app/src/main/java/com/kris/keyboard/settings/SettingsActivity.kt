package com.kris.keyboard.settings

import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kris.keyboard.ui.ThemeMode
import com.kris.keyboard.ime.Lang
import com.kris.keyboard.suggest.AssistHolder
import com.kris.keyboard.voice.GeminiClient
import com.kris.keyboard.voice.KeyCheck
import okhttp3.OkHttpClient
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs.of(this)
        val keyStore = SecureKeyStore(prefs, AndroidKeystoreProvider())
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) { SettingsScreen(prefs, keyStore) }
            }
        }
    }

    internal fun keyboardEnabled(): Boolean =
        getSystemService(InputMethodManager::class.java).enabledInputMethodList.any { it.packageName == packageName }

    internal fun keyboardSelected(): Boolean =
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.startsWith(packageName) == true

    internal fun micAllowed(): Boolean =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    @Composable
    private fun SettingsScreen(prefs: Prefs, keyStore: SecureKeyStore) {
        val scope = rememberCoroutineScope()
        val lifecycleOwner = LocalLifecycleOwner.current
        var refresh by remember { mutableIntStateOf(0) }
        LaunchedEffect(lifecycleOwner) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) { refresh++ }
        }
        val enabled = remember(refresh) { keyboardEnabled() }
        val selected = remember(refresh) { keyboardSelected() }
        var mic by remember(refresh) { mutableStateOf(micAllowed()) }
        val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { mic = it }

        var savedKeyTail by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(Unit) { savedKeyTail = keyStore.load()?.takeLast(4) }
        var keyInput by remember { mutableStateOf("") }
        var keyError by remember { mutableStateOf(false) }

        val theme by prefs.theme.collectAsState(ThemeMode.SYSTEM)
        val thHeight by prefs.keyHeightDp(Lang.TH).collectAsState(Prefs.DEFAULT_KEY_HEIGHT)
        val enHeight by prefs.keyHeightDp(Lang.EN).collectAsState(Prefs.DEFAULT_KEY_HEIGHT)
        val thLetter by prefs.letterSizeSp(Lang.TH).collectAsState(Prefs.DEFAULT_LETTER_SIZE)
        val enLetter by prefs.letterSizeSp(Lang.EN).collectAsState(Prefs.DEFAULT_LETTER_SIZE)
        val autoStop by prefs.autoStopMs.collectAsState(Prefs.DEFAULT_AUTO_STOP)
        val autocorrect by prefs.autocorrect.collectAsState(true)
        var fixModelText by remember { mutableStateOf("") }
        var cleared by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { fixModelText = prefs.fixModel.first() }
        var keyCheck by remember { mutableStateOf<String?>(null) }
        val gemini = remember { GeminiClient(OkHttpClient()) }
        val usage = remember { com.kris.keyboard.usage.UsageStore.get(this@SettingsActivity) }
        suspend fun loadModels(): com.kris.keyboard.voice.ModelList =
            keyStore.load()?.let { gemini.listModels(it) } ?: com.kris.keyboard.voice.ModelList.BadKey
        val vibrate by prefs.vibrate.collectAsState(true)
        val cleanUp by prefs.cleanUpSpeech.collectAsState(true)
        var modelText by remember { mutableStateOf("") }
        var vocabText by remember { mutableStateOf("") }
        LaunchedEffect(Unit) {
            modelText = prefs.model.first()
            vocabText = prefs.vocabulary.first().joinToString(", ")
        }

        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Kris Keyboard", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            val ready = enabled && selected
            Text(
                if (ready) "Active keyboard" + if (mic) " · microphone allowed" else "" else "Not set up yet",
                color = if (ready) Color(0xFF1E7A45) else MaterialTheme.colorScheme.error,
                fontSize = 13.sp,
            )

            if (!ready || !mic) {
                Section("Set up") {
                    if (!enabled) Button(
                        onClick = { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("1. Enable Kris Keyboard") }
                    if (enabled && !selected) Button(
                        onClick = { getSystemService(InputMethodManager::class.java).showInputMethodPicker() },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("2. Switch keyboard to Kris Keyboard") }
                    if (!mic) TextButton(onClick = { askMic.launch(Manifest.permission.RECORD_AUDIO) }) {
                        Text("Allow microphone (for voice typing)")
                    }
                }
            }

            Section("Voice · Gemini") {
                Text(if (savedKeyTail != null) "API key saved (…$savedKeyTail)" else "No API key yet", fontSize = 14.sp)
                keyCheck?.let { Text(it, fontSize = 13.sp) }
                if (keyError) Text("Couldn't save the key. Please try again.", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text(if (savedKeyTail != null) "Replace API key" else "API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = keyInput.isNotBlank(), onClick = {
                        val k = keyInput.trim()
                        scope.launch {
                            if (keyStore.save(k)) { savedKeyTail = k.takeLast(4); keyInput = ""; keyError = false } else keyError = true
                        }
                    }) { Text("Save key") }
                    if (savedKeyTail != null) TextButton(onClick = {
                        scope.launch { keyStore.clear(); savedKeyTail = null }
                    }) { Text("Remove") }
                    if (savedKeyTail != null) TextButton(onClick = {
                        keyCheck = "Checking…"
                        scope.launch {
                            val key = keyStore.load()
                            keyCheck = if (key == null) "No key saved" else when (val r = gemini.checkKey(key, prefs.model.first())) {
                                KeyCheck.Ok -> "✓ Key works and the model was found"
                                KeyCheck.BadKey -> "✗ Gemini rejected this key"
                                KeyCheck.ModelNotFound -> "✗ Key works, but the model name was not found"
                                is KeyCheck.Unreachable -> "✗ Couldn't reach Gemini: ${r.message}"
                            }
                        }
                    }) { Text("Test key") }
                }
                ModelPicker("Dictation model", modelText, com.kris.keyboard.voice.Models::forDictation, load = ::loadModels) { id ->
                    modelText = id
                    scope.launch { prefs.setModel(id) }
                    usage.setPricing(withDictationPrice(usage.pricing, id))
                }
                SwitchRow("Clean up speech", "Removes “umm”, fixes self-corrections", cleanUp) {
                    scope.launch { prefs.setCleanUpSpeech(it) }
                }
                val live by prefs.liveDictation.collectAsState(true)
                SwitchRow("Live text while speaking", "Words appear as you talk and are typed in when you stop. " +
                    "If live fails, the recording is transcribed as before.", live) {
                    scope.launch { prefs.setLiveDictation(it) }
                }
                if (live) {
                    var liveModelText by remember { mutableStateOf("") }
                    LaunchedEffect(Unit) { liveModelText = prefs.liveModel.first() }
                    OutlinedTextField(
                        value = liveModelText,
                        onValueChange = { v -> liveModelText = v; scope.launch { prefs.setLiveModel(v) } },
                        label = { Text("Live model") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text("Stop after a pause of %.1f s".format(java.util.Locale.US, autoStop / 1000.0), fontSize = 14.sp)
                Slider(
                    value = autoStop.toFloat(),
                    onValueChange = { v -> scope.launch { prefs.setAutoStopMs((v / 250).toInt() * 250) } },
                    valueRange = Prefs.MIN_AUTO_STOP.toFloat()..Prefs.MAX_AUTO_STOP.toFloat(),
                    steps = 7,
                )
                OutlinedTextField(
                    value = vocabText,
                    onValueChange = { v -> vocabText = v; scope.launch { prefs.setVocabulary(v.split(',')) } },
                    label = { Text("Custom vocabulary (comma separated)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Section("Typing") {
                val neonSpeed by prefs.neonSpeed.collectAsState(4)
                val neonGlow by prefs.neonGlow.collectAsState(6)
                ThemePicker(theme, neonSpeed, neonGlow,
                    onTheme = { scope.launch { prefs.setTheme(it) } },
                    onSpeed = { scope.launch { prefs.setNeonSpeed(it) } },
                    onGlow = { scope.launch { prefs.setNeonGlow(it) } })
                val accentTint by prefs.accentTint.collectAsState(com.kris.keyboard.ui.KeyTint.DEFAULT)
                val spaceTint by prefs.spaceTint.collectAsState(com.kris.keyboard.ui.KeyTint.DEFAULT)
                val vowelShade by prefs.vowelShade.collectAsState(com.kris.keyboard.ui.VowelShade.SAME)
                KeyColourPicker(accentTint, spaceTint, vowelShade,
                    onAccent = { scope.launch { prefs.setAccentTint(it) } },
                    onSpace = { scope.launch { prefs.setSpaceTint(it) } },
                    onVowels = { scope.launch { prefs.setVowelShade(it) } })
                SizeSliders("Thai keyboard (ไทย)", thHeight, thLetter,
                    { scope.launch { prefs.setKeyHeightDp(Lang.TH, it) } },
                    { scope.launch { prefs.setLetterSizeSp(Lang.TH, it) } })
                SizeSliders("English keyboard", enHeight, enLetter,
                    { scope.launch { prefs.setKeyHeightDp(Lang.EN, it) } },
                    { scope.launch { prefs.setLetterSizeSp(Lang.EN, it) } })
                SwitchRow("Vibrate on key press", null, vibrate) { scope.launch { prefs.setVibrate(it) } }
                SwitchRow("Autocorrect", "Fixes typos when you press space; Delete undoes", autocorrect) {
                    scope.launch { prefs.setAutocorrect(it) }
                }
                ModelPicker("✨ model (spelling fix, translate)", fixModelText, com.kris.keyboard.voice.Models::forFix, load = ::loadModels) { id ->
                    fixModelText = id
                    scope.launch { prefs.setFixModel(id) }
                    usage.setPricing(withFixPrice(usage.pricing, id))
                }
            }

            Section("Shortcuts") {
                val shortcuts = remember { com.kris.keyboard.shortcuts.ShortcutStore.get(this@SettingsActivity) }
                val items by shortcuts.items.collectAsState()
                ShortcutsSection(items, onSave = shortcuts::put, onRemove = shortcuts::remove)
            }

            Section("Quick buttons") {
                Text("🏠 and $ sit next to 📋 in the keyboard; one tap types this text. Leave one empty to hide it.", fontSize = 13.sp)
                var address by remember { mutableStateOf<String?>(null) }
                var payment by remember { mutableStateOf<String?>(null) }
                LaunchedEffect(Unit) { address = prefs.quickAddress.first(); payment = prefs.quickPayment.first() }
                OutlinedTextField(
                    value = address ?: "", onValueChange = { v -> address = v; scope.launch { prefs.setQuickAddress(v) } },
                    label = { Text("🏠 Address") }, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = payment ?: "", onValueChange = { v -> payment = v; scope.launch { prefs.setQuickPayment(v) } },
                    label = { Text("$ Payment number (bank account or PromptPay)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Section("Usage") {
                UsageCard(
                    store = usage,
                    refresh = refresh + modelText.hashCode() + fixModelText.hashCode(),
                    onOpenStudio = {
                        startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://aistudio.google.com/usage")))
                    },
                )
            }

            Section("Your data") {
                Text("Learned words are stored on this phone only.", fontSize = 13.sp)
                TextButton(onClick = {
                    scope.launch(kotlinx.coroutines.Dispatchers.IO) { AssistHolder.userWords(this@SettingsActivity).clear() }
                    cleared = true
                }) { Text(if (cleared) "Learned words cleared" else "Clear learned words") }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Text(title.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

/** Theme chips; Neon RGB adds its lighting speed and glow sliders. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ThemePicker(theme: ThemeMode, speed: Int, glow: Int, onTheme: (ThemeMode) -> Unit, onSpeed: (Int) -> Unit, onGlow: (Int) -> Unit) {
    Text("Theme", fontSize = 14.sp)
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            ThemeMode.SYSTEM to "Follow system", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark",
            ThemeMode.NEON to "Neon RGB", ThemeMode.APPLE_LIGHT to "Apple light", ThemeMode.APPLE_DARK to "Apple dark",
            ThemeMode.NEON_3D to "Neon 3D",
        )
            .forEach { (mode, label) -> FilterChip(selected = theme == mode, onClick = { onTheme(mode) }, label = { Text(label) }) }
    }
    if (theme == ThemeMode.NEON || theme == ThemeMode.NEON_3D) {
        Text("Rainbow lighting that flows across the keys. Runs only while the keyboard is open.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Lighting speed: $speed", fontSize = 14.sp)
        Slider(value = speed.toFloat(), onValueChange = { onSpeed(it.toInt()) }, valueRange = 1f..10f, steps = 8)
        Text("Glow: $glow", fontSize = 14.sp)
        Slider(value = glow.toFloat(), onValueChange = { onGlow(it.toInt()) }, valueRange = 0f..10f, steps = 9)
    }
}

/** Settings → Key colours: a colour for Enter and Shift, one for the space bar, and the shade of Thai vowel keys. */
@Composable
fun KeyColourPicker(
    accent: com.kris.keyboard.ui.KeyTint,
    space: com.kris.keyboard.ui.KeyTint,
    vowels: com.kris.keyboard.ui.VowelShade,
    onAccent: (com.kris.keyboard.ui.KeyTint) -> Unit,
    onSpace: (com.kris.keyboard.ui.KeyTint) -> Unit,
    onVowels: (com.kris.keyboard.ui.VowelShade) -> Unit,
) {
    Text("Key colours", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
    Text("Enter and Shift", fontSize = 14.sp)
    TintRow("accent", accent, onAccent)
    Text("Space bar", fontSize = 14.sp)
    TintRow("space", space, onSpace)
    Text("Thai vowel and tone keys", fontSize = 14.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(com.kris.keyboard.ui.VowelShade.SAME to "Same", com.kris.keyboard.ui.VowelShade.LIGHTER to "Lighter",
            com.kris.keyboard.ui.VowelShade.DARKER to "Darker")
            .forEach { (v, label) -> FilterChip(selected = vowels == v, onClick = { onVowels(v) }, label = { Text(label) }) }
    }
}

@Composable
private fun TintRow(tag: String, selected: com.kris.keyboard.ui.KeyTint, onPick: (com.kris.keyboard.ui.KeyTint) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        com.kris.keyboard.ui.KeyTint.entries.forEach { t ->
            FilterChip(
                selected = selected == t, onClick = { onPick(t) }, label = { Text(t.label) },
                modifier = Modifier.testTag("$tag:${t.name}"),
                leadingIcon = t.color?.let { c ->
                    { androidx.compose.foundation.layout.Box(Modifier.size(14.dp).background(c, androidx.compose.foundation.shape.CircleShape)) }
                },
            )
        }
    }
}

@Composable
private fun SizeSliders(title: String, height: Int, letter: Int, onHeight: (Int) -> Unit, onLetter: (Int) -> Unit) {
    Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
    Text("Key height: $height dp", fontSize = 14.sp)
    Slider(
        value = height.toFloat(), onValueChange = { onHeight(it.toInt()) },
        valueRange = Prefs.MIN_KEY_HEIGHT.toFloat()..Prefs.MAX_KEY_HEIGHT.toFloat(),
        steps = Prefs.MAX_KEY_HEIGHT - Prefs.MIN_KEY_HEIGHT - 1,
    )
    Text("Letter size: $letter", fontSize = 14.sp)
    Slider(
        value = letter.toFloat(), onValueChange = { onLetter(it.toInt()) },
        valueRange = Prefs.MIN_LETTER_SIZE.toFloat()..Prefs.MAX_LETTER_SIZE.toFloat(),
        steps = Prefs.MAX_LETTER_SIZE - Prefs.MIN_LETTER_SIZE - 1,
    )
}

@Composable
private fun SwitchRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (sub != null) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
