package com.example

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ime.AstraKeyService
import com.example.ime.AvroPhoneticEngine
import com.example.ime.CandidatePill
import com.example.ime.CandidatePredictor
import com.example.ime.ClipboardAndEmojiController
import com.example.ime.EnglishWordSuggester
import com.example.ime.UtilityPanelMode
import com.example.prefs.AstraRgbTheme
import com.example.prefs.DisplayMode
import com.example.prefs.KeyboardLanguageMode
import com.example.prefs.KeyboardPrefs
import com.example.prefs.KeyboardSettings
import com.example.prefs.MechanicalSwitchProfile
import com.example.prefs.OneHandedMode
import com.example.updater.GitHubReleaseUpdater
import com.example.updater.ReleaseInfo
import com.example.updater.UpdateCheckResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class UpdateUiState(
    val isChecking: Boolean = false,
    val statusText: String? = null,
    val availableRelease: ReleaseInfo? = null,
    val showUpdateDialog: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Int = 0,
    val downloadedApkFile: File? = null,
    val needsInstallPermission: Boolean = false,
    val errorMessage: String? = null,
)

data class CompanionUiState(
    val settings: KeyboardSettings = KeyboardSettings(),
    val isImeEnabled: Boolean = false,
    val isImeSelected: Boolean = false,
    val committedText: String = "",
    val composingText: String = "",
    val candidatePills: List<CandidatePill> = emptyList(),
    val activeUtilityPanel: UtilityPanelMode = UtilityPanelMode.NONE,
    val updateState: UpdateUiState = UpdateUiState(),
) {
    val displayTestText: String
        get() = committedText + composingText
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val previewAvroEngine = AvroPhoneticEngine()
    private val previewEnglishBuffer = StringBuilder()
    private val previewProbhatBuffer = StringBuilder()
    private var lastCommittedWord: String = ""
    val utilityController = ClipboardAndEmojiController(appContext)

    private val initialSettings = KeyboardPrefs.load(appContext)
    private val _uiState = MutableStateFlow(
        CompanionUiState(
            settings = initialSettings,
            candidatePills = CandidatePredictor.preTypingPills(initialSettings.languageMode, ""),
        )
    )
    val uiState: StateFlow<CompanionUiState> = _uiState.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        val latest = KeyboardPrefs.load(appContext)
        _uiState.update { current ->
            if (current.settings == latest) {
                current
            } else if (current.settings.languageMode != latest.languageMode) {
                previewAvroEngine.clear()
                previewEnglishBuffer.setLength(0)
                previewProbhatBuffer.setLength(0)
                lastCommittedWord = ""
                current.copy(
                    settings = latest,
                    composingText = "",
                    candidatePills = CandidatePredictor.preTypingPills(latest.languageMode, ""),
                )
            } else {
                current.copy(settings = latest)
            }
        }
    }

    init {
        KeyboardPrefs.prefs(appContext).registerOnSharedPreferenceChangeListener(prefListener)
        refreshImeStatus()
        checkForUpdates(isManual = false)
    }

    override fun onCleared() {
        KeyboardPrefs.prefs(appContext).unregisterOnSharedPreferenceChangeListener(prefListener)
        super.onCleared()
    }

    fun refreshImeStatus() {
        val imm = appContext.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val targetComponent = ComponentName(appContext, AstraKeyService::class.java)
        val flattenedShort = targetComponent.flattenToShortString()
        val flattenedFull = targetComponent.flattenToString()

        val enabled = imm?.enabledInputMethodList?.any { info ->
            info.packageName == appContext.packageName ||
                info.component == targetComponent ||
                info.id == flattenedShort ||
                info.id == flattenedFull
        } == true

        val defaultIme = try {
            Settings.Secure.getString(
                appContext.contentResolver,
                Settings.Secure.DEFAULT_INPUT_METHOD,
            )
        } catch (_: Throwable) {
            null
        }

        val selected = defaultIme != null && (
            defaultIme == flattenedShort ||
                defaultIme == flattenedFull ||
                defaultIme.startsWith("${appContext.packageName}/")
            )

        _uiState.update {
            it.copy(
                isImeEnabled = enabled,
                isImeSelected = selected,
                settings = KeyboardPrefs.load(appContext),
            )
        }
    }

    fun updateTestText(value: String) {
        previewAvroEngine.clear()
        previewEnglishBuffer.setLength(0)
        previewProbhatBuffer.setLength(0)
        lastCommittedWord = ""
        _uiState.update {
            it.copy(
                committedText = value,
                composingText = "",
                candidatePills = CandidatePredictor.preTypingPills(it.settings.languageMode, ""),
            )
        }
    }

    fun clearTestText() {
        previewAvroEngine.clear()
        previewEnglishBuffer.setLength(0)
        previewProbhatBuffer.setLength(0)
        lastCommittedWord = ""
        _uiState.update {
            it.copy(
                committedText = "",
                composingText = "",
                candidatePills = CandidatePredictor.preTypingPills(it.settings.languageMode, ""),
            )
        }
    }

    fun onPreviewCharacter(outputText: String, mode: KeyboardLanguageMode) {
        if (mode == KeyboardLanguageMode.BANGLA_AVRO && outputText.length == 1) {
            val ch = outputText[0]
            if (ch in 'a'..'z' || ch in 'A'..'Z' || ch == '^' || ch == ':' || ch == '`') {
                previewAvroEngine.appendChar(ch)
                _uiState.update {
                    it.copy(
                        composingText = previewAvroEngine.bestTransliteration(),
                        candidatePills = previewAvroEngine.getCandidatePills(),
                    )
                }
                return
            }
            val mapped = when (ch) {
                '.' -> "।"
                '$' -> "৳"
                else -> outputText
            }
            commitPendingAndAppend(mapped, mode)
            return
        }

        commitPendingAndAppend(outputText, mode)
        when (mode) {
            KeyboardLanguageMode.ENGLISH_QWERTY -> {
                if (outputText.length == 1 && (outputText[0].isLetter() || (outputText[0] == '\'' && previewEnglishBuffer.isNotEmpty()))) {
                    previewEnglishBuffer.append(outputText[0])
                } else {
                    if (previewEnglishBuffer.isNotEmpty()) {
                        lastCommittedWord = previewEnglishBuffer.toString()
                        previewEnglishBuffer.setLength(0)
                    }
                    if (outputText.any { it == '.' || it == '!' || it == '?' }) {
                        lastCommittedWord = ""
                    }
                }
                _uiState.update { it.copy(candidatePills = computePreviewPills(mode)) }
            }
            KeyboardLanguageMode.BANGLA_PROBHAT -> {
                if (outputText.isNotEmpty() && outputText.all { isBanglaWordChar(it) }) {
                    previewProbhatBuffer.append(outputText)
                } else {
                    if (previewProbhatBuffer.isNotEmpty()) {
                        lastCommittedWord = previewProbhatBuffer.toString()
                        previewProbhatBuffer.setLength(0)
                    }
                    if (outputText.any { it == '.' || it == '।' || it == '!' || it == '?' }) {
                        lastCommittedWord = ""
                    }
                }
                _uiState.update { it.copy(candidatePills = computePreviewPills(mode)) }
            }
            KeyboardLanguageMode.BANGLA_AVRO -> {
                if (outputText.any { it == '.' || it == '।' || it == '!' || it == '?' }) {
                    lastCommittedWord = ""
                }
                _uiState.update { it.copy(candidatePills = computePreviewPills(mode)) }
            }
        }
    }

    fun onPreviewSpace() {
        val mode = _uiState.value.settings.languageMode
        if (previewAvroEngine.isComposing) {
            val word = previewAvroEngine.bestTransliteration()
            previewAvroEngine.clear()
            previewEnglishBuffer.setLength(0)
            previewProbhatBuffer.setLength(0)
            if (word.isNotEmpty()) lastCommittedWord = word
            _uiState.update {
                it.copy(
                    committedText = it.committedText + word + " ",
                    composingText = "",
                    candidatePills = computePreviewPills(it.settings.languageMode),
                )
            }
        } else {
            if (previewEnglishBuffer.isNotEmpty()) {
                lastCommittedWord = previewEnglishBuffer.toString()
                previewEnglishBuffer.setLength(0)
            }
            if (previewProbhatBuffer.isNotEmpty()) {
                lastCommittedWord = previewProbhatBuffer.toString()
                previewProbhatBuffer.setLength(0)
            }
            _uiState.update {
                it.copy(
                    committedText = it.committedText + " ",
                    candidatePills = computePreviewPills(mode),
                )
            }
        }
    }

    fun onPreviewBackspace() {
        val mode = _uiState.value.settings.languageMode
        if (previewAvroEngine.isComposing) {
            previewAvroEngine.backspace()
            val updated = previewAvroEngine.bestTransliteration()
            _uiState.update {
                it.copy(
                    composingText = updated,
                    candidatePills = computePreviewPills(KeyboardLanguageMode.BANGLA_AVRO),
                )
            }
        } else {
            if (previewEnglishBuffer.isNotEmpty()) {
                previewEnglishBuffer.deleteCharAt(previewEnglishBuffer.length - 1)
            } else if (previewProbhatBuffer.isNotEmpty()) {
                previewProbhatBuffer.deleteCharAt(previewProbhatBuffer.length - 1)
            } else {
                lastCommittedWord = ""
            }
            _uiState.update {
                val updatedCommitted = if (it.committedText.isEmpty()) "" else it.committedText.dropLast(1)
                it.copy(
                    committedText = updatedCommitted,
                    candidatePills = computePreviewPills(mode),
                )
            }
        }
    }

    fun onPreviewEnter() {
        previewEnglishBuffer.setLength(0)
        previewProbhatBuffer.setLength(0)
        val mode = _uiState.value.settings.languageMode
        commitPendingAndAppend("\n", mode)
        lastCommittedWord = ""
        _uiState.update { it.copy(candidatePills = computePreviewPills(it.settings.languageMode)) }
    }

    fun onPreviewCandidateSelected(candidate: String) {
        val mode = _uiState.value.settings.languageMode
        when {
            previewAvroEngine.isComposing -> {
                previewAvroEngine.clear()
                lastCommittedWord = candidate.trim()
                _uiState.update {
                    it.copy(
                        committedText = it.committedText + candidate + " ",
                        composingText = "",
                        candidatePills = computePreviewPills(mode),
                    )
                }
            }
            previewEnglishBuffer.isNotEmpty() -> {
                val len = previewEnglishBuffer.length
                previewEnglishBuffer.setLength(0)
                lastCommittedWord = candidate.trim()
                _uiState.update {
                    val trimmed = if (it.committedText.length >= len) it.committedText.dropLast(len) else it.committedText
                    it.copy(
                        committedText = trimmed + candidate + " ",
                        candidatePills = computePreviewPills(mode),
                    )
                }
            }
            previewProbhatBuffer.isNotEmpty() -> {
                val len = previewProbhatBuffer.length
                previewProbhatBuffer.setLength(0)
                lastCommittedWord = candidate.trim()
                _uiState.update {
                    val trimmed = if (it.committedText.length >= len) it.committedText.dropLast(len) else it.committedText
                    it.copy(
                        committedText = trimmed + candidate + " ",
                        candidatePills = computePreviewPills(mode),
                    )
                }
            }
            else -> {
                lastCommittedWord = candidate.trim()
                _uiState.update {
                    it.copy(
                        committedText = it.committedText + candidate + " ",
                        candidatePills = computePreviewPills(mode),
                    )
                }
            }
        }
    }

    fun onPreviewLanguageChanged(newMode: KeyboardLanguageMode) {
        previewEnglishBuffer.setLength(0)
        previewProbhatBuffer.setLength(0)
        lastCommittedWord = ""
        if (previewAvroEngine.isComposing) {
            val word = previewAvroEngine.bestTransliteration()
            previewAvroEngine.clear()
            _uiState.update {
                it.copy(
                    committedText = it.committedText + word,
                    composingText = "",
                    candidatePills = CandidatePredictor.preTypingPills(newMode, ""),
                    settings = it.settings.copy(languageMode = newMode),
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    candidatePills = CandidatePredictor.preTypingPills(newMode, ""),
                    settings = it.settings.copy(languageMode = newMode),
                )
            }
        }
        KeyboardPrefs.saveLanguageMode(appContext, newMode)
    }

    fun openUtilityPanel(mode: UtilityPanelMode) {
        if (mode == UtilityPanelMode.CLIPBOARD) {
            utilityController.captureCurrentPrimaryClip()
        }
        _uiState.update { it.copy(activeUtilityPanel = mode) }
    }

    fun closeUtilityPanel() {
        _uiState.update { it.copy(activeUtilityPanel = UtilityPanelMode.NONE) }
    }

    fun onPreviewEmojiSelected(emoji: String) {
        commitPendingAndAppend(emoji, _uiState.value.settings.languageMode)
    }

    fun onPreviewClipboardPaste(text: String) {
        commitPendingAndAppend(text, _uiState.value.settings.languageMode)
        closeUtilityPanel()
    }

    private fun computePreviewPills(mode: KeyboardLanguageMode): List<CandidatePill> {
        return when {
            mode == KeyboardLanguageMode.BANGLA_AVRO && previewAvroEngine.isComposing ->
                previewAvroEngine.getCandidatePills()
            mode == KeyboardLanguageMode.ENGLISH_QWERTY && previewEnglishBuffer.isNotEmpty() ->
                EnglishWordSuggester.suggestPills(previewEnglishBuffer.toString())
            mode == KeyboardLanguageMode.BANGLA_PROBHAT && previewProbhatBuffer.isNotEmpty() ->
                CandidatePredictor.probhatTypingPills(previewProbhatBuffer.toString(), lastCommittedWord)
            else ->
                CandidatePredictor.preTypingPills(mode, lastCommittedWord)
        }
    }

    private fun isBanglaWordChar(ch: Char): Boolean {
        return (ch in '\u0980'..'\u09E5') || (ch in '\u09F0'..'\u09FB')
    }

    private fun commitPendingAndAppend(
        suffix: String,
        mode: KeyboardLanguageMode = _uiState.value.settings.languageMode,
    ) {
        val pending = if (previewAvroEngine.isComposing) {
            val w = previewAvroEngine.bestTransliteration()
            previewAvroEngine.clear()
            if (w.isNotEmpty()) lastCommittedWord = w
            w
        } else {
            ""
        }
        if (suffix.any { it == '.' || it == '।' || it == '!' || it == '?' }) {
            lastCommittedWord = ""
        }
        _uiState.update {
            it.copy(
                committedText = it.committedText + pending + suffix,
                composingText = "",
                candidatePills = computePreviewPills(mode),
            )
        }
    }

    fun setDisplayMode(mode: DisplayMode) {
        updateSettings { it.copy(displayMode = mode) }
    }

    fun setRgbTheme(theme: AstraRgbTheme) {
        updateSettings { it.copy(rgbTheme = theme) }
    }

    fun setLanguageMode(mode: KeyboardLanguageMode) {
        onPreviewLanguageChanged(mode)
    }

    fun setOneHandedMode(mode: OneHandedMode) {
        updateSettings { it.copy(oneHandedMode = mode) }
    }

    fun setGlowRadius(scale: Float) {
        updateSettings { it.copy(glowRadiusScale = scale.coerceIn(0.6f, 2.0f)) }
    }

    fun setAnimationSpeed(scale: Float) {
        updateSettings { it.copy(animationSpeedScale = scale.coerceIn(0.5f, 2.5f)) }
    }

    fun setKeyHeightScale(scale: Float) {
        updateSettings { it.copy(keyHeightScale = scale.coerceIn(0.85f, 1.25f)) }
    }

    fun setSwitchProfile(profile: MechanicalSwitchProfile) {
        updateSettings { it.copy(switchProfile = profile) }
    }

    fun setSoundEnabled(enabled: Boolean) {
        updateSettings { it.copy(soundEnabled = enabled) }
    }

    fun setSoundVolume(volume: Float) {
        updateSettings { it.copy(soundVolume = volume.coerceIn(0f, 1f)) }
    }

    fun setVibrationStrength(strength: Float) {
        updateSettings { it.copy(vibrationStrength = strength.coerceIn(0f, 1f)) }
    }

    fun setRgbRippleEnabled(enabled: Boolean) {
        updateSettings { it.copy(rgbRippleEnabled = enabled) }
    }

    fun setWpmReactivityEnabled(enabled: Boolean) {
        updateSettings { it.copy(wpmReactivityEnabled = enabled) }
    }

    fun setWpmReactivityScale(scale: Float) {
        updateSettings { it.copy(wpmReactivityScale = scale.coerceIn(0.5f, 2.0f)) }
    }

    fun setShowKeyPopups(enabled: Boolean) {
        updateSettings { it.copy(showKeyPopups = enabled) }
    }

    fun setShowNumberRow(enabled: Boolean) {
        updateSettings { it.copy(showNumberRow = enabled) }
    }

    fun setAutoCapitalize(enabled: Boolean) {
        updateSettings { it.copy(autoCapitalize = enabled) }
    }

    fun setDoubleSpacePeriod(enabled: Boolean) {
        updateSettings { it.copy(doubleSpacePeriod = enabled) }
    }

    fun resetDefaults() {
        previewAvroEngine.clear()
        previewEnglishBuffer.setLength(0)
        previewProbhatBuffer.setLength(0)
        lastCommittedWord = ""
        val defaults = KeyboardPrefs.reset(appContext)
        _uiState.update {
            it.copy(
                settings = defaults,
                composingText = "",
                candidatePills = CandidatePredictor.preTypingPills(defaults.languageMode, ""),
            )
        }
    }

    fun checkForUpdates(isManual: Boolean = true) {
        if (checkJob?.isActive == true) return
        checkJob = viewModelScope.launch {
            _uiState.update { current ->
                current.copy(
                    updateState = current.updateState.copy(
                        isChecking = true,
                        errorMessage = null,
                        statusText = if (isManual) "Checking GitHub…" else current.updateState.statusText,
                    )
                )
            }
            val installedVersion = GitHubReleaseUpdater.getInstalledVersionName(appContext)
            val result = GitHubReleaseUpdater.checkForLatestRelease(installedVersion)
            _uiState.update { current ->
                when (result) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        current.copy(
                            updateState = current.updateState.copy(
                                isChecking = false,
                                availableRelease = result.release,
                                showUpdateDialog = true,
                                statusText = "Update available: ${result.release.tagName}",
                                errorMessage = null,
                            )
                        )
                    }
                    is UpdateCheckResult.UpToDate -> {
                        current.copy(
                            updateState = current.updateState.copy(
                                isChecking = false,
                                availableRelease = null,
                                showUpdateDialog = false,
                                statusText = "Latest release installed (v$installedVersion)",
                                errorMessage = null,
                            )
                        )
                    }
                    is UpdateCheckResult.Error -> {
                        current.copy(
                            updateState = current.updateState.copy(
                                isChecking = false,
                                statusText = if (isManual) result.message else "v$installedVersion installed",
                                errorMessage = if (isManual) result.message else null,
                            )
                        )
                    }
                }
            }
        }
    }

    fun startInAppUpdate() {
        val state = _uiState.value.updateState
        val release = state.availableRelease ?: return
        if (downloadJob?.isActive == true) return

        val existingFile = state.downloadedApkFile
        if (existingFile != null && existingFile.exists()) {
            if (GitHubReleaseUpdater.canInstallPackages(appContext)) {
                _uiState.update {
                    it.copy(updateState = it.updateState.copy(needsInstallPermission = false, errorMessage = null))
                }
                val launched = GitHubReleaseUpdater.launchApkInstaller(appContext, existingFile)
                if (!launched) {
                    _uiState.update {
                        it.copy(
                            updateState = it.updateState.copy(
                                errorMessage = "Unable to open Android package installer. Try browser download."
                            )
                        )
                    }
                }
            } else {
                _uiState.update {
                    it.copy(updateState = it.updateState.copy(needsInstallPermission = true))
                }
            }
            return
        }

        downloadJob = viewModelScope.launch {
            _uiState.update { current ->
                current.copy(
                    updateState = current.updateState.copy(
                        isDownloading = true,
                        downloadProgress = 0,
                        needsInstallPermission = false,
                        errorMessage = null,
                    )
                )
            }

            val downloadResult = GitHubReleaseUpdater.downloadApk(
                context = appContext,
                release = release,
                onProgress = { pct ->
                    _uiState.update { current ->
                        current.copy(
                            updateState = current.updateState.copy(downloadProgress = pct)
                        )
                    }
                },
            )

            downloadResult.fold(
                onSuccess = { apkFile ->
                    val canInstall = GitHubReleaseUpdater.canInstallPackages(appContext)
                    _uiState.update { current ->
                        current.copy(
                            updateState = current.updateState.copy(
                                isDownloading = false,
                                downloadProgress = 100,
                                downloadedApkFile = apkFile,
                                needsInstallPermission = !canInstall,
                                errorMessage = null,
                            )
                        )
                    }
                    if (canInstall) {
                        val launched = GitHubReleaseUpdater.launchApkInstaller(appContext, apkFile)
                        if (!launched) {
                            _uiState.update { current ->
                                current.copy(
                                    updateState = current.updateState.copy(
                                        errorMessage = "APK downloaded, but Android installer failed to open."
                                    )
                                )
                            }
                        }
                    }
                },
                onFailure = { err ->
                    _uiState.update { current ->
                        current.copy(
                            updateState = current.updateState.copy(
                                isDownloading = false,
                                errorMessage = err.localizedMessage ?: "APK download failed",
                            )
                        )
                    }
                },
            )
        }
    }

    fun retryInstallIfPermitted() {
        val state = _uiState.value.updateState
        val file = state.downloadedApkFile ?: return
        if (state.needsInstallPermission && file.exists() && GitHubReleaseUpdater.canInstallPackages(appContext)) {
            _uiState.update { current ->
                current.copy(updateState = current.updateState.copy(needsInstallPermission = false, errorMessage = null))
            }
            GitHubReleaseUpdater.launchApkInstaller(appContext, file)
        }
    }

    fun openUpdateDialog() {
        if (_uiState.value.updateState.availableRelease != null) {
            _uiState.update { current ->
                current.copy(updateState = current.updateState.copy(showUpdateDialog = true))
            }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { current ->
            current.copy(updateState = current.updateState.copy(showUpdateDialog = false))
        }
    }

    private fun updateSettings(transform: (KeyboardSettings) -> KeyboardSettings) {
        _uiState.update { current ->
            val updated = transform(current.settings)
            KeyboardPrefs.save(appContext, updated)
            current.copy(settings = updated)
        }
    }
}
