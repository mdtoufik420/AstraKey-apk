package com.example

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.KeySoundKind
import com.example.audio.MechanicalSoundEngine
import com.example.haptic.MechanicalHapticEngine
import com.example.ime.AstraKeyboardView
import com.example.ime.AstraUtilityPanelView
import com.example.ime.CandidatePill
import com.example.ime.ClipboardAndEmojiController
import com.example.ime.CursorAction
import com.example.ime.EmojiPanelView
import com.example.ime.KeySpec
import com.example.ime.KeyType
import com.example.ime.UtilityPanelMode
import com.example.prefs.AstraRgbTheme
import com.example.prefs.DisplayMode
import com.example.prefs.KeyboardLanguageMode
import com.example.prefs.KeyboardSettings
import com.example.prefs.MechanicalSwitchProfile
import com.example.prefs.OneHandedMode
import com.example.ui.studio.CarbonGlassCard
import com.example.ui.studio.CncKeyboardChassis
import com.example.ui.studio.CompactHeroHeader
import com.example.ui.studio.DisplayModeSwitcherCard
import com.example.ui.studio.GitHubUpdaterStudioCard
import com.example.ui.studio.PrecisionStudioSlider
import com.example.ui.studio.ReleaseUpdateDialog
import com.example.ui.studio.SetupBentoStepper
import com.example.ui.studio.SwitchSensoryLabCard
import com.example.ui.studio.TactileHardwareSwitchTile
import com.example.ui.studio.TactileSegmentedOneHandedControl
import com.example.ui.studio.ThemeSwatchBentoGrid
import com.example.ui.theme.EInkInkBlack
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalStudioPalette
import com.example.ui.theme.NeonKeysTheme
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SolarOrange
import com.example.updater.GitHubReleaseUpdater
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_NeonKeys)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val isEInkMode = uiState.settings.displayMode == DisplayMode.E_INK_PAPER

            NeonKeysTheme(isEInkMode = isEInkMode) {
                val lifecycleOwner = LocalLifecycleOwner.current
                val context = LocalContext.current

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            viewModel.refreshImeStatus()
                            viewModel.retryInstallIfPermitted()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                AstraKeyStudioScreen(
                    uiState = uiState,
                    utilityController = viewModel.utilityController,
                    onOpenImeSettings = ::openImeSettings,
                    onShowImePicker = ::showInputMethodPicker,
                    onSelectDisplayMode = viewModel::setDisplayMode,
                    onPreviewCharacter = viewModel::onPreviewCharacter,
                    onPreviewSpace = viewModel::onPreviewSpace,
                    onPreviewBackspace = viewModel::onPreviewBackspace,
                    onPreviewEnter = viewModel::onPreviewEnter,
                    onPreviewCandidateSelected = viewModel::onPreviewCandidateSelected,
                    onPreviewLanguageChanged = viewModel::onPreviewLanguageChanged,
                    onOpenUtilityPanel = viewModel::openUtilityPanel,
                    onCloseUtilityPanel = viewModel::closeUtilityPanel,
                    onPreviewEmojiSelected = viewModel::onPreviewEmojiSelected,
                    onPreviewClipboardPaste = viewModel::onPreviewClipboardPaste,
                    onSelectRgbTheme = viewModel::setRgbTheme,
                    onSelectOneHandedMode = viewModel::setOneHandedMode,
                    onSelectSwitchProfile = viewModel::setSwitchProfile,
                    onSoundEnabledChanged = viewModel::setSoundEnabled,
                    onGlowRadiusChanged = viewModel::setGlowRadius,
                    onAnimationSpeedChanged = viewModel::setAnimationSpeed,
                    onKeyHeightChanged = viewModel::setKeyHeightScale,
                    onSoundVolumeChanged = viewModel::setSoundVolume,
                    onVibrationStrengthChanged = viewModel::setVibrationStrength,
                    onRgbRippleChanged = viewModel::setRgbRippleEnabled,
                    onWpmReactivityChanged = viewModel::setWpmReactivityEnabled,
                    onWpmReactivityScaleChanged = viewModel::setWpmReactivityScale,
                    onShowPopupsChanged = viewModel::setShowKeyPopups,
                    onShowNumberRowChanged = viewModel::setShowNumberRow,
                    onAutoCapitalizeChanged = viewModel::setAutoCapitalize,
                    onDoubleSpacePeriodChanged = viewModel::setDoubleSpacePeriod,
                    onResetDefaults = viewModel::resetDefaults,
                    onCheckForUpdates = { viewModel.checkForUpdates(isManual = true) },
                    onOpenUpdateDialog = viewModel::openUpdateDialog,
                )

                val release = uiState.updateState.availableRelease
                if (uiState.updateState.showUpdateDialog && release != null) {
                    ReleaseUpdateDialog(
                        release = release,
                        updateState = uiState.updateState,
                        onInAppUpdate = viewModel::startInAppUpdate,
                        onBrowserDownload = {
                            GitHubReleaseUpdater.openReleaseInBrowser(context, release.htmlUrl)
                        },
                        onGrantInstallPermission = {
                            context.startActivity(
                                GitHubReleaseUpdater.createUnknownSourcesSettingsIntent(context)
                            )
                        },
                        onDismiss = viewModel::dismissUpdateDialog,
                    )
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            viewModel.refreshImeStatus()
            viewModel.retryInstallIfPermitted()
        }
    }

    private fun openImeSettings() {
        val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    private fun showInputMethodPicker() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showInputMethodPicker()
    }
}

