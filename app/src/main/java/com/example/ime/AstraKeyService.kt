package com.example.ime

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.SystemClock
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
import com.example.haptic.MechanicalHapticEngine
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
    private lateinit var hapticEngine: MechanicalHapticEngine
    private lateinit var utilityController: ClipboardAndEmojiController
    private val avroEngine = AvroPhoneticEngine()
    private var settings: KeyboardSettings = KeyboardSettings()

    private val englishWordBuffer = StringBuilder()
    private val probhatWordBuffer = StringBuilder()
    private var lastCommittedWord: String = ""
    private var lastSpaceTapTimeMs: Long = 0L
    private var isCursorSelectionLocked: Boolean = false

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        val prevMode = settings.languageMode
        settings = KeyboardPrefs.load(this)
        keyboardView?.applySettings(settings)
        emojiPanelView?.updateSettings(settings)
        utilityPanelView?.updateSettings(settings)
        if (key == KeyboardPrefs.KEY_LANGUAGE_MODE && settings.languageMode != prevMode) {
            avroEngine.clear()
            englishWordBuffer.setLength(0)
            probhatWordBuffer.setLength(0)
            refreshCandidateStrip(settings.languageMode)
        }
    }

    override fun onCreate() {
        super.onCreate()
        settings = KeyboardPrefs.load(this)
        soundEngine = MechanicalSoundEngine(this)
        hapticEngine = MechanicalHapticEngine(this)
        utilityController = ClipboardAndEmojiController(this).apply {
            onHistoryChanged = {
                utilityPanelView?.post { utilityPanelView?.refreshContent() }
                emojiPanelView?.post { emojiPanelView?.refreshContent() }
            }
            startClipboardMonitoring()
        }
        KeyboardPrefs.prefs(this).registerOnSharedPreferenceChangeListener(prefListener)
    }

    override fun onCreateInputView(): View {
        val container = FrameLayout(this)

        val kbView = AstraKeyboardView(this).apply {
            isInlinePreview = false
            listener = this@AstraKeyService
            applySettings(settings)
            setEnterActionLabel(resolveEnterLabel(currentInputEditorInfo))
            setCandidatePills(CandidatePredictor.preTypingPills(settings.languageMode, lastCommittedWord))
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
        probhatWordBuffer.setLength(0)
        lastCommittedWord = extractLastCommittedWordBeforeCursor()
        closeUtilityPanel()
        settings = KeyboardPrefs.load(this)
        utilityController.captureCurrentPrimaryClip()

        keyboardView?.apply {
            applySettings(settings)
            setEnterActionLabel(resolveEnterLabel(info))
        }
        refreshCandidateStrip(keyboardView?.getActiveLanguageMode() ?: settings.languageMode)
        emojiPanelView?.updateSettings(settings)
        utilityPanelView?.updateSettings(settings)
        updateAutoCapitalization()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        commitPendingAvro(appendSpace = false)
        englishWordBuffer.setLength(0)
        probhatWordBuffer.setLength(0)
        lastCommittedWord = ""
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
            probhatWordBuffer.setLength(0)
            lastCommittedWord = ""
            keyboardView?.setLanguageMode(mode, triggerSweep = true, direction = 1)
            refreshCandidateStrip(mode)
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
                refreshCandidateStrip(mode)
                return
            } else {
                commitPendingAvro(appendSpace = false)
                val mappedPunct = when (ch) {
                    '.' -> "।"
                    '$' -> "৳"
                    else -> outputText
                }
                ic.commitText(mappedPunct, 1)
                if (mappedPunct == "।" || mappedPunct == "." || mappedPunct == "!" || mappedPunct == "?") {
                    lastCommittedWord = ""
                }
                refreshCandidateStrip(mode)
                updateAutoCapitalization()
                return
            }
        }

        commitPendingAvro(appendSpace = false)
        ic.commitText(outputText, 1)

        when (mode) {
            KeyboardLanguageMode.ENGLISH_QWERTY -> {
                if (outputText.length == 1 && (outputText[0].isLetter() || (outputText[0] == '\'' && englishWordBuffer.isNotEmpty()))) {
                    englishWordBuffer.append(outputText[0])
                } else {
                    if (englishWordBuffer.isNotEmpty()) {
                        lastCommittedWord = englishWordBuffer.toString()
                        englishWordBuffer.setLength(0)
                    }
                    if (outputText.any { it == '.' || it == '!' || it == '?' }) {
                        lastCommittedWord = ""
                    }
                }
                refreshCandidateStrip(mode)
                updateAutoCapitalization()
            }
            KeyboardLanguageMode.BANGLA_PROBHAT -> {
                if (outputText.isNotEmpty() && outputText.all { isBanglaWordChar(it) }) {
                    probhatWordBuffer.append(outputText)
                } else {
                    if (probhatWordBuffer.isNotEmpty()) {
                        lastCommittedWord = probhatWordBuffer.toString()
                        probhatWordBuffer.setLength(0)
                    }
                    if (outputText.any { it == '.' || it == '।' || it == '!' || it == '?' }) {
                        lastCommittedWord = ""
                    }
                }
                refreshCandidateStrip(mode)
            }
            KeyboardLanguageMode.BANGLA_AVRO -> {
                if (outputText.any { it == '.' || it == '।' || it == '!' || it == '?' }) {
                    lastCommittedWord = ""
                }
                refreshCandidateStrip(mode)
                updateAutoCapitalization()
            }
        }
    }

    override fun onSpaceKey(mode: KeyboardLanguageMode) {
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()

        if (avroEngine.isComposing) {
            commitPendingAvro(appendSpace = true)
            englishWordBuffer.setLength(0)
            probhatWordBuffer.setLength(0)
            refreshCandidateStrip(mode)
            lastSpaceTapTimeMs = now
            updateAutoCapitalization()
            return
        }

        if (englishWordBuffer.isNotEmpty()) {
            lastCommittedWord = englishWordBuffer.toString()
            englishWordBuffer.setLength(0)
        }
        if (probhatWordBuffer.isNotEmpty()) {
            lastCommittedWord = probhatWordBuffer.toString()
            probhatWordBuffer.setLength(0)
        }

        // Double-space period: convert "<non-space> " + Space -> "<non-space>. " (or "। " in Bangla)
        if (settings.doubleSpacePeriod && (now - lastSpaceTapTimeMs) <= 420L) {
            val before = ic.getTextBeforeCursor(2, 0)
            if (!before.isNullOrEmpty() && before.length == 2 && before[1] == ' ' && !before[0].isWhitespace() && before[0] != '.' && before[0] != '।') {
                val terminator = if (mode == KeyboardLanguageMode.ENGLISH_QWERTY) ". " else "। "
                ic.deleteSurroundingText(1, 0)
                ic.commitText(terminator, 1)
                lastCommittedWord = ""
                refreshCandidateStrip(mode)
                lastSpaceTapTimeMs = 0L
                updateAutoCapitalization()
                return
            }
        }

        // Never commit pre-typing starter suggestions on empty-buffer Space tap; insert normal space and show predictions
        ic.commitText(" ", 1)
        refreshCandidateStrip(mode)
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
            } else {
                ic.setComposingText(updated, 1)
            }
            refreshCandidateStrip(mode)
            return
        }

        val selected = ic.getSelectedText(0)
        if (!TextUtils.isEmpty(selected)) {
            ic.commitText("", 1)
            englishWordBuffer.setLength(0)
            probhatWordBuffer.setLength(0)
            lastCommittedWord = ""
            refreshCandidateStrip(mode)
            updateAutoCapitalization()
            return
        }

        if (englishWordBuffer.isNotEmpty()) {
            englishWordBuffer.deleteCharAt(englishWordBuffer.length - 1)
        } else if (probhatWordBuffer.isNotEmpty()) {
            probhatWordBuffer.deleteCharAt(probhatWordBuffer.length - 1)
        } else {
            lastCommittedWord = ""
        }

        val before = ic.getTextBeforeCursor(2, 0)
        if (before.isNullOrEmpty()) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            refreshCandidateStrip(mode)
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
        refreshCandidateStrip(mode)
        updateAutoCapitalization()
    }

    override fun onEnter(mode: KeyboardLanguageMode) {
        val ic = currentInputConnection ?: return
        if (avroEngine.isComposing) {
            commitPendingAvro(appendSpace = false)
        }
        englishWordBuffer.setLength(0)
        probhatWordBuffer.setLength(0)
        lastCommittedWord = ""
        refreshCandidateStrip(mode)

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
        val mode = activeMode()
        when {
            avroEngine.isComposing -> {
                ic.commitText("$candidate ", 1)
                avroEngine.clear()
            }
            englishWordBuffer.isNotEmpty() -> {
                ic.deleteSurroundingText(englishWordBuffer.length, 0)
                ic.commitText("$candidate ", 1)
                englishWordBuffer.setLength(0)
            }
            probhatWordBuffer.isNotEmpty() -> {
                ic.deleteSurroundingText(probhatWordBuffer.length, 0)
                ic.commitText("$candidate ", 1)
                probhatWordBuffer.setLength(0)
            }
            else -> {
                ic.commitText("$candidate ", 1)
            }
        }
        lastCommittedWord = candidate.trim()
        refreshCandidateStrip(mode)
        updateAutoCapitalization()
    }

    override fun onLanguageModeChanged(newMode: KeyboardLanguageMode) {
        commitPendingAvro(appendSpace = false)
        englishWordBuffer.setLength(0)
        probhatWordBuffer.setLength(0)
        lastCommittedWord = ""
        settings = settings.copy(languageMode = newMode)
        refreshCandidateStrip(newMode)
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
        soundEngine.playKeyClick(
            profile = settings.switchProfile,
            kind = KeySoundKind.BACKSPACE,
            volume = settings.soundVolume * (if (isRepeat) 0.58f else 0.9f),
            enabled = settings.soundEnabled,
        )
        hapticEngine.triggerKeyHaptic(
            profile = settings.switchProfile,
            intensity = settings.vibrationStrength,
            isRepeat = isRepeat,
            isStabilizer = true,
        )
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
            KeyType.ENTER -> KeySoundKind.ENTER
            KeyType.BACKSPACE -> KeySoundKind.BACKSPACE
            KeyType.SHIFT, KeyType.SYMBOLS_SWITCH, KeyType.EMOJI -> KeySoundKind.MODIFIER
            else -> KeySoundKind.ALPHA
        }
        val isStabilizer = soundKind == KeySoundKind.SPACE ||
            soundKind == KeySoundKind.ENTER ||
            soundKind == KeySoundKind.BACKSPACE
        val volumeMultiplier = if (isRepeat) 0.58f else 1f
        soundEngine.playKeyClick(
            profile = settings.switchProfile,
            kind = soundKind,
            volume = settings.soundVolume * volumeMultiplier,
            enabled = settings.soundEnabled,
        )

        hapticEngine.triggerKeyHaptic(
            profile = settings.switchProfile,
            intensity = settings.vibrationStrength,
            isRepeat = isRepeat,
            isStabilizer = isStabilizer,
        )
    }

    override fun onFeedbackTick() {
        soundEngine.playKeyClick(
            profile = settings.switchProfile,
            kind = KeySoundKind.MODIFIER,
            volume = settings.soundVolume * 0.7f,
            enabled = settings.soundEnabled,
        )
        hapticEngine.triggerKeyHaptic(
            profile = settings.switchProfile,
            intensity = settings.vibrationStrength,
            isRepeat = true,
            isStabilizer = false,
        )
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

    private fun activeMode(): KeyboardLanguageMode =
        keyboardView?.getActiveLanguageMode() ?: settings.languageMode

    private fun refreshCandidateStrip(mode: KeyboardLanguageMode = activeMode()) {
        val pills = when {
            mode == KeyboardLanguageMode.BANGLA_AVRO && avroEngine.isComposing ->
                avroEngine.getCandidatePills()
            mode == KeyboardLanguageMode.ENGLISH_QWERTY && englishWordBuffer.isNotEmpty() ->
                EnglishWordSuggester.suggestPills(englishWordBuffer.toString())
            mode == KeyboardLanguageMode.BANGLA_PROBHAT && probhatWordBuffer.isNotEmpty() ->
                CandidatePredictor.probhatTypingPills(probhatWordBuffer.toString(), lastCommittedWord)
            else ->
                CandidatePredictor.preTypingPills(mode, lastCommittedWord)
        }
        keyboardView?.setCandidatePills(pills)
    }

    private fun extractLastCommittedWordBeforeCursor(): String {
        val before = currentInputConnection?.getTextBeforeCursor(40, 0)?.toString() ?: return ""
        if (before.isEmpty() || before.endsWith('\n')) return ""
        if (!before.last().isWhitespace()) return ""
        val trimmed = before.trimEnd()
        if (trimmed.isEmpty()) return ""
        val lastToken = trimmed.substringAfterLast(' ').substringAfterLast('\n')
        if (lastToken.endsWith('.') || lastToken.endsWith('।')) return ""
        return lastToken
    }

    private fun commitPendingAvro(appendSpace: Boolean) {
        val ic = currentInputConnection ?: return
        if (avroEngine.isComposing) {
            val word = avroEngine.bestTransliteration()
            if (word.isNotEmpty()) {
                ic.commitText(if (appendSpace) "$word " else word, 1)
                lastCommittedWord = word
            } else {
                ic.finishComposingText()
            }
            avroEngine.clear()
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

    private fun isBanglaWordChar(ch: Char): Boolean {
        return (ch in '\u0980'..'\u09E5') || (ch in '\u09F0'..'\u09FB')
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
