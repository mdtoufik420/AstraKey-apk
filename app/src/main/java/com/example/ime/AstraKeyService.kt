package com.example.ime

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.InputType
import android.text.TextUtils
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodSubtype
import android.widget.FrameLayout
import com.example.MainActivity
import com.example.audio.KeySoundKind
import com.example.audio.MechanicalSoundEngine
import com.example.prefs.DisplayMode
import com.example.prefs.KeyboardLanguageMode
import com.example.prefs.KeyboardPrefs
import com.example.prefs.KeyboardSettings
import com.example.prefs.OneHandedMode

/**
 * System-wide InputMethodService for AstraKey.
 * Connects hardware-accelerated [AstraKeyboardView] and [AstraUtilityPanelView]
 * to Android's [InputConnection] across all apps (WhatsApp, Chrome, Messages, etc.).
 */
class AstraKeyService :
    InputMethodService(),
    AstraKeyboardView.Listener,
    AstraUtilityPanelView.Listener,
    EmojiPanelView.Listener {

    private var rootContainer: FrameLayout? = null
    private var keyboardView: AstraKeyboardView? = null
    private var emojiPanelView: EmojiPanelView? = null
    private var utilityPanelView: AstraUtilityPanelView? = null
    private var activeUtilityPanel: UtilityPanelMode = UtilityPanelMode.NONE

    private lateinit var soundEngine: MechanicalSoundEngine
    private lateinit var utilityController: ClipboardAndEmojiController
    private val avroEngine = AvroPhoneticEngine()
    private var vibrator: Vibrator? = null
    private var settings: KeyboardSettings = KeyboardSettings()

    private val englishWordBuffer = StringBuilder()
    private var lastSpaceTapTimeMs: Long = 0L
    private var isCursorSelectionLocked: Boolean = false

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        settings = KeyboardPrefs.load(this)
        keyboardView?.applySettings(settings)
        emojiPanelView?.updateSettings(settings)
        utilityPanelView?.updateSettings(settings)
    }

    override fun onCreate() {
        super.onCreate()
        settings = KeyboardPrefs.load(this)
        soundEngine = MechanicalSoundEngine(this)
        utilityController = ClipboardAndEmojiController(this).apply {
            onHistoryChanged = {
                utilityPanelView?.post { utilityPanelView?.refreshContent() }
                emojiPanelView?.post { emojiPanelView?.refreshContent() }
            }
            startClipboardMonitoring()
        }
        vibrator = resolveVibrator()
        KeyboardPrefs.prefs(this).registerOnSharedPreferenceChangeListener(prefListener)
    }

    override fun onCreateInputView(): View {
        val container = FrameLayout(this)

        val kbView = AstraKeyboardView(this).apply {
            isInlinePreview = false
            listener = this@AstraKeyService
            applySettings(settings)
            setEnterActionLabel(resolveEnterLabel(currentInputEditorInfo))
            setCandidates(emptyList())
        }

        val emojiView = EmojiPanelView(this).apply {
            visibility = View.GONE
            controller = utilityController
            listener = this@AstraKeyService
            updateSettings(settings)
        }

        val panelView = AstraUtilityPanelView(this).apply {
            visibility = View.GONE
            controller = utilityController
            listener = this@AstraKeyService
            updateSettings(settings)
        }

        container.addView(
            kbView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ),
        )
        container.addView(
            emojiView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ),
        )
        container.addView(
            panelView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ),
        )

        rootContainer = container
        keyboardView = kbView
        emojiPanelView = emojiView
        utilityPanelView = panelView
        return container
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        avroEngine.clear()
        englishWordBuffer.setLength(0)
        closeUtilityPanel()
        settings = KeyboardPrefs.load(this)
        utilityController.captureCurrentPrimaryClip()

        keyboardView?.apply {
            applySettings(settings)
            setEnterActionLabel(resolveEnterLabel(info))
            setCandidates(emptyList())
        }
        emojiPanelView?.updateSettings(settings)
        utilityPanelView?.updateSettings(settings)
        updateAutoCapitalization()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        commitPendingAvro(appendSpace = false)
        englishWordBuffer.setLength(0)
        closeUtilityPanel()
        super.onFinishInputView(finishingInput)
    }

    override fun onCurrentInputMethodSubtypeChanged(newSubtype: InputMethodSubtype?) {
        super.onCurrentInputMethodSubtypeChanged(newSubtype)
        val extra = newSubtype?.extraValue ?: return
        val mode = when {
            extra.contains("bangla_avro") -> KeyboardLanguageMode.BANGLA_AVRO
            extra.contains("bangla_probhat") -> KeyboardLanguageMode.BANGLA_PROBHAT
            extra.contains("english_qwerty") -> KeyboardLanguageMode.ENGLISH_QWERTY
            else -> return
        }
        if (keyboardView?.getActiveLanguageMode() != mode) {
            commitPendingAvro(appendSpace = false)
            englishWordBuffer.setLength(0)
            keyboardView?.setLanguageMode(mode, triggerSweep = true, direction = 1)
        }
    }

    override fun onCharacterKey(
        key: KeySpec,
        outputText: String,
        mode: KeyboardLanguageMode,
    ) {
        val ic = currentInputConnection ?: return

        if (mode == KeyboardLanguageMode.BANGLA_AVRO && outputText.length == 1) {
            val ch = outputText[0]
            if (isAvroPhoneticChar(ch)) {
                avroEngine.appendChar(ch)
                ic.setComposingText(avroEngine.bestTransliteration(), 1)
                keyboardView?.setCandidates(avroEngine.getCandidates())
                return
            } else {
                commitPendingAvro(appendSpace = false)
                val mappedPunct = when (ch) {
                    '.' -> "।"
                    '$' -> "৳"
                    else -> outputText
                }
                ic.commitText(mappedPunct, 1)
                updateAutoCapitalization()
                return
            }
        }

        commitPendingAvro(appendSpace = false)
        ic.commitText(outputText, 1)

        if (mode == KeyboardLanguageMode.ENGLISH_QWERTY) {
            if (outputText.length == 1 && outputText[0].isLetter()) {
                englishWordBuffer.append(outputText[0])
                keyboardView?.setCandidates(EnglishWordSuggester.suggest(englishWordBuffer.toString()))
            } else {
                englishWordBuffer.setLength(0)
                keyboardView?.setCandidates(emptyList())
            }
            updateAutoCapitalization()
        }
    }

    override fun onSpaceKey(mode: KeyboardLanguageMode) {
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()

        if (avroEngine.isComposing) {
            commitPendingAvro(appendSpace = true)
            lastSpaceTapTimeMs = now
            return
        }

        // Double-space period: convert "<non-space> " + Space -> "<non-space>. " (or "। " in Bangla)
        if (settings.doubleSpacePeriod && (now - lastSpaceTapTimeMs) <= 420L) {
            val before = ic.getTextBeforeCursor(2, 0)
            if (!before.isNullOrEmpty() && before.length == 2 && before[1] == ' ' && !before[0].isWhitespace() && before[0] != '.' && before[0] != '।') {
                val terminator = if (mode == KeyboardLanguageMode.ENGLISH_QWERTY) ". " else "। "
                ic.deleteSurroundingText(1, 0)
                ic.commitText(terminator, 1)
                englishWordBuffer.setLength(0)
                keyboardView?.setCandidates(emptyList())
                lastSpaceTapTimeMs = 0L
                updateAutoCapitalization()
                return
            }
        }

        englishWordBuffer.setLength(0)
        keyboardView?.setCandidates(emptyList())
        ic.commitText(" ", 1)
        lastSpaceTapTimeMs = now
        updateAutoCapitalization()
    }

    override fun onBackspace(isRepeat: Boolean, mode: KeyboardLanguageMode) {
        val ic = currentInputConnection ?: return

        if (mode == KeyboardLanguageMode.BANGLA_AVRO && avroEngine.isComposing) {
            avroEngine.backspace()
            val updated = avroEngine.bestTransliteration()
            if (updated.isEmpty()) {
                ic.commitText("", 1)
                ic.finishComposingText()
                keyboardView?.setCandidates(emptyList())
            } else {
                ic.setComposingText(updated, 1)
                keyboardView?.setCandidates(avroEngine.getCandidates())
            }
            return
        }

        val selected = ic.getSelectedText(0)
        if (!TextUtils.isEmpty(selected)) {
            ic.commitText("", 1)
            englishWordBuffer.setLength(0)
            keyboardView?.setCandidates(emptyList())
            updateAutoCapitalization()
            return
        }

        if (englishWordBuffer.isNotEmpty()) {
            englishWordBuffer.deleteCharAt(englishWordBuffer.length - 1)
            keyboardView?.setCandidates(EnglishWordSuggester.suggest(englishWordBuffer.toString()))
        }

        val before = ic.getTextBeforeCursor(2, 0)
        if (before.isNullOrEmpty()) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            updateAutoCapitalization()
            return
        }
        val lastIndex = before.length - 1
        val deleteCount = if (lastIndex >= 1 && Character.isSurrogatePair(before[lastIndex - 1], before[lastIndex])) {
            2
        } else {
            1
        }
        ic.deleteSurroundingText(deleteCount, 0)
        updateAutoCapitalization()
    }

    override fun onEnter(mode: KeyboardLanguageMode) {
        val ic = currentInputConnection ?: return
        if (avroEngine.isComposing) {
            commitPendingAvro(appendSpace = false)
        }
        englishWordBuffer.setLength(0)
        keyboardView?.setCandidates(emptyList())

        val info = currentInputEditorInfo
        if (info != null) {
            val action = info.imeOptions and EditorInfo.IME_MASK_ACTION
            val noAction = (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
            if (!noAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                if (ic.performEditorAction(action)) {
                    return
                }
            }
        }
        ic.commitText("\n", 1)
        updateAutoCapitalization()
    }

    override fun onCandidateSelected(candidate: String) {
        val ic = currentInputConnection ?: return
        if (avroEngine.isComposing) {
            ic.commitText("$candidate ", 1)
            avroEngine.clear()
        } else if (englishWordBuffer.isNotEmpty()) {
            ic.deleteSurroundingText(englishWordBuffer.length, 0)
            ic.commitText("$candidate ", 1)
            englishWordBuffer.setLength(0)
        } else {
            ic.commitText("$candidate ", 1)
        }
        keyboardView?.setCandidates(emptyList())
        updateAutoCapitalization()
    }

    override fun onLanguageModeChanged(newMode: KeyboardLanguageMode) {
        commitPendingAvro(appendSpace = false)
        englishWordBuffer.setLength(0)
        keyboardView?.setCandidates(emptyList())
        settings = settings.copy(languageMode = newMode)
        updateAutoCapitalization()
    }

    override fun onDisplayModeChanged(newMode: DisplayMode) {
        settings = settings.copy(displayMode = newMode)
        emojiPanelView?.updateSettings(settings)
        utilityPanelView?.updateSettings(settings)
    }

    override fun onOpenUtilityPanel(panelMode: UtilityPanelMode) {
        if (panelMode == activeUtilityPanel && panelMode != UtilityPanelMode.NONE) {
            closeUtilityPanel()
            return
        }
        if (panelMode == UtilityPanelMode.CLIPBOARD) {
            utilityController.captureCurrentPrimaryClip()
        }
        activeUtilityPanel = panelMode
        keyboardView?.visibility = View.GONE

        if (panelMode == UtilityPanelMode.EMOJI) {
            utilityPanelView?.visibility = View.GONE
            emojiPanelView?.apply {
                visibility = View.VISIBLE
                updateSettings(settings)
                refreshContent()
            }
        } else {
            emojiPanelView?.visibility = View.GONE
            utilityPanelView?.apply {
                visibility = View.VISIBLE
                showMode(panelMode, settings)
            }
        }
    }

    override fun onClosePanel() {
        closeUtilityPanel()
    }

    override fun onCloseEmojiPanel() {
        closeUtilityPanel()
    }

    override fun onEmojiBackspace(isRepeat: Boolean) {
        onBackspace(isRepeat = isRepeat, mode = settings.languageMode)
        soundEngine.playKeyClick(KeySoundKind.MODIFIER, settings.soundVolume * (if (isRepeat) 0.58f else 0.9f))
        triggerHaptic(isRepeat = isRepeat, isHeavy = false)
    }

    override fun onEmojiFeedbackTick() {
        onFeedbackTick()
    }

    override fun onEmojiSelected(emoji: String) {
        val ic = currentInputConnection ?: return
        commitPendingAvro(appendSpace = false)
        ic.commitText(emoji, 1)
    }

    override fun onClipboardPaste(text: String) {
        val ic = currentInputConnection ?: return
        commitPendingAvro(appendSpace = false)
        ic.commitText(text, 1)
        closeUtilityPanel()
    }

    override fun onClipboardDelete(index: Int) {
        utilityController.removeClip(index)
    }

    override fun onClipboardClearAll() {
        utilityController.clearClips()
    }

    override fun onCursorAction(action: CursorAction, isSelectionActive: Boolean) {
        val ic = currentInputConnection ?: return
        isCursorSelectionLocked = isSelectionActive

        when (action) {
            CursorAction.TOGGLE_SELECT -> Unit
            CursorAction.LEFT -> sendDpadWithSelection(KeyEvent.KEYCODE_DPAD_LEFT, isSelectionActive)
            CursorAction.RIGHT -> sendDpadWithSelection(KeyEvent.KEYCODE_DPAD_RIGHT, isSelectionActive)
            CursorAction.UP -> sendDpadWithSelection(KeyEvent.KEYCODE_DPAD_UP, isSelectionActive)
            CursorAction.DOWN -> sendDpadWithSelection(KeyEvent.KEYCODE_DPAD_DOWN, isSelectionActive)
            CursorAction.WORD_LEFT -> sendCtrlDpad(KeyEvent.KEYCODE_DPAD_LEFT, isSelectionActive)
            CursorAction.WORD_RIGHT -> sendCtrlDpad(KeyEvent.KEYCODE_DPAD_RIGHT, isSelectionActive)
            CursorAction.HOME -> sendDpadWithSelection(KeyEvent.KEYCODE_MOVE_HOME, isSelectionActive)
            CursorAction.END -> sendDpadWithSelection(KeyEvent.KEYCODE_MOVE_END, isSelectionActive)
            CursorAction.SELECT_ALL -> ic.performContextMenuAction(android.R.id.selectAll)
            CursorAction.COPY -> ic.performContextMenuAction(android.R.id.copy)
            CursorAction.CUT -> ic.performContextMenuAction(android.R.id.cut)
            CursorAction.PASTE -> ic.performContextMenuAction(android.R.id.paste)
            CursorAction.BACKSPACE -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        }
    }

    override fun onToggleOneHandedMode(nextMode: OneHandedMode) {
        settings = settings.copy(oneHandedMode = nextMode)
        keyboardView?.applySettings(settings)
    }

    override fun onSwitchToNextSystemIme() {
        commitPendingAvro(appendSpace = false)
        val switched = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            switchToNextInputMethod(false)
        } else {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            @Suppress("DEPRECATION")
            imm?.switchToNextInputMethod(window?.window?.attributes?.token, false) ?: false
        }
        if (!switched) {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }
    }

    override fun onOpenSettings() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    override fun onKeyFeedback(key: KeySpec, isRepeat: Boolean) {
        val soundKind = when (key.type) {
            KeyType.SPACE -> KeySoundKind.SPACE
            KeyType.SHIFT, KeyType.BACKSPACE, KeyType.SYMBOLS_SWITCH, KeyType.ENTER -> KeySoundKind.MODIFIER
            else -> KeySoundKind.ALPHA
        }
        val volumeMultiplier = if (isRepeat) 0.58f else 1f
        soundEngine.playKeyClick(soundKind, settings.soundVolume * volumeMultiplier)

        triggerHaptic(
            isRepeat = isRepeat,
            isHeavy = key.type == KeyType.SPACE || key.type == KeyType.ENTER,
        )
    }

    override fun onFeedbackTick() {
        soundEngine.playKeyClick(KeySoundKind.MODIFIER, settings.soundVolume * 0.7f)
        triggerHaptic(isRepeat = true, isHeavy = false)
    }

    override fun onDestroy() {
        super.onDestroy()
        KeyboardPrefs.prefs(this).unregisterOnSharedPreferenceChangeListener(prefListener)
        utilityController.stopClipboardMonitoring()
        soundEngine.release()
    }

    private fun closeUtilityPanel() {
        activeUtilityPanel = UtilityPanelMode.NONE
        emojiPanelView?.visibility = View.GONE
        utilityPanelView?.visibility = View.GONE
        keyboardView?.visibility = View.VISIBLE
    }

    private fun commitPendingAvro(appendSpace: Boolean) {
        val ic = currentInputConnection ?: return
        if (avroEngine.isComposing) {
            val word = avroEngine.bestTransliteration()
            if (word.isNotEmpty()) {
                ic.commitText(if (appendSpace) "$word " else word, 1)
            } else {
                ic.finishComposingText()
            }
            avroEngine.clear()
            keyboardView?.setCandidates(emptyList())
        }
    }

    private fun updateAutoCapitalization() {
        if (!settings.autoCapitalize) return
        val mode = keyboardView?.getActiveLanguageMode() ?: settings.languageMode
        if (mode != KeyboardLanguageMode.ENGLISH_QWERTY) return
        val info = currentInputEditorInfo ?: return
        val ic = currentInputConnection ?: return
        val caps = ic.getCursorCapsMode(info.inputType)
        val shouldShift = caps != 0 || (info.inputType and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0
        keyboardView?.setShiftState(if (shouldShift) ShiftState.SINGLE else ShiftState.OFF)
    }

    private fun sendDpadWithSelection(keyCode: Int, withShift: Boolean) {
        val ic = currentInputConnection ?: return
        val meta = if (withShift) KeyEvent.META_SHIFT_ON else 0
        val now = SystemClock.uptimeMillis()
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta))
    }

    private fun sendCtrlDpad(keyCode: Int, withShift: Boolean) {
        val ic = currentInputConnection ?: return
        val meta = KeyEvent.META_CTRL_ON or (if (withShift) KeyEvent.META_SHIFT_ON else 0)
        val now = SystemClock.uptimeMillis()
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta))
    }

    private fun isAvroPhoneticChar(ch: Char): Boolean {
        return ch in 'a'..'z' || ch in 'A'..'Z' || ch == '^' || ch == ':' || ch == '`'
    }

    private fun triggerHaptic(isRepeat: Boolean, isHeavy: Boolean) {
        val strength = settings.vibrationStrength
        if (strength <= 0.02f) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        val baseMs = when {
            isRepeat -> 7L
            isHeavy -> 15L
            else -> 11L
        }
        val durationMs = (baseMs + (14f * strength)).toLong().coerceIn(5L, 35L)
        val amplitude = if (isRepeat) (110f * strength).toInt().coerceIn(1, 255) else (235f * strength).toInt().coerceIn(1, 255)

        val effect = if (vib.hasAmplitudeControl()) {
            VibrationEffect.createOneShot(durationMs, amplitude)
        } else {
            VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
        }
        vib.vibrate(effect)
    }

    private fun resolveVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val mgr = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            mgr?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun resolveEnterLabel(info: EditorInfo?): String {
        if (info == null) return "↵"
        if ((info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) return "↵"
        return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_GO -> "GO"
            EditorInfo.IME_ACTION_SEARCH -> "SEARCH"
            EditorInfo.IME_ACTION_SEND -> "SEND"
            EditorInfo.IME_ACTION_NEXT -> "NEXT"
            EditorInfo.IME_ACTION_DONE -> "DONE"
            else -> "↵"
        }
    }
}