@Composable
private fun AstraKeyStudioScreen(
    uiState: CompanionUiState,
    utilityController: ClipboardAndEmojiController,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
    onSelectDisplayMode: (DisplayMode) -> Unit,
    onPreviewCharacter: (String, KeyboardLanguageMode) -> Unit,
    onPreviewSpace: () -> Unit,
    onPreviewBackspace: () -> Unit,
    onPreviewEnter: () -> Unit,
    onPreviewCandidateSelected: (String) -> Unit,
    onPreviewLanguageChanged: (KeyboardLanguageMode) -> Unit,
    onOpenUtilityPanel: (UtilityPanelMode) -> Unit,
    onCloseUtilityPanel: () -> Unit,
    onPreviewEmojiSelected: (String) -> Unit,
    onPreviewClipboardPaste: (String) -> Unit,
    onSelectRgbTheme: (AstraRgbTheme) -> Unit,
    onSelectOneHandedMode: (OneHandedMode) -> Unit,
    onSelectSwitchProfile: (MechanicalSwitchProfile) -> Unit,
    onSoundEnabledChanged: (Boolean) -> Unit,
    onGlowRadiusChanged: (Float) -> Unit,
    onAnimationSpeedChanged: (Float) -> Unit,
    onKeyHeightChanged: (Float) -> Unit,
    onSoundVolumeChanged: (Float) -> Unit,
    onVibrationStrengthChanged: (Float) -> Unit,
    onRgbRippleChanged: (Boolean) -> Unit,
    onWpmReactivityChanged: (Boolean) -> Unit,
    onWpmReactivityScaleChanged: (Float) -> Unit,
    onShowPopupsChanged: (Boolean) -> Unit,
    onShowNumberRowChanged: (Boolean) -> Unit,
    onAutoCapitalizeChanged: (Boolean) -> Unit,
    onDoubleSpacePeriodChanged: (Boolean) -> Unit,
    onResetDefaults: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
) {
    val p = LocalStudioPalette.current
    val context = LocalContext.current
    val soundEngine = remember { MechanicalSoundEngine(context) }
    val hapticEngine = remember { MechanicalHapticEngine(context) }

    DisposableEffect(Unit) {
        onDispose { soundEngine.release() }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(p.background),
        containerColor = p.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(p.background)
                .drawBehind {
                    if (p.isEInk) {
                        // Subtle tactile e-paper grain & fine stipple texture
                        val step = 18.dp.toPx()
                        val dotRadius = 0.75.dp.toPx()
                        val cols = (size.width / step).toInt() + 1
                        val rows = (size.height / step).toInt() + 1
                        for (r in 0..rows) {
                            for (c in 0..cols) {
                                val hash = ((r * 73856093) xor (c * 19349663)) and 0xFF
                                val jx = ((hash and 0x0F) - 7.5f) * (step * 0.05f)
                                val jy = (((hash shr 4) and 0x0F) - 7.5f) * (step * 0.05f)
                                val x = c * step + jx
                                val y = r * step + jy
                                drawCircle(
                                    color = if (hash % 3 == 0) {
                                        EInkInkBlack.copy(alpha = 0.032f)
                                    } else {
                                        Color(0xFF9C9688).copy(alpha = 0.055f)
                                    },
                                    radius = dotRadius,
                                    center = Offset(x, y),
                                )
                            }
                        }
                    } else {
                        // Subtle radial ambient warm glow behind the top header
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    SolarOrange.copy(alpha = 0.13f),
                                    SolarAmber.copy(alpha = 0.04f),
                                    Color.Transparent,
                                ),
                                center = Offset(size.width * 0.25f, 110.dp.toPx()),
                                radius = size.width * 0.72f,
                            ),
                            radius = size.width * 0.72f,
                            center = Offset(size.width * 0.25f, 110.dp.toPx()),
                        )
                    }
                }
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CompactHeroHeader(
                    isEnabled = uiState.isImeEnabled,
                    isSelected = uiState.isImeSelected,
                )

                DisplayModeSwitcherCard(
                    selectedMode = uiState.settings.displayMode,
                    onSelectMode = onSelectDisplayMode,
                )

                SetupBentoStepper(
                    isEnabled = uiState.isImeEnabled,
                    isSelected = uiState.isImeSelected,
                    onOpenSettings = onOpenImeSettings,
                    onChooseKeyboard = onShowImePicker,
                )

                InteractiveKeyboardChassisSection(
                    settings = uiState.settings,
                    candidatePills = uiState.candidatePills,
                    activeUtilityPanel = uiState.activeUtilityPanel,
                    utilityController = utilityController,
                    soundEngine = soundEngine,
                    hapticEngine = hapticEngine,
                    onCharacter = onPreviewCharacter,
                    onSpace = onPreviewSpace,
                    onBackspace = onPreviewBackspace,
                    onEnter = onPreviewEnter,
                    onCandidateSelected = onPreviewCandidateSelected,
                    onLanguageModeChanged = onPreviewLanguageChanged,
                    onDisplayModeChanged = onSelectDisplayMode,
                    onOpenUtilityPanel = onOpenUtilityPanel,
                    onCloseUtilityPanel = onCloseUtilityPanel,
                    onEmojiSelected = onPreviewEmojiSelected,
                    onClipboardPaste = onPreviewClipboardPaste,
                    onToggleOneHandedMode = onSelectOneHandedMode,
                    onSwitchToNextSystemIme = onShowImePicker,
                )

                BentoStudioControlsSection(
                    settings = uiState.settings,
                    updateState = uiState.updateState,
                    onSelectRgbTheme = onSelectRgbTheme,
                    onSelectOneHandedMode = onSelectOneHandedMode,
                    onSelectSwitchProfile = onSelectSwitchProfile,
                    onSoundEnabledChanged = onSoundEnabledChanged,
                    onGlowRadiusChanged = onGlowRadiusChanged,
                    onAnimationSpeedChanged = onAnimationSpeedChanged,
                    onKeyHeightChanged = onKeyHeightChanged,
                    onSoundVolumeChanged = onSoundVolumeChanged,
                    onVibrationStrengthChanged = onVibrationStrengthChanged,
                    onRgbRippleChanged = onRgbRippleChanged,
                    onWpmReactivityChanged = onWpmReactivityChanged,
                    onWpmReactivityScaleChanged = onWpmReactivityScaleChanged,
                    onTestSwitch = { profile, kind ->
                        val isStab = kind == KeySoundKind.SPACE ||
                            kind == KeySoundKind.ENTER ||
                            kind == KeySoundKind.BACKSPACE
                        soundEngine.playKeyClick(
                            profile = profile,
                            kind = kind,
                            volume = uiState.settings.soundVolume,
                            enabled = uiState.settings.soundEnabled,
                        )
                        hapticEngine.triggerKeyHaptic(
                            profile = profile,
                            intensity = uiState.settings.vibrationStrength,
                            isRepeat = false,
                            isStabilizer = isStab,
                        )
                    },
                    onShowPopupsChanged = onShowPopupsChanged,
                    onShowNumberRowChanged = onShowNumberRowChanged,
                    onAutoCapitalizeChanged = onAutoCapitalizeChanged,
                    onDoubleSpacePeriodChanged = onDoubleSpacePeriodChanged,
                    onResetDefaults = onResetDefaults,
                    onCheckForUpdates = onCheckForUpdates,
                    onOpenUpdateDialog = onOpenUpdateDialog,
                )

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun InteractiveKeyboardChassisSection(
    settings: KeyboardSettings,
    candidatePills: List<CandidatePill>,
    activeUtilityPanel: UtilityPanelMode,
    utilityController: ClipboardAndEmojiController,
    soundEngine: MechanicalSoundEngine,
    hapticEngine: MechanicalHapticEngine,
    onCharacter: (String, KeyboardLanguageMode) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onCandidateSelected: (String) -> Unit,
    onLanguageModeChanged: (KeyboardLanguageMode) -> Unit,
    onDisplayModeChanged: (DisplayMode) -> Unit,
    onOpenUtilityPanel: (UtilityPanelMode) -> Unit,
    onCloseUtilityPanel: () -> Unit,
    onEmojiSelected: (String) -> Unit,
    onClipboardPaste: (String) -> Unit,
    onToggleOneHandedMode: (OneHandedMode) -> Unit,
    onSwitchToNextSystemIme: () -> Unit,
) {
    val p = LocalStudioPalette.current

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.live_preview_title),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    letterSpacing = 1.2.sp,
                ),
                color = p.textMuted,
            )
            Text(
                text = stringResource(R.string.live_preview_subtitle),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                color = p.textSecondary,
            )
        }

        CncKeyboardChassis(
            settings = settings,
            activeUtilityPanel = activeUtilityPanel,
            onCycleLanguage = onLanguageModeChanged,
            onOpenUtilityPanel = onOpenUtilityPanel,
            onCloseUtilityPanel = onCloseUtilityPanel,
            onToggleOneHandedMode = onToggleOneHandedMode,
        ) {
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("interactive_rgb_preview"),
                factory = { ctx ->
                    val container = FrameLayout(ctx)
                    val kbView = AstraKeyboardView(ctx).apply {
                        tag = "kb"
                        isInlinePreview = true
                        applySettings(settings)
                    }
                    val emojiView = EmojiPanelView(ctx).apply {
                        tag = "emoji"
                        visibility = View.GONE
                        controller = utilityController
                        updateSettings(settings)
                    }
                    val panelView = AstraUtilityPanelView(ctx).apply {
                        tag = "panel"
                        visibility = View.GONE
                        controller = utilityController
                        updateSettings(settings)
                    }
                    container.addView(kbView)
                    container.addView(emojiView)
                    container.addView(panelView)
                    container
                },
                update = { container ->
                    val kbView = container.findViewWithTag<AstraKeyboardView>("kb")
                    val emojiView = container.findViewWithTag<EmojiPanelView>("emoji")
                    val panelView = container.findViewWithTag<AstraUtilityPanelView>("panel")

                    when (activeUtilityPanel) {
                        UtilityPanelMode.NONE -> {
                            emojiView.visibility = View.GONE
                            panelView.visibility = View.GONE
                            kbView.visibility = View.VISIBLE
                        }
                        UtilityPanelMode.EMOJI -> {
                            kbView.visibility = View.GONE
                            panelView.visibility = View.GONE
                            emojiView.visibility = View.VISIBLE
                            emojiView.updateSettings(settings)
                            emojiView.refreshContent()
                        }
                        UtilityPanelMode.CLIPBOARD, UtilityPanelMode.CURSOR -> {
                            kbView.visibility = View.GONE
                            emojiView.visibility = View.GONE
                            panelView.visibility = View.VISIBLE
                            panelView.showMode(activeUtilityPanel, settings)
                        }
                    }

                    kbView.applySettings(settings)
                    kbView.setCandidatePills(candidatePills)
                    kbView.listener = object : AstraKeyboardView.Listener {
                        override fun onCharacterKey(key: KeySpec, outputText: String, mode: KeyboardLanguageMode) {
                            onCharacter(outputText, mode)
                        }

                        override fun onSpaceKey(mode: KeyboardLanguageMode) = onSpace()
                        override fun onBackspace(isRepeat: Boolean, mode: KeyboardLanguageMode) = onBackspace()
                        override fun onEnter(mode: KeyboardLanguageMode) = onEnter()
                        override fun onCandidateSelected(candidate: String) = onCandidateSelected(candidate)
                        override fun onLanguageModeChanged(newMode: KeyboardLanguageMode) = onLanguageModeChanged(newMode)
                        override fun onDisplayModeChanged(newMode: DisplayMode) = onDisplayModeChanged(newMode)
                        override fun onOpenUtilityPanel(panelMode: UtilityPanelMode) = onOpenUtilityPanel(panelMode)
                        override fun onToggleOneHandedMode(nextMode: OneHandedMode) = onToggleOneHandedMode(nextMode)
                        override fun onSwitchToNextSystemIme() = onSwitchToNextSystemIme()
                        override fun onOpenSettings() = Unit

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
                            soundEngine.playKeyClick(
                                profile = settings.switchProfile,
                                kind = soundKind,
                                volume = settings.soundVolume * (if (isRepeat) 0.55f else 1f),
                                enabled = settings.soundEnabled,
                            )
                            hapticEngine.triggerKeyHaptic(
                                profile = settings.switchProfile,
                                intensity = settings.vibrationStrength,
                                isRepeat = isRepeat,
                                isStabilizer = isStabilizer,
                            )
                        }
                    }

                    emojiView.updateSettings(settings)
                    emojiView.listener = object : EmojiPanelView.Listener {
                        override fun onEmojiSelected(emoji: String) = onEmojiSelected(emoji)
                        override fun onCloseEmojiPanel() = onCloseUtilityPanel()
                        override fun onEmojiBackspace(isRepeat: Boolean) {
                            onBackspace()
                            soundEngine.playKeyClick(
                                profile = settings.switchProfile,
                                kind = KeySoundKind.BACKSPACE,
                                volume = settings.soundVolume * (if (isRepeat) 0.55f else 0.95f),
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
                    }

                    panelView.updateSettings(settings)
                    panelView.listener = object : AstraUtilityPanelView.Listener {
                        override fun onClosePanel() = onCloseUtilityPanel()
                        override fun onEmojiSelected(emoji: String) = onEmojiSelected(emoji)
                        override fun onClipboardPaste(text: String) = onClipboardPaste(text)
                        override fun onClipboardDelete(index: Int) {
                            utilityController.removeClip(index)
                            panelView.refreshContent()
                        }

                        override fun onClipboardClearAll() {
                            utilityController.clearClips()
                            panelView.refreshContent()
                        }

                        override fun onCursorAction(action: CursorAction, isSelectionActive: Boolean) {
                            if (action == CursorAction.BACKSPACE) onBackspace()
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
                    }
                },
            )
        }
    }
}

