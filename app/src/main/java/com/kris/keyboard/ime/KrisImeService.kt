package com.kris.keyboard.ime

import android.inputmethodservice.InputMethodService
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.remember
import com.kris.keyboard.layout.LayoutId
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.lifecycle.lifecycleScope
import com.kris.keyboard.layout.KeyAction
import com.kris.keyboard.layout.Layouts
import com.kris.keyboard.settings.AndroidKeystoreProvider
import com.kris.keyboard.settings.SecureKeyStore
import com.kris.keyboard.settings.SettingsActivity
import com.kris.keyboard.ui.SuggestionStrip
import com.kris.keyboard.ui.VoicePanel
import com.kris.keyboard.voice.FileClipStore
import com.kris.keyboard.voice.GeminiClient
import com.kris.keyboard.voice.MicRecorder
import com.kris.keyboard.voice.TranscribeResult
import com.kris.keyboard.voice.VoiceController
import com.kris.keyboard.voice.VoiceState
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import kotlinx.coroutines.Job
import com.kris.keyboard.suggest.AssistHolder
import com.kris.keyboard.suggest.FixController
import com.kris.keyboard.suggest.FixResult
import com.kris.keyboard.suggest.FixState
import com.kris.keyboard.suggest.GeminiFixClient
import com.kris.keyboard.suggest.Suggestions
import com.kris.keyboard.ui.FixCard
import com.kris.keyboard.emoji.EmojiSession
import com.kris.keyboard.ui.EmojiSearchBar
import com.kris.keyboard.ui.EmojiTopBar
import com.kris.keyboard.ui.EmojiPanel
import com.kris.keyboard.settings.Prefs
import com.kris.keyboard.ui.KeyboardView
import com.kris.keyboard.ui.ThemeMode
import androidx.compose.runtime.Composable
import com.kris.keyboard.ui.ProvideLighting
import com.kris.keyboard.ui.LightingClock
import com.kris.keyboard.ui.Lighting
import com.kris.keyboard.ui.keyboardColors
import com.kris.keyboard.ui.withKeyColours

