package com.kris.keyboard.ime

import android.inputmethodservice.InputMethodService
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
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
import com.kris.keyboard.layout.Layouts
import com.kris.keyboard.settings.Prefs
import com.kris.keyboard.ui.KeyboardView
import com.kris.keyboard.ui.ThemeMode
import com.kris.keyboard.ui.keyboardColors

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
    )
    private val controller = KeyboardController(output, { System.currentTimeMillis() })
    private var keyboardView: View? = null

    private val prefs by lazy { Prefs.of(this) }
    private var vibrate = true

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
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
                val state by controller.state.collectAsState()
                val theme by prefs.theme.collectAsState(ThemeMode.SYSTEM)
                val keyHeightDp by prefs.keyHeightDp.collectAsState(Prefs.DEFAULT_KEY_HEIGHT)
                val vib by prefs.vibrate.collectAsState(true)
                vibrate = vib
                KeyboardView(
                    layout = Layouts.get(state.layout),
                    state = state,
                    colors = keyboardColors(theme),
                    keyHeight = keyHeightDp.dp,
                    strip = {},
                    onKey = controller::onKey,
                    onHaptic = ::haptic,
                )
            }
        }
        keyboardView = view
        return view
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        selStart = info.initialSelStart
        selEnd = info.initialSelEnd
        controller.onStartInput(fieldKindOf(info.inputType), startOfField = output.textBeforeCursor(1).isEmpty())
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        selStart = newSelStart
        selEnd = newSelEnd
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
    }

    override fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }

    private fun haptic() {
        if (vibrate) keyboardView?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
}