@Composable
private fun BentoStudioControlsSection(
    settings: KeyboardSettings,
    updateState: UpdateUiState,
    onSelectRgbTheme: (AstraRgbTheme) -> Unit,
    onSelectOneHandedMode: (OneHandedMode) -> Unit,
    onSelectSwitchProfile: (MechanicalSwitchProfile) -> Unit,
    onSoundEnabledChanged: (Boolean) -> Unit,
    onGlowRadiusChanged: (Float) -> Unit,
    onAnimationSpeedChanged: (Float) -> Unit,
    onKeyHeightChanged: (Float) -> Unit,
    onSoundVolumeChanged: (Float) -> Unit,
    onVibrationStrengthChanged: (Float) -> Unit,
    onRgbRippleChanged: (Boolean) -> Unit,
    onWpmReactivityChanged: (Boolean) -> Unit,
    onWpmReactivityScaleChanged: (Float) -> Unit,
    onTestSwitch: (MechanicalSwitchProfile, KeySoundKind) -> Unit,
    onShowPopupsChanged: (Boolean) -> Unit,
    onShowNumberRowChanged: (Boolean) -> Unit,
    onAutoCapitalizeChanged: (Boolean) -> Unit,
    onDoubleSpacePeriodChanged: (Boolean) -> Unit,
    onResetDefaults: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
) {
    val p = LocalStudioPalette.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Palette,
                contentDescription = null,
                tint = p.accentPrimary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(R.string.rgb_engine_title),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    letterSpacing = 1.2.sp,
                ),
                color = p.textMuted,
            )
        }

        // Bento Card 1: RGB Swatch Profiles & Ergonomic One-Handed Segmented Track
        CarbonGlassCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ThemeSwatchBentoGrid(
                    selectedTheme = settings.rgbTheme,
                    onSelectRgbTheme = onSelectRgbTheme,
                )

                HorizontalDivider(
                    thickness = if (p.isEInk) 1.5.dp else 1.dp,
                    color = p.borderPrimary,
                )

                TactileSegmentedOneHandedControl(
                    selectedMode = settings.oneHandedMode,
                    onSelectMode = onSelectOneHandedMode,
                )
            }
        }

        // Bento Card 2: Switch & Sensory Lab (Acoustic Profiles, Test Pad, Haptics, RGB Ripple & WPM)
        SwitchSensoryLabCard(
            settings = settings,
            onSelectSwitchProfile = onSelectSwitchProfile,
            onSoundEnabledChanged = onSoundEnabledChanged,
            onSoundVolumeChanged = onSoundVolumeChanged,
            onVibrationStrengthChanged = onVibrationStrengthChanged,
            onRgbRippleChanged = onRgbRippleChanged,
            onWpmReactivityChanged = onWpmReactivityChanged,
            onWpmReactivityScaleChanged = onWpmReactivityScaleChanged,
            onTestSwitch = onTestSwitch,
        )

        // Bento Grid Row 3: 2x2 Tactile Hardware Switch Tiles
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TactileHardwareSwitchTile(
                    title = stringResource(R.string.setting_number_row),
                    subtitle = stringResource(R.string.setting_number_row_desc),
                    checked = settings.showNumberRow,
                    testTag = "switch_number_row",
                    onCheckedChange = onShowNumberRowChanged,
                    modifier = Modifier.weight(1f),
                )
                TactileHardwareSwitchTile(
                    title = stringResource(R.string.setting_auto_caps),
                    subtitle = stringResource(R.string.setting_auto_caps_desc),
                    checked = settings.autoCapitalize,
                    testTag = "switch_auto_caps",
                    onCheckedChange = onAutoCapitalizeChanged,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TactileHardwareSwitchTile(
                    title = stringResource(R.string.setting_double_space_period),
                    subtitle = stringResource(R.string.setting_double_space_period_desc),
                    checked = settings.doubleSpacePeriod,
                    testTag = "switch_double_space_period",
                    onCheckedChange = onDoubleSpacePeriodChanged,
                    modifier = Modifier.weight(1f),
                )
                TactileHardwareSwitchTile(
                    title = stringResource(R.string.setting_key_popup),
                    subtitle = stringResource(R.string.setting_key_popup_desc),
                    checked = settings.showKeyPopups,
                    testTag = "switch_key_popups",
                    onCheckedChange = onShowPopupsChanged,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Bento Card 4: Precision Hardware Lighting & Chassis Sliders
        CarbonGlassCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                PrecisionStudioSlider(
                    icon = Icons.Rounded.AutoAwesome,
                    label = stringResource(R.string.setting_glow_radius),
                    valueText = String.format("%.2fx", settings.glowRadiusScale),
                    value = settings.glowRadiusScale,
                    valueRange = 0.6f..2.0f,
                    testTag = "slider_glow_radius",
                    onValueChange = onGlowRadiusChanged,
                )

                PrecisionStudioSlider(
                    icon = Icons.Rounded.Speed,
                    label = stringResource(R.string.setting_animation_speed),
                    valueText = String.format("%.2fx", settings.animationSpeedScale),
                    value = settings.animationSpeedScale,
                    valueRange = 0.5f..2.5f,
                    testTag = "slider_animation_speed",
                    onValueChange = onAnimationSpeedChanged,
                )

                PrecisionStudioSlider(
                    icon = Icons.Rounded.Height,
                    label = stringResource(R.string.setting_key_height),
                    valueText = "${(settings.keyHeightScale * 100).roundToInt()}%",
                    value = settings.keyHeightScale,
                    valueRange = 0.85f..1.25f,
                    testTag = "slider_key_height",
                    onValueChange = onKeyHeightChanged,
                )
            }
        }

        // GitHub Release Updater Card
        GitHubUpdaterStudioCard(
            updateState = updateState,
            installedVersion = BuildConfig.VERSION_NAME,
            onCheckForUpdates = onCheckForUpdates,
            onOpenUpdateDialog = onOpenUpdateDialog,
        )

        // Factory Reset Action
        OutlinedButton(
            onClick = onResetDefaults,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("reset_defaults_button"),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(if (p.isEInk) 1.5.dp else 1.dp, p.borderPrimary),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = p.cardSurface,
                contentColor = p.textSecondary,
            ),
        ) {
            Icon(
                imageVector = Icons.Rounded.RestartAlt,
                contentDescription = null,
                tint = p.accentPrimary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.setting_reset_defaults),
                style = MaterialTheme.typography.labelLarge,
                color = p.textPrimary,
            )
        }
    }
}