class KrisImeService : InputMethodService(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedState = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    private var selStart = -1
    private var selEnd = -1
    private val output = InputConnectionOutput(
        { currentInputConnection },
        { currentInputEditorInfo },
        { if (selStart < 0 || selEnd < 0) null else selStart != selEnd },
        { selEnd },
    )
    private val controller = KeyboardController(output, { System.currentTimeMillis() })
    private var keyboardView: View? = null

    private val prefs by lazy { Prefs.of(this) }
    private val keyStore by lazy { SecureKeyStore(prefs, AndroidKeystoreProvider()) }
    private var vibrate = true
    private val notice = MutableStateFlow<String?>(null)
    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).callTimeout(120, TimeUnit.SECONDS).build()
    }
    private val usage by lazy { com.kris.keyboard.usage.UsageStore.get(this) }
    private val gemini by lazy { GeminiClient(http).also { c -> c.onUsage = { u -> usage.recordDictation(u) } } }
    private val mic = MicRecorder()
    private val geminiLive by lazy {
        // Live dictation keeps one socket open while Kris speaks: no read timeout, pings keep it alive.
        val wsHttp = http.newBuilder().readTimeout(0, TimeUnit.MILLISECONDS).pingInterval(15, TimeUnit.SECONDS).build()
        com.kris.keyboard.voice.GeminiLive(wsHttp).also { c -> c.onUsage = { u -> usage.recordDictation(u) } }
    }
    /** Key, model and vocabulary for the next live session; null when live dictation is off. */
    @Volatile private var liveConfig: Triple<String, String, List<String>>? = null
    private val voice by lazy {
        VoiceController(
            scope = lifecycleScope,
            out = output,
            recorder = mic,
            transcribe = { wav ->
                withContext(Dispatchers.Default) {
                    val key = keyStore.load()
                    if (key == null) TranscribeResult.BadKey
                    else gemini.transcribe(
                        wav, key, prefs.model.first(), prefs.cleanUpSpeech.first(), prefs.vocabulary.first(),
                    )
                }
            },
            clips = FileClipStore(cacheDir),
            now = { SystemClock.elapsedRealtime() },
            live = { onText ->
                liveConfig?.let { (key, model, vocab) -> runCatching { geminiLive.start(key, model, vocab, onText) }.getOrNull() }
            },
        )
    }

    private val lightingClock = LightingClock()

    // --- Emoji ---
    private val emojiData = MutableStateFlow<com.kris.keyboard.emoji.EmojiData?>(null)
    private val emoji by lazy {
        com.kris.keyboard.emoji.EmojiSession(com.kris.keyboard.emoji.EmojiPrefs.get(this), { controller.learning }) { e ->
            haptic(); controller.insert(e); refreshSuggestions()
        }
    }

    private fun openEmoji() {
        fixer.dismiss()
        clipOpen.value = false
        emoji.open()
    }

    // --- Clipboard history ---
    private val clips by lazy { com.kris.keyboard.clipboard.ClipHistory.get(this) }
    private val clipOpen = MutableStateFlow(false)
    private val pasteOffer = MutableStateFlow<String?>(null)
    private var offerJob: Job? = null
    private val clipListener = android.content.ClipboardManager.OnPrimaryClipChangedListener { onClipChanged() }

    private fun onClipChanged() {
        val cm = getSystemService(android.content.ClipboardManager::class.java) ?: return
        val clip = runCatching { cm.primaryClip }.getOrNull() ?: return
        if (clip.itemCount == 0) return
        val sensitive = clip.description?.extras?.getBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE) == true
        val field = controller.state.value.field
        val text = com.kris.keyboard.clipboard.ClipFilter.accept(
            runCatching { clip.getItemAt(0).text }.getOrNull(), sensitive,
            inPasswordField = field == FieldKind.PASSWORD || field == FieldKind.PIN,
        ) ?: return
        lifecycleScope.launch(Dispatchers.IO) { clips.add(text) }
        pasteOffer.value = text
        offerJob?.cancel()
        offerJob = lifecycleScope.launch {
            kotlinx.coroutines.delay(PASTE_OFFER_MS)
            if (pasteOffer.value == text) pasteOffer.value = null
        }
    }

    private fun paste(text: String) {
        haptic()
        pasteOffer.value = null
        clipOpen.value = false
        controller.insert(text)
        refreshSuggestions()
    }

    private fun openClipboard() {
        fixer.dismiss()
        emoji.close()
        clipOpen.value = true
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun onMic() {
        notice.value = null
        emoji.close()
        clipOpen.value = false
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        lifecycleScope.launch {
            val key = keyStore.load()
            if (key == null) notice.value = "Add your Gemini key in Settings"
            else if (isInputViewShown) {
                liveConfig = if (prefs.liveDictation.first()) Triple(key, prefs.liveModel.first(), prefs.vocabulary.first()) else null
                mic.silenceMs = prefs.autoStopMs.first().toLong()
                gemini.warmUp()
                voice.start()
            }
        }
    }

    private fun onKey(action: KeyAction) {
        notice.value = null
        pasteOffer.value = null
        if (fixer.state.value is FixState.Choosing) fixer.dismiss()
        voice.dismissMessage()
        if (action == KeyAction.Emoji) { openEmoji(); return }
        controller.onKey(action)
        refreshSuggestions()
    }

    // --- Suggestions, autocorrect, ✨ แก้ ---
    private val suggestions = MutableStateFlow(Suggestions.NONE)
    private val shortcutHit = MutableStateFlow<String?>(null)
    private val shortcutStore by lazy { com.kris.keyboard.shortcuts.ShortcutStore.get(this) }
    private val hasText = MutableStateFlow(false)
    private var suggestJob: Job? = null
    private val fixClient by lazy { GeminiFixClient(http).also { c -> c.onUsage = { u -> usage.recordFix(u) } } }
    private val fixer by lazy {
        FixController(lifecycleScope, output) { text, mode ->
            withContext(Dispatchers.Default) {
                val key = keyStore.load()
                if (key == null) FixResult.BadKey else fixClient.fix(text, key, prefs.fixModel.first(), mode)
            }
        }
    }

    /** Latest request wins; runs off the main thread so keys never wait for the dictionary. */
    private fun refreshSuggestions() {
        suggestJob?.cancel()
        suggestJob = lifecycleScope.launch {
            val (s, text) = withContext(Dispatchers.Default) {
                controller.suggestions() to FixController.canFix(output)
            }
            suggestions.value = s
            hasText.value = text
            shortcutHit.value = controller.shortcutHere()
            // Then, without holding up the strip: fix a Thai typo already typed past.
            val found = withContext(Dispatchers.Default) { controller.findSettled() }
            if (found != null && controller.applySettled(found)) suggestions.value = withContext(Dispatchers.Default) { controller.suggestions() }
        }
    }

    private fun onPick(word: String) {
        if (word == shortcutHit.value && controller.pickShortcut()) { refreshSuggestions(); return }
        controller.pickSuggestion(word)
        refreshSuggestions()
    }

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleScope.launch {
            emojiData.value = withContext(Dispatchers.IO) {
                // A broken asset must never take the keyboard down: fall back to an empty panel.
                runCatching { com.kris.keyboard.emoji.EmojiData.load(this@KrisImeService) }
                    .getOrElse { com.kris.keyboard.emoji.EmojiData(emptyList()) }
            }
        }
        controller.shortcuts = { token -> shortcutStore.find(token)?.text }
        getSystemService(android.content.ClipboardManager::class.java)?.addPrimaryClipChangedListener(clipListener)
        lifecycleScope.launch {
            val assist = withContext(Dispatchers.IO) { AssistHolder.load(this@KrisImeService) }
            controller.assist = assist
            prefs.autocorrect.collect { assist.autocorrect = it }
        }
    }

    override fun onCreateInputView(): View {
        window.window?.decorView?.let { decor ->
            decor.setViewTreeLifecycleOwner(this)
            decor.setViewTreeViewModelStoreOwner(this)
            decor.setViewTreeSavedStateRegistryOwner(this)
        }
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@KrisImeService)
            setViewTreeViewModelStoreOwner(this@KrisImeService)
            setViewTreeSavedStateRegistryOwner(this@KrisImeService)
            setContent {
                val theme by prefs.theme.collectAsState(ThemeMode.SYSTEM)
                val neonSpeed by prefs.neonSpeed.collectAsState(4)
                val neonGlow by prefs.neonGlow.collectAsState(6)
                val lighting = if (theme == ThemeMode.NEON || theme == ThemeMode.NEON_3D) Lighting(neonSpeed, neonGlow) else null
                // Neon RGB: one lighting clock for the whole keyboard; it runs only while the keyboard is shown.
                ProvideLighting(lighting, lightingClock) { screen(theme, lighting) }
            }
        }
        keyboardView = view
        return view
    }

    @Composable
    private fun screen(theme: ThemeMode, lighting: Lighting?) { run screen@{
                val state by controller.state.collectAsState()
                val autoStopMs by prefs.autoStopMs.collectAsState(Prefs.DEFAULT_AUTO_STOP)
                val sizeLang = when (state.layout) {
                    LayoutId.EN, LayoutId.EN_SHIFT -> Lang.EN
                    LayoutId.TH, LayoutId.TH_SHIFT -> Lang.TH
                    else -> state.lang
                }
                val keyHeightDp by remember(sizeLang) { prefs.keyHeightDp(sizeLang) }.collectAsState(Prefs.DEFAULT_KEY_HEIGHT)
                val letterSp by remember(sizeLang) { prefs.letterSizeSp(sizeLang) }.collectAsState(Prefs.DEFAULT_LETTER_SIZE)
                val vib by prefs.vibrate.collectAsState(true)
                vibrate = vib
                val voiceState by voice.state.collectAsState()
                val liveText by voice.liveText.collectAsState()
                val chip by voice.chip.collectAsState()
                val tookMs by voice.lastTranscribeMs.collectAsState()
                val note by notice.collectAsState()
                val sugg by suggestions.collectAsState()
                val textThere by hasText.collectAsState()
                val shortcut by shortcutHit.collectAsState()
                val offer by pasteOffer.collectAsState()
                val quickAddress by prefs.quickAddress.collectAsState("")
                val quickPayment by prefs.quickPayment.collectAsState("")
                val fixState by fixer.state.collectAsState()
                val fixMode by fixer.mode.collectAsState()
                val textField = state.field == FieldKind.TEXT
                val accentTint by prefs.accentTint.collectAsState(com.kris.keyboard.ui.KeyTint.DEFAULT)
                val spaceTint by prefs.spaceTint.collectAsState(com.kris.keyboard.ui.KeyTint.DEFAULT)
                val vowelShade by prefs.vowelShade.collectAsState(com.kris.keyboard.ui.VowelShade.SAME)
                val colors = keyboardColors(theme).let { if (lighting != null) it.copy(lighting = lighting) else it }
                    .withKeyColours(accentTint, spaceTint, vowelShade)
                val listening = voiceState is VoiceState.Recording || voiceState is VoiceState.Transcribing
                val mode by emoji.mode.collectAsState()
                val data by emojiData.collectAsState()
                val tones by emoji.tones.collectAsState()
                if (mode == EmojiSession.Mode.SEARCH && !listening) {
                    val sState by emoji.searchKeys.state.collectAsState()
                    val query by emoji.query.collectAsState()
                    val results = remember(query, data, tones) { emoji.results(data) }
                    val sLang = if (sState.layout == LayoutId.TH || sState.layout == LayoutId.TH_SHIFT) Lang.TH else Lang.EN
                    val sHeight by remember(sLang) { prefs.keyHeightDp(sLang) }.collectAsState(Prefs.DEFAULT_KEY_HEIGHT)
                    val sLetter by remember(sLang) { prefs.letterSizeSp(sLang) }.collectAsState(Prefs.DEFAULT_LETTER_SIZE)
                    KeyboardView(
                        layout = Layouts.get(sState.layout),
                        state = sState,
                        colors = colors,
                        keyHeight = sHeight.dp,
                        letterSize = sLetter.sp,
                        strip = {
                            EmojiSearchBar(query, results, colors, onEmoji = emoji::type, onBack = emoji::backToPanel)
                        },
                        onKey = emoji::onSearchKey,
                        onHaptic = ::haptic,
                    )
                    return@screen
                }
                val clipboardOpen by clipOpen.collectAsState()
                val canClip = state.field != FieldKind.PASSWORD && state.field != FieldKind.PIN
                if (clipboardOpen && canClip && !listening && mode == EmojiSession.Mode.OFF) {
                    val clipItems by clips.items.collectAsState()
                    KeyboardView(
                        layout = Layouts.get(state.layout),
                        state = state,
                        colors = colors,
                        keyHeight = keyHeightDp.dp,
                        letterSize = letterSp.sp,
                        strip = {
                            com.kris.keyboard.ui.ClipboardTopBar(colors,
                                onClear = { lifecycleScope.launch(Dispatchers.IO) { clips.clearUnpinned() } },
                                onClose = { clipOpen.value = false })
                        },
                        onKey = ::onKey,
                        onHaptic = ::haptic,
                        overlay = { h ->
                            com.kris.keyboard.ui.ClipboardPanel(
                                items = clipItems, colors = colors, height = h,
                                onPaste = ::paste,
                                onPin = { t, on -> lifecycleScope.launch(Dispatchers.IO) { clips.pin(t, on) } },
                                onRemove = { t -> lifecycleScope.launch(Dispatchers.IO) { clips.remove(t) } },
                                onAbc = { clipOpen.value = false },
                            )
                        },
                    )
                    return@screen
                }
                if (mode == EmojiSession.Mode.PANEL && !listening) {
                    val recent by emoji.shownRecents.collectAsState()
                    KeyboardView(
                        layout = Layouts.get(state.layout),
                        state = state,
                        colors = colors,
                        keyHeight = keyHeightDp.dp,
                        letterSize = letterSp.sp,
                        strip = {
                            EmojiTopBar(colors, recent, onSearch = { emoji.openSearch(controller.state.value.lang) }, onEmoji = emoji::type)
                        },
                        onKey = ::onKey,
                        onHaptic = ::haptic,
                        overlay = { h ->
                            EmojiPanel(
                                data = data, toneOf = { tones[it] }, colors = colors, height = h,
                                onEmoji = emoji::type,
                                onTone = emoji::pickTone,
                                onDelete = { haptic(); controller.onKey(KeyAction.Delete); refreshSuggestions() },
                                onAbc = emoji::close,
                            )
                        },
                    )
                    return@screen
                }
                KeyboardView(
                    layout = Layouts.get(state.layout),
                    state = state,
                    colors = colors,
                    keyHeight = keyHeightDp.dp,
                    letterSize = letterSp.sp,
                    strip = {
                        val choosing = fixState as? FixState.Choosing
                        if (choosing != null) com.kris.keyboard.ui.FixActions(
                            translate = choosing.translate, colors = colors,
                            onPick = { m -> fixer.start(m) }, onClose = fixer::dismiss,
                        ) else if (fixState != FixState.Idle) FixCard(
                            state = fixState, colors = colors, mode = fixMode,
                            onApply = { fixer.apply(); refreshSuggestions() }, onDismiss = fixer::dismiss,
                        ) else SuggestionStrip(
                            chip = chip,
                            notice = note ?: (voiceState as? VoiceState.Error)?.message,
                            showMic = state.field != FieldKind.PASSWORD && state.field != FieldKind.PIN && !listening,
                            colors = colors,
                            tookMs = tookMs,
                            onMic = ::onMic,
                            onUndo = voice::undo,
                            onRetry = voice::retry,
                            onSettings = ::openSettings,
                            words = (listOfNotNull(shortcut) + if (textField) sugg.words.filter { it != shortcut } else emptyList()).take(3),
                            onPick = ::onPick,
                            showFix = textField && textThere && !listening,
                            onFix = fixer::open,
                            showClipboard = canClip && !listening,
                            onClipboard = ::openClipboard,
                            pasteChip = if (canClip) offer?.let(com.kris.keyboard.clipboard.ClipFilter::preview) else null,
                            onPasteChip = { offer?.let(::paste) },
                            quickAddress = quickAddress, quickPayment = quickPayment,
                            onQuick = { t -> haptic(); controller.insert(t); refreshSuggestions() },
                        )
                    },
                    onKey = ::onKey,
                    onHaptic = ::haptic,
                    overlay = if (listening) { h ->
                        VoicePanel(
                            state = voiceState, colors = colors, height = h,
                            onStop = voice::stop, onCancel = voice::cancel, onKeyboard = voice::cancel,
                            autoStopMs = autoStopMs.toLong(),
                            live = liveText,
                        )
                    } else null,
                )
    } }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!restarting) emoji.close()
        selStart = info.initialSelStart
        selEnd = info.initialSelEnd
        // Every newly opened field starts in English; 🌐 switches to Thai.
        controller.onStartInput(
            fieldKindOf(info.inputType), startOfField = output.textBeforeCursor(1).isEmpty(),
            lang = if (restarting) null else Lang.EN,
            learning = learningAllowed(info.imeOptions),
        )
        refreshSuggestions()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        refreshSuggestions()
        selStart = newSelStart
        selEnd = newSelEnd
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        voice.cancel()
        fixer.dismiss()
        emoji.close()
        clipOpen.value = false
        notice.value = null
        lifecycleScope.launch(Dispatchers.IO) { AssistHolder.userWords(this@KrisImeService).save() }
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
    }

    override fun onDestroy() {
        getSystemService(android.content.ClipboardManager::class.java)?.removePrimaryClipChangedListener(clipListener)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }

    private fun haptic() {
        if (vibrate) keyboardView?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    private companion object {
        /** How long the paste chip is offered after something is copied. */
        const val PASTE_OFFER_MS = 90_000L
    }
}
