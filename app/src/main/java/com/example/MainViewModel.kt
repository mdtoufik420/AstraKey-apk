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
    val suggestions: List<String> = emptyList(),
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
    val utilityController = ClipboardAndEmojiController(appContext)

    private val _uiState = MutableStateFlow(
        CompanionUiState(settings = KeyboardPrefs.load(appContext))
    )
    val uiState: StateFlow<CompanionUiState> = _uiState.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        val latest = KeyboardPrefs.load(appContext)
        _uiState.update { current ->
            if (current.settings == latest) current else current.copy(settings = latest)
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
        _uiState.update {
            it.copy(
                committedText = value,
                composingText = "",
                suggestions = emptyList(),
            )
        }
    }

    fun clearTestText() {
        previewAvroEngine.clear()
        previewEnglishBuffer.setLength(0)
        _uiState.update {
            it.copy(
                committedText = "",
                composingText = "",
                suggestions = emptyList(),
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
                        suggestions = previewAvroEngine.getCandidates(),
                    )
                }
                return
            }
            val mapped = when (ch) {
                '.' -> "।"
                '$' -> "৳"
                else -> outputText
            }
            commitPendingAndAppend(mapped)
            return
        }

        commitPendingAndAppend(outputText)
        if (mode == KeyboardLanguageMode.ENGLISH_QWERTY) {
            if (outputText.length == 1 && outputText[0].isLetter()) {
                previewEnglishBuffer.append(outputText[0])
                _uiState.update {
                    it.copy(suggestions = EnglishWordSuggester.suggest(previewEnglishBuffer.toString()))
                }
            } else {
                previewEnglishBuffer.setLength(0)
                _uiState.update { it.copy(suggestions = emptyList()) }
            }
        }
    }

    fun onPreviewSpace() {
        previewEnglishBuffer.setLength(0)
        if (previewAvroEngine.isComposing) {
            val word = previewAvroEngine.bestTransliteration()
            previewAvroEngine.clear()
            _uiState.update {
                it.copy(
                    committedText = it.committedText + word + " ",
                    composingText = "",
                    suggestions = emptyList(),
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    committedText = it.committedText + " ",
                    suggestions = emptyList(),
                )
            }
        }
    }

    fun onPreviewBackspace() {
        if (previewAvroEngine.isComposing) {
            previewAvroEngine.backspace()
            val updated = previewAvroEngine.bestTransliteration()
            _uiState.update {
                it.copy(
                    composingText = updated,
                    suggestions = if (updated.isEmpty()) emptyList() else previewAvroEngine.getCandidates(),
                )
            }
        } else {
            if (previewEnglishBuffer.isNotEmpty()) {
                previewEnglishBuffer.deleteCharAt(previewEnglishBuffer.length - 1)
            }
            _uiState.update {
                val updatedCommitted = if (it.committedText.isEmpty()) "" else it.committedText.dropLast(1)
                it.copy(
                    committedText = updatedCommitted,
                    suggestions = EnglishWordSuggester.suggest(previewEnglishBuffer.toString()),
                )
            }
        }
    }

    fun onPreviewEnter() {
        previewEnglishBuffer.setLength(0)
        commitPendingAndAppend("\n")
    }

    fun onPreviewCandidateSelected(candidate: String) {
        if (previewAvroEngine.isComposing) {
            previewAvroEngine.clear()
            _uiState.update {
                it.copy(
                    committedText = it.committedText + candidate + " ",
                    composingText = "",
                    suggestions = emptyList(),
                )
            }
        } else if (previewEnglishBuffer.isNotEmpty()) {
            val len = previewEnglishBuffer.length
            previewEnglishBuffer.setLength(0)
            _uiState.update {
                val trimmed = if (it.committedText.length >= len) it.committedText.dropLast(len) else it.committedText
                it.copy(
                    committedText = trimmed + candidate + " ",
                    suggestions = emptyList(),
                )
            }
        }
    }

    fun onPreviewLanguageChanged(newMode: KeyboardLanguageMode) {
        previewEnglishBuffer.setLength(0)
        if (previewAvroEngine.isComposing) {
            val word = previewAvroEngine.bestTransliteration()
            previewAvroEngine.clear()
            _uiState.update {
                it.copy(
                    committedText = it.committedText + word,
                    composingText = "",
                    suggestions = emptyList(),
                    settings = it.settings.copy(languageMode = newMode),
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    suggestions = emptyList(),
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
        commitPendingAndAppend(emoji)
    }

    fun onPreviewClipboardPaste(text: String) {
        commitPendingAndAppend(text)
        closeUtilityPanel()
    }

    private fun commitPendingAndAppend(suffix: String) {
        val pending = if (previewAvroEngine.isComposing) {
            val w = previewAvroEngine.bestTransliteration()
            previewAvroEngine.clear()
            w
        } else {
            ""
        }
        _uiState.update {
            it.copy(
                committedText = it.committedText + pending + suffix,
                composingText = "",
                suggestions = emptyList(),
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
        val defaults = KeyboardPrefs.reset(appContext)
        _uiState.update {
            it.copy(
                settings = defaults,
                composingText = "",
                suggestions = emptyList(),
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
            val result = GitHubReleaseUpdater.checkForLatestRelease(BuildConfig.VERSION_NAME)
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
                                statusText = "Latest release installed (v${BuildConfig.VERSION_NAME})",
                                errorMessage = null,
                            )
                        )
                    }
                    is UpdateCheckResult.Error -> {
                        current.copy(
                            updateState = current.updateState.copy(
                                isChecking = false,
                                statusText = if (isManual) result.message else "v${BuildConfig.VERSION_NAME} installed",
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
