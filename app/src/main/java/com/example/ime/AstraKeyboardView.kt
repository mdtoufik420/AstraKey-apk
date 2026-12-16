package com.example.ime

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.util.SparseArray
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.PopupWindow
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.example.R
import com.example.prefs.DisplayMode
import com.example.prefs.KeyboardLanguageMode
import com.example.prefs.KeyboardPrefs
import com.example.prefs.KeyboardSettings
import com.example.prefs.OneHandedMode
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Hardware-accelerated 120fps Canvas keyboard view for AstraKey.
 * Supports:
 * - Top Utility Toolbar (Emoji, Clipboard, Cursor Pad, One-Handed, E-Ink/RGB Toggle, Next IME, Settings) & Suggestion Strip
 * - Dedicated Number Row (1-0) & Long-Press Alternatives Popup Selector
 * - Multi-touch RadialGradient RGB bursts OR zero-glare E-Ink Paper Day Mode
 * - English (QWERTY), Bangla Avro Phonetic, and Bangla Probhat layouts
 */
class AstraKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    interface Listener {
        fun onCharacterKey(key: KeySpec, outputText: String, mode: KeyboardLanguageMode)
        fun onSpaceKey(mode: KeyboardLanguageMode)
        fun onBackspace(isRepeat: Boolean, mode: KeyboardLanguageMode)
        fun onEnter(mode: KeyboardLanguageMode)
        fun onCandidateSelected(candidate: String)
        fun onLanguageModeChanged(newMode: KeyboardLanguageMode)
        fun onDisplayModeChanged(newMode: DisplayMode) {}
        fun onOpenUtilityPanel(panelMode: UtilityPanelMode)
        fun onToggleOneHandedMode(nextMode: OneHandedMode)
        fun onSwitchToNextSystemIme()
        fun onOpenSettings()
        fun onKeyFeedback(key: KeySpec, isRepeat: Boolean = false)
    }

    private data class RgbRipple(
        val id: Long,
        val centerX: Float,
        val centerY: Float,
        val startTimeMs: Long,
        val hue: Float,
        val primaryColor: Int,
        val secondaryColor: Int,
        val tertiaryColor: Int,
        val maxRadius: Float,
        @Volatile var progress: Float = 0f,
        @Volatile var alpha: Float = 1f,
        var animator: ValueAnimator? = null,
    )

    private data class EInkFlash(
        val keyId: String,
        val startTimeMs: Long,
    )

    private data class StripAction(
        val id: String,
        val rect: RectF,
        val action: () -> Unit,
    )

    private data class CandidateChipBounds(
        val pill: CandidatePill,
        val rect: RectF,
    )

    private data class PointerState(
        val pointerId: Int,
        var activeKey: KeyBounds? = null,
        val downX: Float,
        val downY: Float,
        var lastX: Float,
        var lastY: Float,
        var swipeAnchorX: Float = downX,
        var longPressAnchorX: Float = downX,
        var stripLastX: Float = downX,
        var altSlideActivated: Boolean = false,
        var didSwipeSwitch: Boolean = false,
        var didStripScroll: Boolean = false,
        var longPressTriggered: Boolean = false,
        var startedInStrip: Boolean = false,
        var isSelectingAltChars: Boolean = false,
    )

    var listener: Listener? = null
    var isInlinePreview: Boolean = false

    private var settings: KeyboardSettings = KeyboardPrefs.load(context)
    private var languageMode: KeyboardLanguageMode = settings.languageMode
    private var currentLayer: KeyboardLayer = KeyboardLayer.PRIMARY
    private var shiftState: ShiftState = ShiftState.OFF
    private var enterLabel: String = "↵"
    private var candidatePills: List<CandidatePill> = emptyList()
    private var candidateScrollX: Float = 0f
    private var maxCandidateScrollX: Float = 0f
    private var stripViewportLeft: Float = 0f
    private var stripViewportRight: Float = 0f
    private var forceShowToolbar: Boolean = false

    private val keyBoundsList = mutableListOf<KeyBounds>()
    private val candidateChips = mutableListOf<CandidateChipBounds>()
    private val stripActions = mutableListOf<StripAction>()
    private val oneHandedExpandRect = RectF()
    private val oneHandedFlipRect = RectF()

    private val activePointers = SparseArray<PointerState>()
    private val pressedKeyIds = mutableSetOf<String>()
    private val activeRipples = CopyOnWriteArrayList<RgbRipple>()
    private val eInkFlashes = CopyOnWriteArrayList<EInkFlash>()
    private val rippleIdGen = AtomicLong(0L)
    private val wpmTracker = WpmTracker()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val density = resources.displayMetrics.density

    private var lastShiftTapTimeMs: Long = 0L
    private var activeBackspacePointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var activeShiftPointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var activeAltPointerId: Int = MotionEvent.INVALID_POINTER_ID

    // Long-press alternatives state
    private var altSelectorKey: KeyBounds? = null
    private var altCharsList: List<String> = emptyList()
    private var altSelectedIndex: Int = 0
    private var altPopupStartXInView: Float = 0f
    private val altPopupCellWidthPx: Float = 38f * density
    private val altPopupRect = RectF()
    private val altCellRects = mutableListOf<RectF>()

    // Ambient animation & horizontal sweep wave state
    @Volatile
    private var ambientPhase: Float = 0f
    private var lastAmbientFrameMs: Long = 0L
    private var ambientAnimator: ValueAnimator? = null

    @Volatile
    private var sweepProgress: Float = -1f
    @Volatile
    private var sweepDirection: Int = 1
    private var sweepAnimator: ValueAnimator? = null

    private val candidateStripHeightPx = 44f * density
    private val outerPadX = 7f * density
    private val outerPadTop = 7f * density
    private val outerPadBottom = 9f * density
    private val keyGapX = 6f * density
    private val keyGapY = 7f * density
    private val keyCornerRadius = 8.5f * density
    private val skirtDepthPx = 3.5f * density
    private val pressDepthPx = 2.5f * density
    private val spaceSwipeThresholdPx = 36f * density
    private val surfaceSwipeThresholdPx = 94f * density
    private val maxKeybedWidthPx = 700f * density

    private var colorCycleIndex = 0

    private val keyTypeface: Typeface = try {
        ResourcesCompat.getFont(context, R.font.space_grotesk) ?: Typeface.DEFAULT_BOLD
    } catch (_: Throwable) {
        Typeface.DEFAULT_BOLD
    }
    private val monoTypeface: Typeface = try {
        ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
    } catch (_: Throwable) {
        Typeface.MONOSPACE
    }

    private val chassisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF06070A.toInt() }
    private val stripBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF090B10.toInt() }
    private val topBarPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ambientBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    }
    private val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    }
    private val keyDropShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB8000000.toInt() }
    private val keyUnderglowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    }
    private val keyUnderLipGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * density
    }
    private val keySkirtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0A0C10.toInt() }
    private val keySkirtWallHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.8f * density
        color = 0x1AFFFFFF
    }
    private val keyFacePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val keyDishPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val keyTopSpecularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.0f * density
    }
    private val keyCapRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.9f * density
    }
    private val eInkOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = EINK_INK
    }
    private val eInkStipplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = EINK_INK
    }
    private val keyInnerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val keyTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF4F7FF.toInt()
        textAlign = Paint.Align.CENTER
        typeface = keyTypeface
        isFakeBoldText = true
    }
    private val keyHintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF838EAC.toInt()
        textAlign = Paint.Align.RIGHT
        typeface = monoTypeface
        textSize = 9.2f * density
    }
    private val spaceBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = keyTypeface
        textSize = 11.5f * density
        letterSpacing = 0.04f
    }
    private val shiftLedPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val chipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val chipBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.1f * density
    }
    private val chipTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = keyTypeface
        textSize = 13.5f * density
    }
    private val stripStatusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = monoTypeface
        textSize = 11f * density
    }
    private val stripIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val inlinePopupBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF161922.toInt() }
    private val inlinePopupGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val inlinePopupBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
    }
    private val inlinePopupTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = keyTypeface
        textSize = 22f * density
        isFakeBoldText = true
    }

    private val tempRect = RectF()
    private val tempBevelRect = RectF()
    private val tempDishRect = RectF()
    private val tempGlowRect = RectF()
    private val tempShadowRect = RectF()
    private val tempSkirtRect = RectF()
    private val tempLedRect = RectF()
    private val tempInlinePopupRect = RectF()

    private val keyCapTopNormalColors = intArrayOf(0xFF1D212E.toInt(), 0xFF171B26.toInt(), 0xFF131620.toInt())
    private val keyCapTopModifierColors = intArrayOf(0xFF191D29.toInt(), 0xFF141822.toInt(), 0xFF10131C.toInt())
    private val keyCapTopPressedColors = intArrayOf(0xFF252B3B.toInt(), 0xFF1C212E.toInt(), 0xFF151924.toInt())
    private val keyCapGradientStops = floatArrayOf(0f, 0.52f, 1f)
    private val keyDishColors = intArrayOf(0x1C040508, 0x00000000, 0x10FFFFFF)

    private val popupBubbleView = KeyPreviewBubbleView(context, keyTypeface, density)
    private val altPopupView = AltCharsPopupView(context, keyTypeface, density)
    private var keyPopupWindow: PopupWindow? = null
    private var altPopupWindow: PopupWindow? = null
    private var inlinePopupKey: KeyBounds? = null
    private var inlinePopupLabel: String = ""
    private var inlinePopupAccent: Int = 0xFF00F5D4.toInt()

    private val isEInk: Boolean
        get() = settings.displayMode == DisplayMode.E_INK_PAPER

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        post {
            val prevHeight = settings.keyHeightScale
            val prevNumRow = settings.showNumberRow
            val prevOneHanded = settings.oneHandedMode
            val prevMode = settings.languageMode
            val prevDisplay = settings.displayMode
            settings = KeyboardPrefs.load(context)
            if (key == KeyboardPrefs.KEY_LANGUAGE_MODE && settings.languageMode != prevMode) {
                languageMode = settings.languageMode
                currentLayer = KeyboardLayer.PRIMARY
                shiftState = ShiftState.OFF
            }
            if (prevDisplay != settings.displayMode && isEInk) {
                activeRipples.forEach { it.animator?.cancel() }
                activeRipples.clear()
            } else if (prevDisplay != settings.displayMode && !isEInk) {
                eInkFlashes.clear()
            }
            if (prevHeight != settings.keyHeightScale || prevNumRow != settings.showNumberRow) {
                requestLayout()
            }
            if (prevNumRow != settings.showNumberRow ||
                prevOneHanded != settings.oneHandedMode ||
                prevMode != settings.languageMode
            ) {
                rebuildKeyBounds()
            }
            syncAmbientAnimator()
            invalidate()
        }
    }

    private val wpmDecayRunnable = object : Runnable {
        override fun run() {
            val wpm = wpmTracker.currentWpm(SystemClock.uptimeMillis())
            invalidate()
            if (wpm > 0) {
                mainHandler.postDelayed(this, 360L)
            }
        }
    }

    private val backspaceRepeatRunnable = object : Runnable {
        override fun run() {
            if (activeBackspacePointerId != MotionEvent.INVALID_POINTER_ID) {
                val ptr = activePointers.get(activeBackspacePointerId)
                val keyBounds = ptr?.activeKey
                if (keyBounds != null && keyBounds.key.type == KeyType.BACKSPACE) {
                    listener?.onBackspace(isRepeat = true, mode = languageMode)
                    listener?.onKeyFeedback(keyBounds.key, isRepeat = true)
                    spawnRipple(keyBounds.centerX, keyBounds.centerY, intensity = 0.55f)
                    mainHandler.postDelayed(this, 52L)
                }
            }
        }
    }

    private val shiftLongPressRunnable = object : Runnable {
        override fun run() {
            if (activeShiftPointerId != MotionEvent.INVALID_POINTER_ID) {
                val ptr = activePointers.get(activeShiftPointerId)
                if (ptr != null && ptr.activeKey?.key?.type == KeyType.SHIFT) {
                    ptr.longPressTriggered = true
                    shiftState = ShiftState.CAPS_LOCK
                    listener?.onKeyFeedback(ptr.activeKey!!.key, isRepeat = false)
                    spawnRipple(ptr.activeKey!!.centerX, ptr.activeKey!!.centerY, intensity = 1.15f)
                    invalidate()
                }
            }
        }
    }

    private val altCharsLongPressRunnable = object : Runnable {
        override fun run() {
            if (activeAltPointerId != MotionEvent.INVALID_POINTER_ID) {
                val ptr = activePointers.get(activeAltPointerId)
                val kb = ptr?.activeKey
                if (ptr != null && kb != null && kb.key.altChars.isNotEmpty() && !ptr.didSwipeSwitch) {
                    ptr.isSelectingAltChars = true
                    ptr.longPressTriggered = true
                    ptr.longPressAnchorX = ptr.lastX
                    ptr.altSlideActivated = false
                    dismissKeyPopup()
                    showAltCharsSelector(kb, ptr.lastX)
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    invalidate()
                }
            }
        }
    }

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
        isClickable = true
        isFocusable = false
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        settings = KeyboardPrefs.load(context)
        languageMode = settings.languageMode
        KeyboardPrefs.prefs(context).registerOnSharedPreferenceChangeListener(prefListener)
        syncAmbientAnimator()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        KeyboardPrefs.prefs(context).unregisterOnSharedPreferenceChangeListener(prefListener)
        cancelAllAnimations()
        dismissKeyPopup()
        dismissAltCharsSelector()
        mainHandler.removeCallbacksAndMessages(null)
    }

    fun applySettings(newSettings: KeyboardSettings) {
        val heightChanged = newSettings.keyHeightScale != settings.keyHeightScale ||
            newSettings.showNumberRow != settings.showNumberRow
        val modeChanged = newSettings.languageMode != languageMode
        val displayChanged = newSettings.displayMode != settings.displayMode
        val layoutChanged = modeChanged ||
            newSettings.showNumberRow != settings.showNumberRow ||
            newSettings.oneHandedMode != settings.oneHandedMode

        settings = newSettings
        if (modeChanged) {
            languageMode = newSettings.languageMode
            currentLayer = KeyboardLayer.PRIMARY
            shiftState = ShiftState.OFF
        }
        if (displayChanged && isEInk) {
            activeRipples.forEach { it.animator?.cancel() }
            activeRipples.clear()
        }
        if (layoutChanged) rebuildKeyBounds()
        if (heightChanged) requestLayout()
        syncAmbientAnimator()
        invalidate()
    }

    fun setCandidates(newCandidates: List<String>) {
        setCandidatePills(
            newCandidates.mapIndexed { idx, word ->
                CandidatePill(text = word, isPrimary = idx == 0, isRawBuffer = false, commitText = word)
            }
        )
    }

    fun setCandidatePills(newPills: List<CandidatePill>) {
        if (newPills == candidatePills) return
        candidatePills = newPills
        candidateScrollX = 0f
        if (newPills.isNotEmpty()) {
            forceShowToolbar = false
        }
        rebuildCandidateStripBounds()
        invalidate()
    }

    fun setShiftState(state: ShiftState) {
        if (shiftState != state) {
            shiftState = state
            invalidate()
        }
    }

    fun setEnterActionLabel(label: String) {
        if (enterLabel != label) {
            enterLabel = label
            invalidate()
        }
    }

    fun getActiveLanguageMode(): KeyboardLanguageMode = languageMode

    fun setLanguageMode(mode: KeyboardLanguageMode, triggerSweep: Boolean = false, direction: Int = 1) {
        if (languageMode == mode) return
        languageMode = mode
        currentLayer = KeyboardLayer.PRIMARY
        shiftState = ShiftState.OFF
        KeyboardPrefs.saveLanguageMode(context, mode)
        rebuildKeyBounds()
        rebuildCandidateStripBounds()
        if (triggerSweep) triggerSweepWave(direction)
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val hasFiveRows = currentLayer == KeyboardLayer.PRIMARY && settings.showNumberRow
        val baseKeybedHeight = when {
            isInlinePreview && hasFiveRows -> 212f * density
            isInlinePreview -> 186f * density
            hasFiveRows -> 252f * density
            else -> 220f * density
        }
        val scaledKeybed = baseKeybedHeight * settings.keyHeightScale
        val desiredHeight = (candidateStripHeightPx + scaledKeybed).toInt()
            .coerceIn((200f * density).toInt(), (380f * density).toInt())

        val heightMode = MeasureSpec.getMode(heightMeasureSpec)
        val heightSize = MeasureSpec.getSize(heightMeasureSpec)
        val finalHeight = when (heightMode) {
            MeasureSpec.EXACTLY -> heightSize
            MeasureSpec.AT_MOST -> min(desiredHeight, heightSize)
            else -> desiredHeight
        }
        setMeasuredDimension(width, finalHeight)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildKeyBounds()
        rebuildCandidateStripBounds()
    }

    private fun rebuildKeyBounds() {
        keyBoundsList.clear()
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val rows = ProbhatLayout.rowsFor(languageMode, currentLayer, settings.showNumberRow)
        val fullKeybedW = min(w - outerPadX * 2f, maxKeybedWidthPx)
        val keybedWidth = when (settings.oneHandedMode) {
            OneHandedMode.OFF -> fullKeybedW
            OneHandedMode.LEFT, OneHandedMode.RIGHT -> fullKeybedW * 0.82f
        }
        val startX = when (settings.oneHandedMode) {
            OneHandedMode.OFF -> (w - keybedWidth) * 0.5f
            OneHandedMode.LEFT -> outerPadX
            OneHandedMode.RIGHT -> w - outerPadX - keybedWidth
        }

        val keybedTop = candidateStripHeightPx + outerPadTop
        val availableHeight = max(84f * density, h - keybedTop - outerPadBottom)
        val rowCount = rows.size
        val rowGap = if (rowCount >= 5) 5.5f * density else keyGapY
        val rowHeight = (availableHeight - rowGap * (rowCount - 1)) / rowCount

        // One-handed gutter buttons
        if (settings.oneHandedMode != OneHandedMode.OFF) {
            val gutterLeft = if (settings.oneHandedMode == OneHandedMode.RIGHT) outerPadX + 4f * density else startX + keybedWidth + 6f * density
            val gutterRight = if (settings.oneHandedMode == OneHandedMode.RIGHT) startX - 6f * density else w - outerPadX - 4f * density
            val btnSize = min(38f * density, gutterRight - gutterLeft)
            val cx = (gutterLeft + gutterRight) * 0.5f
            val midY = keybedTop + availableHeight * 0.42f
            oneHandedExpandRect.set(cx - btnSize * 0.5f, midY - btnSize - 6f * density, cx + btnSize * 0.5f, midY - 6f * density)
            oneHandedFlipRect.set(cx - btnSize * 0.5f, midY + 6f * density, cx + btnSize * 0.5f, midY + btnSize + 6f * density)
        } else {
            oneHandedExpandRect.setEmpty()
            oneHandedFlipRect.setEmpty()
        }

        rows.forEachIndexed { rowIndex, row ->
            val rowTop = keybedTop + rowIndex * (rowHeight + rowGap)
            val totalUnits = row.keys.sumOf { it.weight.toDouble() }.toFloat() + row.horizontalInsetUnits * 2f
            val unitWidth = keybedWidth / totalUnits
            var cursorX = startX + row.horizontalInsetUnits * unitWidth

            for (key in row.keys) {
                val rawWidth = key.weight * unitWidth
                val rect = RectF(
                    cursorX + keyGapX * 0.5f,
                    rowTop,
                    cursorX + rawWidth - keyGapX * 0.5f,
                    rowTop + rowHeight,
                )
                keyBoundsList.add(KeyBounds(key = key, rect = rect))
                cursorX += rawWidth
            }
        }
    }

    private fun rebuildCandidateStripBounds() {
        candidateChips.clear()
        val w = width.toFloat()
        if (w <= 0f) return
    }

    private fun syncAmbientAnimator() {
        if (isEInk || settings.rgbTheme.isStatic) {
            ambientAnimator?.cancel()
            ambientAnimator = null
            lastAmbientFrameMs = 0L
            return
        }

        val existing = ambientAnimator
        if (existing != null && existing.isRunning) {
            return
        }

        lastAmbientFrameMs = SystemClock.uptimeMillis()
        ambientAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 4400L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            interpolator = LinearInterpolator()
            addUpdateListener {
                val nowMs = SystemClock.uptimeMillis()
                val prevMs = if (lastAmbientFrameMs == 0L) nowMs else lastAmbientFrameMs
                val dtSec = ((nowMs - prevMs).coerceIn(0L, 64L)) / 1000f
                lastAmbientFrameMs = nowMs

                val wpmMul = wpmTracker.speedMultiplier(
                    nowMs = nowMs,
                    enabled = settings.wpmReactivityEnabled,
                    reactivityScale = settings.wpmReactivityScale,
                )
                val cyclesPerSec = (settings.animationSpeedScale * wpmMul) / 4.4f
                ambientPhase = (ambientPhase + dtSec * cyclesPerSec) % 1f
                postInvalidateOnAnimation()
            }
            start()
        }
    }

    private fun triggerSweepWave(direction: Int) {
        if (isEInk) return
        sweepAnimator?.cancel()
        sweepDirection = if (direction >= 0) 1 else -1
        sweepProgress = 0f
        sweepAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = (440L / settings.animationSpeedScale).toLong().coerceIn(200L, 900L)
            interpolator = DecelerateInterpolator(1.2f)
            addUpdateListener { anim ->
                sweepProgress = anim.animatedValue as Float
                postInvalidateOnAnimation()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    sweepProgress = -1f
                    postInvalidateOnAnimation()
                }
            })
            start()
        }
    }

    private fun cancelAllAnimations() {
        ambientAnimator?.cancel()
        ambientAnimator = null
        lastAmbientFrameMs = 0L
        sweepAnimator?.cancel()
        sweepAnimator = null
        activeRipples.forEach { it.animator?.cancel() }
        activeRipples.clear()
        eInkFlashes.clear()
    }

    private fun spawnEInkFlash(keyId: String) {
        if (!isEInk) return
        val nowMs = SystemClock.uptimeMillis()
        eInkFlashes.removeAll { it.keyId == keyId || (nowMs - it.startTimeMs) >= EINK_FLASH_DURATION_MS }
        eInkFlashes.add(EInkFlash(keyId = keyId, startTimeMs = nowMs))
        postInvalidateOnAnimation()
    }

    private fun spawnRipple(x: Float, y: Float, intensity: Float = 1f) {
        if (isEInk || !settings.rgbRippleEnabled) return
        while (activeRipples.size >= 14) {
            val oldest = activeRipples.firstOrNull() ?: break
            oldest.animator?.cancel()
            activeRipples.remove(oldest)
        }

        val palette = settings.rgbTheme.palette
        val c1 = palette[colorCycleIndex % palette.size]
        val c2 = palette[(colorCycleIndex + 1) % palette.size]
        val c3 = palette[(colorCycleIndex + 2) % palette.size]
        colorCycleIndex = (colorCycleIndex + 1) % palette.size

        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(c1, hsl)

        val nowMs = SystemClock.uptimeMillis()
        val wpmMul = wpmTracker.speedMultiplier(
            nowMs = nowMs,
            enabled = settings.wpmReactivityEnabled,
            reactivityScale = settings.wpmReactivityScale,
        )
        val reactivityBoost = if (settings.wpmReactivityEnabled) {
            1f + (wpmMul - 1f) * 0.25f
        } else {
            1f
        }
        val baseRadius = max(width, height) * 0.46f
        val maxRadius = baseRadius * settings.glowRadiusScale * intensity * reactivityBoost
        val durationMs = (RIPPLE_FADE_MS / (settings.animationSpeedScale * (0.85f + 0.15f * wpmMul)))
            .toLong()
            .coerceIn(200L, 900L)

        val ripple = RgbRipple(
            id = rippleIdGen.incrementAndGet(),
            centerX = x,
            centerY = y,
            startTimeMs = nowMs,
            hue = hsl[0],
            primaryColor = c1,
            secondaryColor = c2,
            tertiaryColor = c3,
            maxRadius = maxRadius,
        )

        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator(1.35f)
            addUpdateListener { anim ->
                val p = anim.animatedValue as Float
                ripple.progress = p
                ripple.alpha = ((1f - p) * (1f - p * 0.22f)).coerceIn(0f, 1f)
                postInvalidateOnAnimation()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    activeRipples.remove(ripple)
                    postInvalidateOnAnimation()
                }

                override fun onAnimationCancel(animation: Animator) {
                    activeRipples.remove(ripple)
                }
            })
        }
        ripple.animator = animator
        activeRipples.add(ripple)
        animator.start()
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        chassisPaint.color = if (isEInk) EINK_CHASSIS else 0xFF06070A.toInt()
        canvas.drawRect(0f, 0f, w, h, chassisPaint)

        if (!isEInk) {
            drawAmbientUnderGlow(canvas, w, h)
            drawActiveRipples(canvas)
            drawSweepWave(canvas, w, h)
        }
        drawUtilityToolbarAndSuggestions(canvas, w)
        drawKeys(canvas, w)
        drawOneHandedControls(canvas)

        if (isInlinePreview) {
            if (altSelectorKey != null) {
                drawInlineAltSelector(canvas, w)
            } else if (settings.showKeyPopups) {
                drawInlinePopup(canvas, w)
            }
        }
    }

    private fun drawAmbientUnderGlow(canvas: Canvas, w: Float, h: Float) {
        val palette = settings.rgbTheme.palette
        if (settings.rgbTheme.isStatic) {
            ambientBgPaint.shader = LinearGradient(
                0f, candidateStripHeightPx, w, h,
                intArrayOf(
                    ColorUtils.setAlphaComponent(palette[0], 34),
                    ColorUtils.setAlphaComponent(palette[1], 24),
                    ColorUtils.setAlphaComponent(palette[2], 34),
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, candidateStripHeightPx, w, h, ambientBgPaint)
            return
        }

        val shift = ambientPhase * w * 1.25f
        val pulse = 0.72f + 0.28f * sin(ambientPhase * 2f * Math.PI).toFloat()
        ambientBgPaint.shader = LinearGradient(
            shift - w,
            candidateStripHeightPx,
            shift + w * 0.45f,
            h,
            intArrayOf(
                ColorUtils.setAlphaComponent(palette[0], (48 * pulse).toInt()),
                ColorUtils.setAlphaComponent(palette[1], (42 * pulse).toInt()),
                ColorUtils.setAlphaComponent(palette[2], (48 * pulse).toInt()),
                ColorUtils.setAlphaComponent(palette[0], (48 * pulse).toInt()),
            ),
            null,
            Shader.TileMode.REPEAT,
        )
        canvas.drawRect(0f, candidateStripHeightPx, w, h, ambientBgPaint)
    }

    private fun drawActiveRipples(canvas: Canvas) {
        for (ripple in activeRipples) {
            val radius = max(14f * density, ripple.maxRadius * ripple.progress)
            val a = ripple.alpha
            if (a <= 0.01f) continue

            ripplePaint.shader = RadialGradient(
                ripple.centerX,
                ripple.centerY,
                radius,
                intArrayOf(
                    ColorUtils.setAlphaComponent(ripple.primaryColor, (220 * a).toInt().coerceIn(0, 255)),
                    ColorUtils.setAlphaComponent(ripple.secondaryColor, (150 * a).toInt().coerceIn(0, 255)),
                    ColorUtils.setAlphaComponent(ripple.tertiaryColor, (74 * a).toInt().coerceIn(0, 255)),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.38f, 0.74f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(ripple.centerX, ripple.centerY, radius, ripplePaint)
        }
    }

    private fun drawSweepWave(canvas: Canvas, w: Float, h: Float) {
        val p = sweepProgress
        if (p < 0f || p > 1f) return
        val beamW = w * 0.36f
        val centerX = if (sweepDirection >= 0) {
            -beamW * 0.5f + p * (w + beamW)
        } else {
            w + beamW * 0.5f - p * (w + beamW)
        }
        val palette = settings.rgbTheme.palette
        val alpha = (210 * sin(p * Math.PI).toFloat().coerceIn(0f, 1f)).toInt()
        sweepPaint.shader = LinearGradient(
            centerX - beamW * 0.5f,
            0f,
            centerX + beamW * 0.5f,
            0f,
            intArrayOf(
                Color.TRANSPARENT,
                ColorUtils.setAlphaComponent(palette[0], alpha),
                ColorUtils.setAlphaComponent(palette[2 % palette.size], alpha),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.35f, 0.65f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, candidateStripHeightPx, w, h, sweepPaint)
    }

    private fun drawUtilityToolbarAndSuggestions(canvas: Canvas, w: Float) {
        stripActions.clear()
        candidateChips.clear()
        stripBgPaint.color = if (isEInk) EINK_KEYCAP else 0xFF0B0D12.toInt()
        canvas.drawRect(0f, 0f, w, candidateStripHeightPx, stripBgPaint)

        val palette = settings.rgbTheme.palette
        if (isEInk) {
            // Crisp 1.5dp ink-black top & bottom borders on matte warm paper bar (zero glow)
            topBarPaint.shader = null
            topBarPaint.color = EINK_INK
            val lineH = 1.5f * density
            canvas.drawRect(0f, 0f, w, lineH, topBarPaint)
            canvas.drawRect(0f, candidateStripHeightPx - lineH, w, candidateStripHeightPx, topBarPaint)
        } else {
            // Subtle top hairline border with soft RGB crest
            topBarPaint.shader = null
            topBarPaint.color = 0xFF1F2536.toInt()
            canvas.drawRect(0f, 0f, w, 1.2f * density, topBarPaint)
            val barH = 1.6f * density
            topBarPaint.shader = if (settings.rgbTheme.isStatic) {
                LinearGradient(0f, 0f, w, 0f, palette, null, Shader.TileMode.CLAMP)
            } else {
                val shift = ambientPhase * w
                LinearGradient(
                    shift, 0f, shift + w, 0f,
                    intArrayOf(
                        ColorUtils.setAlphaComponent(palette[0], 170),
                        ColorUtils.setAlphaComponent(palette[1], 170),
                        ColorUtils.setAlphaComponent(palette[2 % palette.size], 170),
                        ColorUtils.setAlphaComponent(palette[0], 170),
                    ),
                    null,
                    Shader.TileMode.REPEAT,
                )
            }
            canvas.drawRect(0f, 0f, w, barH, topBarPaint)
            topBarPaint.shader = null
            topBarPaint.color = 0xFF171C28.toInt()
            canvas.drawRect(0f, candidateStripHeightPx - 1f * density, w, candidateStripHeightPx, topBarPaint)
        }

        val accent = if (isEInk) EINK_AMBER else palette[0]
        val iconTint = if (isEInk) EINK_INK else 0xFFD0D9F2.toInt()
        val cy = candidateStripHeightPx * 0.5f
        val btnSize = 31f * density
        val top = cy - btnSize * 0.5f
        val bottom = cy + btnSize * 0.5f

        val nowMs = SystemClock.uptimeMillis()
        val liveWpm = wpmTracker.currentWpm(nowMs)
        val showSuggestions = candidatePills.isNotEmpty() && !forceShowToolbar
        if (showSuggestions) {
            // Left button toggles to Utility Toolbar
            val toolsRect = RectF(outerPadX + 2f * density, top, outerPadX + 34f * density, bottom)
            drawToolbarIconButton(canvas, toolsRect, accent, highlighted = false) { r ->
                drawGridIcon(canvas, r, iconTint)
            }
            stripActions.add(StripAction("tools_toggle", toolsRect) {
                forceShowToolbar = true
                invalidate()
            })

            // Right-pinned quick toggle button to switch between RGB Mode and E-Ink Mode on the fly
            val eInkRect = RectF(w - outerPadX - btnSize, top, w - outerPadX, bottom)
            drawToolbarIconButton(canvas, eInkRect, accent, isEInk) { r ->
                drawEInkToggleIcon(canvas, r, if (isEInk) EINK_KEYCAP else iconTint, isEInk)
            }
            stripActions.add(StripAction("eink_toggle", eInkRect) { toggleDisplayMode() })

            var maxRight = eInkRect.left - 6f * density
            if (liveWpm > 0) {
                val wpmW = 44f * density
                val wpmRect = RectF(eInkRect.left - 4f * density - wpmW, top, eInkRect.left - 4f * density, bottom)
                drawWpmBadge(canvas, wpmRect, liveWpm, accent)
                maxRight = wpmRect.left - 6f * density
            }

            stripViewportLeft = toolsRect.right + 6f * density
            stripViewportRight = max(stripViewportLeft + 24f * density, maxRight)
            val viewportWidth = stripViewportRight - stripViewportLeft

            // Measure horizontal scrollable pills
            val chipGap = 6f * density
            val pillWidths = FloatArray(candidatePills.size)
            var totalContentWidth = 0f
            candidatePills.forEachIndexed { idx, pill ->
                chipTextPaint.isFakeBoldText = pill.isPrimary
                chipTextPaint.typeface = if (pill.isRawBuffer) monoTypeface else keyTypeface
                chipTextPaint.textSize = if (pill.isRawBuffer) 12.2f * density else 13.5f * density
                val measured = chipTextPaint.measureText(pill.text)
                val chipW = (measured + 20f * density).coerceAtLeast(42f * density)
                pillWidths[idx] = chipW
                totalContentWidth += chipW + if (idx < candidatePills.lastIndex) chipGap else 0f
            }

            maxCandidateScrollX = max(0f, totalContentWidth - viewportWidth)
            candidateScrollX = candidateScrollX.coerceIn(0f, maxCandidateScrollX)

            canvas.save()
            canvas.clipRect(stripViewportLeft, 0f, stripViewportRight, candidateStripHeightPx)

            var cursorX = stripViewportLeft - candidateScrollX
            candidatePills.forEachIndexed { idx, pill ->
                val chipW = pillWidths[idx]
                val rect = RectF(cursorX, top, cursorX + chipW, bottom)
                if (rect.right >= stripViewportLeft && rect.left <= stripViewportRight) {
                    if (isEInk) {
                        chipBgPaint.color = when {
                            pill.isPrimary -> EINK_INK
                            pill.isRawBuffer -> EINK_MODIFIER_CAP
                            else -> EINK_KEYCAP
                        }
                        canvas.drawRoundRect(rect, 8f * density, 8f * density, chipBgPaint)
                        chipBorderPaint.strokeWidth = 1.5f * density
                        chipBorderPaint.color = if (pill.isRawBuffer) EINK_HINT_INK else EINK_INK
                        canvas.drawRoundRect(rect, 8f * density, 8f * density, chipBorderPaint)
                        chipTextPaint.color = when {
                            pill.isPrimary -> EINK_KEYCAP
                            pill.isRawBuffer -> EINK_HINT_INK
                            else -> EINK_INK
                        }
                    } else {
                        if (pill.isPrimary) {
                            inlinePopupGlowPaint.color = ColorUtils.setAlphaComponent(SOLAR_ORANGE_COLOR, 72)
                            inlinePopupGlowPaint.strokeWidth = 3.2f * density
                            canvas.drawRoundRect(rect, 8f * density, 8f * density, inlinePopupGlowPaint)
                        }
                        chipBgPaint.color = when {
                            pill.isPrimary -> 0xFF1C1614.toInt()
                            pill.isRawBuffer -> 0xFF10131B.toInt()
                            else -> 0xFF151922.toInt()
                        }
                        canvas.drawRoundRect(rect, 8f * density, 8f * density, chipBgPaint)
                        chipBorderPaint.strokeWidth = if (pill.isPrimary) 1.3f * density else 1.0f * density
                        chipBorderPaint.color = when {
                            pill.isPrimary -> SOLAR_ORANGE_COLOR
                            pill.isRawBuffer -> 0xFF283044.toInt()
                            else -> 0xFF23293B.toInt()
                        }
                        canvas.drawRoundRect(rect, 8f * density, 8f * density, chipBorderPaint)
                        chipTextPaint.color = when {
                            pill.isPrimary -> 0xFFF8FAFC.toInt()
                            pill.isRawBuffer -> 0xFF9CA3B8.toInt()
                            else -> 0xFFF8FAFC.toInt()
                        }
                    }

                    chipTextPaint.isFakeBoldText = pill.isPrimary
                    chipTextPaint.typeface = if (pill.isRawBuffer) monoTypeface else keyTypeface
                    chipTextPaint.textSize = if (pill.isRawBuffer) 12.2f * density else 13.5f * density
                    val ty = rect.centerY() - (chipTextPaint.descent() + chipTextPaint.ascent()) * 0.5f
                    canvas.drawText(pill.text, rect.centerX(), ty, chipTextPaint)

                    val hitRect = RectF(
                        max(rect.left, stripViewportLeft),
                        rect.top,
                        min(rect.right, stripViewportRight),
                        rect.bottom,
                    )
                    candidateChips.add(CandidateChipBounds(pill = pill, rect = hitRect))
                }
                cursorX += chipW + chipGap
            }
            canvas.restore()
            chipTextPaint.typeface = keyTypeface
            chipTextPaint.textSize = 13.5f * density
            return
        }

        // Utility Toolbar Mode: Layout pill + subtle live WPM badge + 7 quick-access utility icons
        maxCandidateScrollX = 0f
        stripViewportLeft = 0f
        stripViewportRight = 0f
        val pillW = 50f * density
        val pillRect = RectF(outerPadX + 2f * density, top, outerPadX + 2f * density + pillW, bottom)
        chipBgPaint.color = if (isEInk) EINK_KEYCAP else 0xFF141824.toInt()
        canvas.drawRoundRect(pillRect, 8f * density, 8f * density, chipBgPaint)
        chipBorderPaint.strokeWidth = if (isEInk) 1.5f * density else 1.1f * density
        chipBorderPaint.color = if (isEInk) EINK_INK else ColorUtils.setAlphaComponent(accent, 145)
        canvas.drawRoundRect(pillRect, 8f * density, 8f * density, chipBorderPaint)
        stripStatusPaint.color = if (isEInk) EINK_INK else accent
        val pillY = pillRect.centerY() - (stripStatusPaint.descent() + stripStatusPaint.ascent()) * 0.5f
        canvas.drawText(languageMode.shortBadge, pillRect.centerX(), pillY, stripStatusPaint)
        stripActions.add(StripAction("lang_pill", pillRect) {
            if (candidatePills.isNotEmpty()) {
                forceShowToolbar = false
                invalidate()
            } else {
                performLanguageSwitch(1, null)
            }
        })

        // Subtle live WPM readout pill
        val wpmW = 48f * density
        val wpmRect = RectF(pillRect.right + 4f * density, top, pillRect.right + 4f * density + wpmW, bottom)
        drawWpmBadge(canvas, wpmRect, liveWpm, accent)

        // 7 utility buttons evenly spaced across remaining toolbar width
        val iconsStartX = wpmRect.right + 5f * density
        val iconsEndX = w - outerPadX - 2f * density
        val slotCount = 7
        val slotW = (iconsEndX - iconsStartX) / slotCount

        fun slotRect(index: Int): RectF {
            val cx = iconsStartX + slotW * (index + 0.5f)
            val half = min(btnSize, slotW - 2.5f * density) * 0.5f
            return RectF(cx - half, top, cx + half, bottom)
        }

        val rEmoji = slotRect(0)
        drawToolbarIconButton(canvas, rEmoji, accent, false) { r -> drawEmojiIcon(canvas, r, iconTint) }
        stripActions.add(StripAction("emoji", rEmoji) { listener?.onOpenUtilityPanel(UtilityPanelMode.EMOJI) })

        val rClip = slotRect(1)
        drawToolbarIconButton(canvas, rClip, accent, false) { r -> drawClipboardIcon(canvas, r, iconTint) }
        stripActions.add(StripAction("clipboard", rClip) { listener?.onOpenUtilityPanel(UtilityPanelMode.CLIPBOARD) })

        val rCursor = slotRect(2)
        drawToolbarIconButton(canvas, rCursor, accent, false) { r -> drawCursorIcon(canvas, r, iconTint) }
        stripActions.add(StripAction("cursor", rCursor) { listener?.onOpenUtilityPanel(UtilityPanelMode.CURSOR) })

        val rOneHand = slotRect(3)
        val oneHandActive = settings.oneHandedMode != OneHandedMode.OFF
        drawToolbarIconButton(canvas, rOneHand, accent, oneHandActive) { r ->
            drawOneHandedIcon(
                canvas,
                r,
                when {
                    isEInk && oneHandActive -> EINK_KEYCAP
                    isEInk -> EINK_INK
                    oneHandActive -> accent
                    else -> iconTint
                },
            )
        }
        stripActions.add(StripAction("one_handed", rOneHand) {
            val next = settings.oneHandedMode.next()
            KeyboardPrefs.saveOneHandedMode(context, next)
            listener?.onToggleOneHandedMode(next)
        })

        val rEInk = slotRect(4)
        drawToolbarIconButton(canvas, rEInk, accent, isEInk) { r ->
            drawEInkToggleIcon(canvas, r, if (isEInk) EINK_KEYCAP else iconTint, isEInk)
        }
        stripActions.add(StripAction("eink_toggle", rEInk) { toggleDisplayMode() })

        val rGlobe = slotRect(5)
        drawToolbarIconButton(canvas, rGlobe, accent, false) { r -> drawGlobeIcon(canvas, r, iconTint) }
        stripActions.add(StripAction("next_ime", rGlobe) { listener?.onSwitchToNextSystemIme() })

        val rGear = slotRect(6)
        drawToolbarIconButton(canvas, rGear, accent, false) { r -> drawGearIcon(canvas, r, iconTint) }
        stripActions.add(StripAction("settings", rGear) { listener?.onOpenSettings() })
    }

    private fun drawWpmBadge(canvas: Canvas, rect: RectF, wpm: Int, accent: Int) {
        val active = wpm > 0
        if (isEInk) {
            chipBgPaint.color = if (active) EINK_INK else EINK_KEYCAP
            canvas.drawRoundRect(rect, 8f * density, 8f * density, chipBgPaint)
            chipBorderPaint.strokeWidth = 1.3f * density
            chipBorderPaint.color = EINK_INK
            canvas.drawRoundRect(rect, 8f * density, 8f * density, chipBorderPaint)
            stripStatusPaint.color = if (active) EINK_KEYCAP else EINK_HINT_INK
        } else {
            chipBgPaint.color = if (active) ColorUtils.setAlphaComponent(accent, 24) else 0xFF10131C.toInt()
            canvas.drawRoundRect(rect, 8f * density, 8f * density, chipBgPaint)
            chipBorderPaint.strokeWidth = 1f * density
            chipBorderPaint.color = if (active) ColorUtils.setAlphaComponent(accent, 140) else 0xFF23293D.toInt()
            canvas.drawRoundRect(rect, 8f * density, 8f * density, chipBorderPaint)
            stripStatusPaint.color = if (active) Color.WHITE else 0xFF7B85A3.toInt()
        }
        val prevSize = stripStatusPaint.textSize
        stripStatusPaint.textSize = 9.5f * density
        val ty = rect.centerY() - (stripStatusPaint.descent() + stripStatusPaint.ascent()) * 0.5f
        canvas.drawText("$wpm WPM", rect.centerX(), ty, stripStatusPaint)
        stripStatusPaint.textSize = prevSize
    }

    private fun toggleDisplayMode() {
        val next = settings.displayMode.toggle()
        KeyboardPrefs.saveDisplayMode(context, next)
        settings = settings.copy(displayMode = next)
        if (next == DisplayMode.E_INK_PAPER) {
            activeRipples.forEach { it.animator?.cancel() }
            activeRipples.clear()
        }
        syncAmbientAnimator()
        listener?.onDisplayModeChanged(next)
        invalidate()
    }

    private fun drawToolbarIconButton(
        canvas: Canvas,
        rect: RectF,
        accent: Int,
        highlighted: Boolean,
        drawIcon: (RectF) -> Unit,
    ) {
        if (isEInk) {
            chipBgPaint.color = if (highlighted) EINK_INK else EINK_KEYCAP
            canvas.drawRoundRect(rect, 8f * density, 8f * density, chipBgPaint)
            chipBorderPaint.strokeWidth = 1.4f * density
            chipBorderPaint.color = EINK_INK
            canvas.drawRoundRect(rect, 8f * density, 8f * density, chipBorderPaint)
        } else {
            chipBgPaint.color = if (highlighted) ColorUtils.setAlphaComponent(accent, 38) else 0xFF131722.toInt()
            canvas.drawRoundRect(rect, 8f * density, 8f * density, chipBgPaint)
            chipBorderPaint.strokeWidth = 1.1f * density
            chipBorderPaint.color = if (highlighted) accent else 0xFF23293D.toInt()
            canvas.drawRoundRect(rect, 8f * density, 8f * density, chipBorderPaint)
        }
        drawIcon(rect)
    }

    private fun drawEInkToggleIcon(canvas: Canvas, rect: RectF, color: Int, activeEInk: Boolean) {
        stripIconPaint.color = color
        val cx = rect.centerX()
        val cy = rect.centerY()
        if (activeEInk) {
            // Half-filled contrast / E-Ink page emblem
            val r = 6.2f * density
            canvas.drawCircle(cx, cy, r, stripIconPaint)
            tempRect.set(cx - r, cy - r, cx + r, cy + r)
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = EINK_AMBER }
            canvas.drawArc(tempRect, -90f, 180f, true, fillPaint)
        } else {
            // Sun / Paper Day Mode toggle icon
            val coreR = 3.2f * density
            canvas.drawCircle(cx, cy, coreR, stripIconPaint)
            val innerR = 5.2f * density
            val outerR = 7.1f * density
            for (i in 0 until 8) {
                val angle = i * (Math.PI / 4.0)
                val x1 = cx + (cos(angle) * innerR).toFloat()
                val y1 = cy + (sin(angle) * innerR).toFloat()
                val x2 = cx + (cos(angle) * outerR).toFloat()
                val y2 = cy + (sin(angle) * outerR).toFloat()
                canvas.drawLine(x1, y1, x2, y2, stripIconPaint)
            }
        }
    }

    private fun drawEmojiIcon(canvas: Canvas, rect: RectF, color: Int) {
        stripIconPaint.color = color
        val cx = rect.centerX()
        val cy = rect.centerY()
        val r = 7.5f * density
        canvas.drawCircle(cx, cy, r, stripIconPaint)
        canvas.drawPoint(cx - 2.6f * density, cy - 1.8f * density, stripIconPaint)
        canvas.drawPoint(cx + 2.6f * density, cy - 1.8f * density, stripIconPaint)
        tempRect.set(cx - 3.6f * density, cy - 1.5f * density, cx + 3.6f * density, cy + 4.2f * density)
        canvas.drawArc(tempRect, 15f, 150f, false, stripIconPaint)
    }

    private fun drawClipboardIcon(canvas: Canvas, rect: RectF, color: Int) {
        stripIconPaint.color = color
        val cx = rect.centerX()
        val cy = rect.centerY()
        tempRect.set(cx - 5.5f * density, cy - 6.5f * density, cx + 5.5f * density, cy + 7.5f * density)
        canvas.drawRoundRect(tempRect, 2f * density, 2f * density, stripIconPaint)
        tempRect.set(cx - 2.8f * density, cy - 8f * density, cx + 2.8f * density, cy - 5f * density)
        canvas.drawRoundRect(tempRect, 1.2f * density, 1.2f * density, stripIconPaint)
        canvas.drawLine(cx - 2.8f * density, cy - 0.5f * density, cx + 2.8f * density, cy - 0.5f * density, stripIconPaint)
        canvas.drawLine(cx - 2.8f * density, cy + 3.2f * density, cx + 2.8f * density, cy + 3.2f * density, stripIconPaint)
    }

    private fun drawCursorIcon(canvas: Canvas, rect: RectF, color: Int) {
        stripIconPaint.color = color
        val cx = rect.centerX()
        val cy = rect.centerY()
        val arm = 6.8f * density
        canvas.drawLine(cx - arm, cy, cx + arm, cy, stripIconPaint)
        canvas.drawLine(cx, cy - arm, cx, cy + arm, stripIconPaint)
        val tip = 2.4f * density
        canvas.drawLine(cx - arm, cy, cx - arm + tip, cy - tip, stripIconPaint)
        canvas.drawLine(cx - arm, cy, cx - arm + tip, cy + tip, stripIconPaint)
        canvas.drawLine(cx + arm, cy, cx + arm - tip, cy - tip, stripIconPaint)
        canvas.drawLine(cx + arm, cy, cx + arm - tip, cy + tip, stripIconPaint)
    }

    private fun drawOneHandedIcon(canvas: Canvas, rect: RectF, color: Int) {
        stripIconPaint.color = color
        val cx = rect.centerX()
        val cy = rect.centerY()
        tempRect.set(cx - 5.5f * density, cy - 7f * density, cx + 5.5f * density, cy + 7f * density)
        canvas.drawRoundRect(tempRect, 2f * density, 2f * density, stripIconPaint)
        tempRect.set(cx - 1f * density, cy - 2f * density, cx + 4f * density, cy + 5f * density)
        canvas.drawRoundRect(tempRect, 1f * density, 1f * density, stripIconPaint)
    }

    private fun drawGlobeIcon(canvas: Canvas, rect: RectF, color: Int) {
        stripIconPaint.color = color
        val cx = rect.centerX()
        val cy = rect.centerY()
        val r = 7.2f * density
        canvas.drawCircle(cx, cy, r, stripIconPaint)
        canvas.drawLine(cx - r, cy, cx + r, cy, stripIconPaint)
        tempRect.set(cx - r * 0.48f, cy - r, cx + r * 0.48f, cy + r)
        canvas.drawOval(tempRect, stripIconPaint)
    }

    private fun drawGearIcon(canvas: Canvas, rect: RectF, color: Int) {
        stripIconPaint.color = color
        val cx = rect.centerX()
        val cy = rect.centerY()
        canvas.drawCircle(cx, cy, 3.2f * density, stripIconPaint)
        val innerR = 5.2f * density
        val outerR = 7.4f * density
        for (i in 0 until 6) {
            val angle = i * (Math.PI / 3.0)
            val x1 = cx + (cos(angle) * innerR).toFloat()
            val y1 = cy + (sin(angle) * innerR).toFloat()
            val x2 = cx + (cos(angle) * outerR).toFloat()
            val y2 = cy + (sin(angle) * outerR).toFloat()
            canvas.drawLine(x1, y1, x2, y2, stripIconPaint)
        }
    }

    private fun drawGridIcon(canvas: Canvas, rect: RectF, color: Int) {
        stripIconPaint.color = color
        val cx = rect.centerX()
        val cy = rect.centerY()
        val s = 2.6f * density
        val off = 3.2f * density
        canvas.drawCircle(cx - off, cy - off, s * 0.5f, stripIconPaint)
        canvas.drawCircle(cx + off, cy - off, s * 0.5f, stripIconPaint)
        canvas.drawCircle(cx - off, cy + off, s * 0.5f, stripIconPaint)
        canvas.drawCircle(cx + off, cy + off, s * 0.5f, stripIconPaint)
    }

    private fun drawOneHandedControls(canvas: Canvas) {
        if (settings.oneHandedMode == OneHandedMode.OFF || oneHandedExpandRect.isEmpty) return
        if (isEInk) {
            chipBgPaint.color = EINK_KEYCAP
            chipBorderPaint.strokeWidth = 1.5f * density
            chipBorderPaint.color = EINK_INK
            keyTextPaint.color = EINK_INK
        } else {
            val accent = settings.rgbTheme.palette[0]
            chipBgPaint.color = 0xFF12151E.toInt()
            chipBorderPaint.strokeWidth = 1.1f * density
            chipBorderPaint.color = ColorUtils.setAlphaComponent(accent, 140)
            keyTextPaint.color = accent
        }
        keyTextPaint.textSize = 16f * density

        canvas.drawRoundRect(oneHandedExpandRect, 9f * density, 9f * density, chipBgPaint)
        canvas.drawRoundRect(oneHandedExpandRect, 9f * density, 9f * density, chipBorderPaint)
        val ty1 = oneHandedExpandRect.centerY() - (keyTextPaint.descent() + keyTextPaint.ascent()) * 0.5f
        canvas.drawText("⤢", oneHandedExpandRect.centerX(), ty1, keyTextPaint)

        canvas.drawRoundRect(oneHandedFlipRect, 9f * density, 9f * density, chipBgPaint)
        canvas.drawRoundRect(oneHandedFlipRect, 9f * density, 9f * density, chipBorderPaint)
        val ty2 = oneHandedFlipRect.centerY() - (keyTextPaint.descent() + keyTextPaint.ascent()) * 0.5f
        canvas.drawText("⇄", oneHandedFlipRect.centerX(), ty2, keyTextPaint)
    }

    private fun drawKeys(canvas: Canvas, viewWidth: Float) {
        val isShifted = shiftState != ShiftState.OFF && currentLayer == KeyboardLayer.PRIMARY
        if (isEInk) {
            drawEInkKeys(canvas, isShifted)
            return
        }

        val sweepBeamCenterX = if (sweepProgress in 0f..1f) {
            val beamW = viewWidth * 0.36f
            if (sweepDirection >= 0) -beamW * 0.5f + sweepProgress * (viewWidth + beamW)
            else viewWidth + beamW * 0.5f - sweepProgress * (viewWidth + beamW)
        } else -10000f

        for (kb in keyBoundsList) {
            val key = kb.key
            val isPressed = pressedKeyIds.contains(key.id)
            val pressOffset = if (isPressed) pressDepthPx else 0f

            val ambientColor = ambientColorAt(kb.centerX, kb.centerY, viewWidth)
            val secondaryAmbient = ambientColorAt(kb.centerX + 42f * density, kb.centerY + 18f * density, viewWidth)
            var reactiveColor = ambientColor
            var reactiveBoost = 0f

            for (ripple in activeRipples) {
                val dist = hypot(kb.centerX - ripple.centerX, kb.centerY - ripple.centerY)
                val waveFront = ripple.maxRadius * ripple.progress
                val bandWidth = max(44f * density, ripple.maxRadius * 0.34f)
                val distToWave = abs(dist - waveFront)
                val innerFade = (1f - (dist / max(1f, ripple.maxRadius))).coerceIn(0f, 1f)
                val ringFactor = (1f - (distToWave / bandWidth)).coerceIn(0f, 1f)
                val influence = max(ringFactor, innerFade * 0.55f) * ripple.alpha
                if (influence > 0.02f) {
                    val waveColor = if (ringFactor > 0.5f) ripple.secondaryColor else ripple.primaryColor
                    reactiveColor = ColorUtils.blendARGB(reactiveColor, waveColor, (influence * 0.85f).coerceIn(0f, 1f))
                    reactiveBoost = max(reactiveBoost, influence)
                }
            }

            if (sweepProgress in 0f..1f) {
                val distToSweep = abs(kb.centerX - sweepBeamCenterX)
                val sweepInfluence = (1f - distToSweep / (viewWidth * 0.22f)).coerceIn(0f, 1f)
                if (sweepInfluence > 0.02f) {
                    reactiveBoost = max(reactiveBoost, sweepInfluence)
                    reactiveColor = ColorUtils.blendARGB(reactiveColor, settings.rgbTheme.palette[0], sweepInfluence * 0.8f)
                }
            }

            if (isPressed) reactiveBoost = 1f

            // Floating RGB Underglow (Backlight Bleed underneath keycap gaps)
            val glowSpreadX = if (isPressed) 8.5f * density else (4.0f + 4.2f * reactiveBoost) * density
            val glowSpreadY = if (isPressed) 7.5f * density else (3.5f + 3.8f * reactiveBoost) * density
            tempGlowRect.set(
                kb.rect.left - glowSpreadX,
                kb.rect.top - glowSpreadY * 0.65f,
                kb.rect.right + glowSpreadX,
                kb.rect.bottom + glowSpreadY,
            )
            val glowRadius = max(kb.rect.width() * 0.62f, kb.rect.height() * 0.78f) + glowSpreadX
            val coreGlowAlpha = (if (isPressed) 220 else (68 + 135 * reactiveBoost).toInt()).coerceIn(0, 235)
            val midGlowAlpha = (if (isPressed) 140 else (34 + 92 * reactiveBoost).toInt()).coerceIn(0, 170)
            keyUnderglowPaint.shader = RadialGradient(
                kb.centerX,
                kb.centerY + 1.5f * density,
                glowRadius,
                intArrayOf(
                    ColorUtils.setAlphaComponent(reactiveColor, coreGlowAlpha),
                    ColorUtils.setAlphaComponent(ColorUtils.blendARGB(reactiveColor, secondaryAmbient, 0.45f), midGlowAlpha),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRoundRect(tempGlowRect, keyCornerRadius + glowSpreadX * 0.5f, keyCornerRadius + glowSpreadY * 0.5f, keyUnderglowPaint)

            // Recessed plate drop shadow beneath floating keycap
            tempShadowRect.set(
                kb.rect.left + 0.6f * density,
                kb.rect.top + 3.0f * density,
                kb.rect.right + 0.6f * density,
                kb.rect.bottom + 2.2f * density,
            )
            canvas.drawRoundRect(tempShadowRect, keyCornerRadius, keyCornerRadius, keyDropShadowPaint)

            // Layer 1: 3D Bottom Skirt / Physical Depth (#0A0C10) + glowing under-lip
            tempSkirtRect.set(
                kb.rect.left,
                kb.rect.top + 2.2f * density,
                kb.rect.right,
                kb.rect.bottom,
            )
            keyUnderLipGlowPaint.color = ColorUtils.setAlphaComponent(
                reactiveColor,
                (if (isPressed) 205 else (52 + 128 * reactiveBoost).toInt()).coerceIn(0, 220),
            )
            canvas.drawRoundRect(tempSkirtRect, keyCornerRadius, keyCornerRadius, keyUnderLipGlowPaint)
            canvas.drawRoundRect(tempSkirtRect, keyCornerRadius, keyCornerRadius, keySkirtPaint)
            canvas.drawRoundRect(tempSkirtRect, keyCornerRadius, keyCornerRadius, keySkirtWallHighlightPaint)

            // Layer 2: Raised Sculpted Top Cap (#1D212E -> #131620) with physical depression
            tempRect.set(
                kb.rect.left + 0.5f * density,
                kb.rect.top + pressOffset,
                kb.rect.right - 0.5f * density,
                kb.rect.bottom - skirtDepthPx + pressOffset,
            )
            val capColors = when {
                isPressed -> keyCapTopPressedColors
                key.isModifier -> keyCapTopModifierColors
                else -> keyCapTopNormalColors
            }
            keyFacePaint.shader = LinearGradient(
                0f, tempRect.top, 0f, tempRect.bottom,
                capColors,
                keyCapGradientStops,
                Shader.TileMode.CLAMP,
            )
            canvas.drawRoundRect(tempRect, keyCornerRadius, keyCornerRadius, keyFacePaint)

            // Subtle concave keycap dish shading
            tempDishRect.set(
                tempRect.left + 3.2f * density,
                tempRect.top + 2.4f * density,
                tempRect.right - 3.2f * density,
                tempRect.bottom - 3.0f * density,
            )
            if (tempDishRect.width() > 4f && tempDishRect.height() > 4f) {
                keyDishPaint.shader = LinearGradient(
                    0f, tempDishRect.top, 0f, tempDishRect.bottom,
                    keyDishColors,
                    keyCapGradientStops,
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRoundRect(tempDishRect, keyCornerRadius - 2f * density, keyCornerRadius - 2f * density, keyDishPaint)
            }

            // Subtle inner RGB bounce when pressed or illuminated by ripple
            if (reactiveBoost > 0.14f) {
                val fillAlpha = (if (isPressed) 62 else (30 * reactiveBoost).toInt()).coerceIn(0, 72)
                keyInnerGlowPaint.color = ColorUtils.setAlphaComponent(reactiveColor, fillAlpha)
                canvas.drawRoundRect(tempRect, keyCornerRadius, keyCornerRadius, keyInnerGlowPaint)
            }

            // Crisp 1dp top-edge specular light reflection
            canvas.save()
            canvas.clipRect(tempRect.left, tempRect.top, tempRect.right, tempRect.top + keyCornerRadius + 1.5f * density)
            tempBevelRect.set(
                tempRect.left + 0.6f * density,
                tempRect.top + 0.5f * density,
                tempRect.right - 0.6f * density,
                tempRect.bottom - 0.5f * density,
            )
            keyTopSpecularPaint.color = ColorUtils.blendARGB(
                0x48FFFFFF,
                reactiveColor,
                (reactiveBoost * 0.42f).coerceIn(0f, 0.48f),
            )
            canvas.drawRoundRect(tempBevelRect, keyCornerRadius, keyCornerRadius, keyTopSpecularPaint)
            canvas.restore()

            // Soft beveled edge catchlight (replaces flat outlines)
            keyCapRimPaint.color = ColorUtils.setAlphaComponent(
                reactiveColor,
                (if (isPressed) 185 else (34 + 92 * reactiveBoost).toInt()).coerceIn(28, 190),
            )
            canvas.drawRoundRect(tempRect, keyCornerRadius, keyCornerRadius, keyCapRimPaint)

            if (key.type == KeyType.SHIFT && currentLayer == KeyboardLayer.PRIMARY) {
                val palette = settings.rgbTheme.palette
                shiftLedPaint.color = when (shiftState) {
                    ShiftState.OFF -> 0xFF3E465E.toInt()
                    ShiftState.SINGLE -> palette[0]
                    ShiftState.CAPS_LOCK -> palette.last()
                }
                val ledW = tempRect.width() * 0.36f
                val ledH = 2.5f * density
                val ledLeft = tempRect.centerX() - ledW * 0.5f
                val ledTop = tempRect.top + 4f * density
                tempLedRect.set(ledLeft, ledTop, ledLeft + ledW, ledTop + ledH)
                canvas.drawRoundRect(tempLedRect, ledH, ledH, shiftLedPaint)
            }

            if (key.type == KeyType.SPACE) {
                val ledW = tempRect.width() * 0.34f
                val ledH = 2.2f * density
                val ledLeft = tempRect.centerX() - ledW * 0.5f
                val ledTop = tempRect.bottom - 5.2f * density
                tempLedRect.set(ledLeft, ledTop, ledLeft + ledW, ledTop + ledH)
                shiftLedPaint.color = ColorUtils.setAlphaComponent(
                    reactiveColor,
                    if (isPressed) 255 else (130 + 125 * reactiveBoost).toInt().coerceIn(0, 255),
                )
                canvas.drawRoundRect(tempLedRect, ledH, ledH, shiftLedPaint)
            }

            // Layer 3: Double-Shot Luminous Legends
            drawKeyLegend(canvas, key, tempRect, isShifted, isPressed, reactiveColor, reactiveBoost)
        }
    }

    private fun drawEInkKeys(canvas: Canvas, isShifted: Boolean) {
        keyFacePaint.shader = null
        keyTextPaint.clearShadowLayer()
        spaceBadgePaint.clearShadowLayer()

        val nowMs = SystemClock.uptimeMillis()
        eInkFlashes.removeAll { (nowMs - it.startTimeMs) >= EINK_FLASH_DURATION_MS }
        var hasActiveFlash = false

        for (kb in keyBoundsList) {
            val key = kb.key
            val isPressed = pressedKeyIds.contains(key.id)
            val flash = eInkFlashes.lastOrNull { it.keyId == key.id }
            val flashProgress = if (flash != null) {
                hasActiveFlash = true
                ((nowMs - flash.startTimeMs).toFloat() / EINK_FLASH_DURATION_MS).coerceIn(0f, 1f)
            } else {
                -1f
            }
            val invertSolid = isPressed || (flashProgress in 0f..0.42f)
            val pressOffset = if (isPressed) pressDepthPx else 0f

            // Layer 1: Solid sharp mechanical bottom bevel (#27272A) for 3D keycap depth
            tempSkirtRect.set(
                kb.rect.left,
                kb.rect.top + 2.4f * density,
                kb.rect.right,
                kb.rect.bottom,
            )
            keySkirtPaint.color = EINK_BEVEL
            canvas.drawRoundRect(tempSkirtRect, keyCornerRadius, keyCornerRadius, keySkirtPaint)

            // Layer 2: Crisp off-white keycap (#F7F5F0) or inverted solid ink-black flash (#18181B)
            tempRect.set(
                kb.rect.left + 0.5f * density,
                kb.rect.top + pressOffset,
                kb.rect.right - 0.5f * density,
                kb.rect.bottom - skirtDepthPx + pressOffset,
            )
            keyFacePaint.color = when {
                invertSolid -> EINK_INK
                key.isModifier -> EINK_MODIFIER_CAP
                else -> EINK_KEYCAP
            }
            canvas.drawRoundRect(tempRect, keyCornerRadius, keyCornerRadius, keyFacePaint)

            // E-Ink Paper-Flash 110ms micro-stipple settle transition after initial inversion
            if (!invertSolid && flashProgress > 0.42f && flashProgress < 1f) {
                val settleT = ((flashProgress - 0.42f) / 0.58f).coerceIn(0f, 1f)
                val stippleAlpha = ((1f - settleT) * 96f).toInt().coerceIn(0, 110)
                eInkStipplePaint.color = ColorUtils.setAlphaComponent(EINK_INK, stippleAlpha)
                val step = 4.2f * density
                val dotR = 0.85f * density
                var sy = tempRect.top + 3f * density
                var rowIdx = 0
                while (sy < tempRect.bottom - 3f * density) {
                    var sx = tempRect.left + 3f * density + (if (rowIdx % 2 == 1) step * 0.5f else 0f)
                    while (sx < tempRect.right - 3f * density) {
                        canvas.drawCircle(sx, sy, dotR, eInkStipplePaint)
                        sx += step
                    }
                    sy += step
                    rowIdx++
                }
            }

            // Crisp 1.5dp #18181B ink outline
            eInkOutlinePaint.color = EINK_INK
            canvas.drawRoundRect(tempRect, keyCornerRadius, keyCornerRadius, eInkOutlinePaint)

            // Mechanical Shift / Space indicators
            if (key.type == KeyType.SHIFT && currentLayer == KeyboardLayer.PRIMARY) {
                shiftLedPaint.color = when {
                    invertSolid -> EINK_KEYCAP
                    shiftState == ShiftState.CAPS_LOCK -> EINK_AMBER
                    shiftState == ShiftState.SINGLE -> EINK_INK
                    else -> 0xFFA39E93.toInt()
                }
                val ledW = tempRect.width() * 0.36f
                val ledH = 2.4f * density
                val ledLeft = tempRect.centerX() - ledW * 0.5f
                val ledTop = tempRect.top + 4f * density
                tempLedRect.set(ledLeft, ledTop, ledLeft + ledW, ledTop + ledH)
                canvas.drawRoundRect(tempLedRect, ledH, ledH, shiftLedPaint)
            }

            if (key.type == KeyType.SPACE) {
                val ledW = tempRect.width() * 0.34f
                val ledH = 2.0f * density
                val ledLeft = tempRect.centerX() - ledW * 0.5f
                val ledTop = tempRect.bottom - 5.2f * density
                tempLedRect.set(ledLeft, ledTop, ledLeft + ledW, ledTop + ledH)
                shiftLedPaint.color = if (invertSolid) EINK_KEYCAP else EINK_AMBER
                canvas.drawRoundRect(tempLedRect, ledH, ledH, shiftLedPaint)
            }

            // Layer 3: Sharp E-Ink legend (inverted off-white on solid ink-black when flashing/pressed)
            drawEInkKeyLegend(canvas, key, tempRect, isShifted, invertSolid)
        }

        if (hasActiveFlash) {
            postInvalidateOnAnimation()
        }
    }

    private fun drawEInkKeyLegend(
        canvas: Canvas,
        key: KeySpec,
        rect: RectF,
        isShifted: Boolean,
        isPressed: Boolean,
    ) {
        if (key.type == KeyType.SPACE) {
            spaceBadgePaint.color = if (isPressed) EINK_KEYCAP else EINK_INK
            val textY = rect.centerY() - 1.2f * density - (spaceBadgePaint.descent() + spaceBadgePaint.ascent()) * 0.5f
            canvas.drawText(languageMode.spaceLabel, rect.centerX(), textY, spaceBadgePaint)
            return
        }

        val label = when {
            key.type == KeyType.ENTER -> enterLabel
            key.type == KeyType.CHARACTER && isShifted -> key.shiftLabel ?: key.primaryLabel.uppercase()
            else -> key.primaryLabel
        }

        val compactFactor = if (settings.oneHandedMode == OneHandedMode.OFF) 1f else 0.9f
        keyTextPaint.textSize = when {
            key.type == KeyType.ENTER && label.length > 2 -> 11f * density * compactFactor
            key.type == KeyType.SYMBOLS_SWITCH -> 12.5f * density * compactFactor
            key.type == KeyType.EMOJI -> 17.5f * density * compactFactor
            key.type == KeyType.SHIFT || key.type == KeyType.BACKSPACE -> 17f * density * compactFactor
            languageMode == KeyboardLanguageMode.BANGLA_PROBHAT && currentLayer == KeyboardLayer.PRIMARY -> 15.5f * density * compactFactor
            else -> 17.5f * density * compactFactor
        }

        keyTextPaint.color = when {
            isPressed -> EINK_KEYCAP
            key.type == KeyType.ENTER -> EINK_AMBER
            key.type == KeyType.SHIFT && shiftState == ShiftState.CAPS_LOCK -> EINK_AMBER
            else -> EINK_INK
        }

        val textY = rect.centerY() - (keyTextPaint.descent() + keyTextPaint.ascent()) * 0.5f
        canvas.drawText(label, rect.centerX(), textY, keyTextPaint)

        val hint = key.secondaryHint ?: key.altChars.firstOrNull()?.takeIf { !settings.showNumberRow || languageMode == KeyboardLanguageMode.BANGLA_PROBHAT }
        if (hint != null && currentLayer == KeyboardLayer.PRIMARY && !isShifted) {
            keyHintPaint.color = if (isPressed) EINK_KEYCAP else EINK_HINT_INK
            canvas.drawText(hint, rect.right - 4.5f * density, rect.top + 11f * density, keyHintPaint)
            keyHintPaint.color = 0xFF838EAC.toInt()
        }
    }

    private fun drawKeyLegend(
        canvas: Canvas,
        key: KeySpec,
        rect: RectF,
        isShifted: Boolean,
        isPressed: Boolean,
        reactiveColor: Int,
        reactiveBoost: Float,
    ) {
        if (key.type == KeyType.SPACE) {
            spaceBadgePaint.color = if (isPressed) Color.WHITE else ColorUtils.blendARGB(0xFFA8B4D4.toInt(), reactiveColor, (0.38f + reactiveBoost * 0.62f).coerceIn(0f, 1f))
            spaceBadgePaint.setShadowLayer(
                if (isPressed) 6f * density else (2.5f + 3.5f * reactiveBoost) * density,
                0f,
                0f,
                ColorUtils.setAlphaComponent(reactiveColor, if (isPressed) 220 else (85 + 120 * reactiveBoost).toInt().coerceIn(0, 255)),
            )
            val textY = rect.centerY() - 1.2f * density - (spaceBadgePaint.descent() + spaceBadgePaint.ascent()) * 0.5f
            canvas.drawText(languageMode.spaceLabel, rect.centerX(), textY, spaceBadgePaint)
            spaceBadgePaint.clearShadowLayer()
            return
        }

        val label = when {
            key.type == KeyType.ENTER -> enterLabel
            key.type == KeyType.CHARACTER && isShifted -> key.shiftLabel ?: key.primaryLabel.uppercase()
            else -> key.primaryLabel
        }

        val compactFactor = if (settings.oneHandedMode == OneHandedMode.OFF) 1f else 0.9f
        keyTextPaint.textSize = when {
            key.type == KeyType.ENTER && label.length > 2 -> 11f * density * compactFactor
            key.type == KeyType.SYMBOLS_SWITCH -> 12.5f * density * compactFactor
            key.type == KeyType.EMOJI -> 17.5f * density * compactFactor
            key.type == KeyType.SHIFT || key.type == KeyType.BACKSPACE -> 17f * density * compactFactor
            languageMode == KeyboardLanguageMode.BANGLA_PROBHAT && currentLayer == KeyboardLayer.PRIMARY -> 15.5f * density * compactFactor
            else -> 17.5f * density * compactFactor
        }

        val palette = settings.rgbTheme.palette
        keyTextPaint.color = when {
            key.type == KeyType.EMOJI -> Color.WHITE
            isPressed -> Color.WHITE
            key.type == KeyType.SHIFT && shiftState == ShiftState.CAPS_LOCK -> palette.last()
            key.type == KeyType.SHIFT && shiftState == ShiftState.SINGLE -> palette[0]
            key.type == KeyType.ENTER -> ColorUtils.blendARGB(palette[0], Color.WHITE, 0.45f)
            reactiveBoost > 0.35f -> ColorUtils.blendARGB(0xFFF4F7FF.toInt(), reactiveColor, 0.30f)
            key.isModifier -> 0xFFC2CCE6.toInt()
            else -> 0xFFF4F7FF.toInt()
        }

        if (key.type != KeyType.EMOJI) {
            val glowRadius = if (isPressed) 8f * density else (3.2f + 4.5f * reactiveBoost) * density
            val glowAlpha = if (isPressed) 235 else (92 + 140 * reactiveBoost).toInt().coerceIn(0, 255)
            keyTextPaint.setShadowLayer(
                glowRadius,
                0f,
                0f,
                ColorUtils.setAlphaComponent(reactiveColor, glowAlpha),
            )
        } else {
            keyTextPaint.clearShadowLayer()
        }

        val textY = rect.centerY() - (keyTextPaint.descent() + keyTextPaint.ascent()) * 0.5f
        canvas.drawText(label, rect.centerX(), textY, keyTextPaint)
        keyTextPaint.clearShadowLayer()

        val hint = key.secondaryHint ?: key.altChars.firstOrNull()?.takeIf { !settings.showNumberRow || languageMode == KeyboardLanguageMode.BANGLA_PROBHAT }
        if (hint != null && currentLayer == KeyboardLayer.PRIMARY && !isShifted) {
            canvas.drawText(hint, rect.right - 4.5f * density, rect.top + 11f * density, keyHintPaint)
        }
    }

    private fun drawInlinePopup(canvas: Canvas, viewWidth: Float) {
        val kb = inlinePopupKey ?: return
        val popupW = max(kb.rect.width() * 1.25f, 44f * density)
        val popupH = 44f * density
        val left = (kb.centerX - popupW * 0.5f).coerceIn(4f * density, viewWidth - popupW - 4f * density)
        val top = max(4f * density, kb.rect.top - popupH - 4f * density)

        tempInlinePopupRect.set(left, top, left + popupW, top + popupH)
        inlinePopupBgPaint.color = if (isEInk) EINK_KEYCAP else 0xFF161922.toInt()
        canvas.drawRoundRect(tempInlinePopupRect, 10f * density, 10f * density, inlinePopupBgPaint)
        inlinePopupBorderPaint.color = if (isEInk) EINK_INK else inlinePopupAccent
        canvas.drawRoundRect(tempInlinePopupRect, 10f * density, 10f * density, inlinePopupBorderPaint)
        inlinePopupTextPaint.textSize = 22f * density
        inlinePopupTextPaint.color = if (isEInk) EINK_INK else Color.WHITE
        val textY = tempInlinePopupRect.centerY() - (inlinePopupTextPaint.descent() + inlinePopupTextPaint.ascent()) * 0.5f
        canvas.drawText(inlinePopupLabel, tempInlinePopupRect.centerX(), textY, inlinePopupTextPaint)
    }

    private fun drawInlineAltSelector(canvas: Canvas, viewWidth: Float) {
        if (altCharsList.isEmpty()) return
        val kb = altSelectorKey ?: return
        val padX = 6f * density
        val cellH = 46f * density
        val totalW = altCharsList.size * altPopupCellWidthPx + padX * 2f
        val left = (kb.centerX - totalW * 0.5f).coerceIn(4f * density, max(4f * density, viewWidth - totalW - 4f * density))
        val top = max(4f * density, kb.rect.top - cellH - 6f * density)
        altPopupStartXInView = left + padX

        altPopupRect.set(left, top, left + totalW, top + cellH)
        if (!isEInk) {
            inlinePopupGlowPaint.color = ColorUtils.setAlphaComponent(NEON_CYAN_COLOR, 42)
            inlinePopupGlowPaint.strokeWidth = 6f * density
            canvas.drawRoundRect(altPopupRect, 12f * density, 12f * density, inlinePopupGlowPaint)

            inlinePopupGlowPaint.color = ColorUtils.setAlphaComponent(NEON_CYAN_COLOR, 95)
            inlinePopupGlowPaint.strokeWidth = 3.2f * density
            canvas.drawRoundRect(altPopupRect, 12f * density, 12f * density, inlinePopupGlowPaint)
        }

        inlinePopupBgPaint.color = if (isEInk) EINK_KEYCAP else 0xFF161922.toInt()
        canvas.drawRoundRect(altPopupRect, 11f * density, 11f * density, inlinePopupBgPaint)
        inlinePopupBorderPaint.color = if (isEInk) EINK_INK else NEON_CYAN_COLOR
        canvas.drawRoundRect(altPopupRect, 11f * density, 11f * density, inlinePopupBorderPaint)

        altCellRects.clear()
        altCharsList.forEachIndexed { idx, ch ->
            val cl = left + padX + idx * altPopupCellWidthPx
            val cellRect = RectF(cl, top + 4f * density, cl + altPopupCellWidthPx, top + cellH - 4f * density)
            altCellRects.add(cellRect)
            if (idx == altSelectedIndex) {
                if (isEInk) {
                    keyInnerGlowPaint.color = EINK_INK
                    canvas.drawRoundRect(cellRect, 8f * density, 8f * density, keyInnerGlowPaint)
                } else {
                    keyInnerGlowPaint.color = ColorUtils.setAlphaComponent(NEON_CYAN_COLOR, 82)
                    canvas.drawRoundRect(cellRect, 8f * density, 8f * density, keyInnerGlowPaint)
                    inlinePopupGlowPaint.color = NEON_CYAN_COLOR
                    inlinePopupGlowPaint.strokeWidth = 1.2f * density
                    canvas.drawRoundRect(cellRect, 8f * density, 8f * density, inlinePopupGlowPaint)
                }
            }
            inlinePopupTextPaint.textSize = 18f * density
            inlinePopupTextPaint.color = when {
                isEInk && idx == altSelectedIndex -> EINK_KEYCAP
                isEInk -> EINK_INK
                idx == altSelectedIndex -> Color.WHITE
                else -> 0xFFE2E8F8.toInt()
            }
            val ty = cellRect.centerY() - (inlinePopupTextPaint.descent() + inlinePopupTextPaint.ascent()) * 0.5f
            canvas.drawText(ch, cellRect.centerX(), ty, inlinePopupTextPaint)
        }
    }

    private fun ambientColorAt(x: Float, y: Float, viewWidth: Float): Int {
        val nx = (x / max(1f, viewWidth)).coerceIn(0f, 1f)
        val ny = (y / max(1f, height.toFloat())).coerceIn(0f, 1f)
        return if (settings.rgbTheme.isStatic) sampleThemePalette(nx * 0.7f + ny * 0.3f)
        else sampleThemePalette((nx * 0.85f + ny * 0.25f + ambientPhase) % 1f)
    }

    private fun sampleThemePalette(tRaw: Float): Int {
        val palette = settings.rgbTheme.palette
        val t = ((tRaw % 1f) + 1f) % 1f
        val count = palette.size
        val scaled = t * count
        val idx = scaled.toInt() % count
        val next = (idx + 1) % count
        val frac = scaled - scaled.toInt()
        return ColorUtils.blendARGB(palette[idx], palette[next], frac)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val pointerIndex = event.actionIndex
        val pointerId = event.getPointerId(pointerIndex)

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val x = event.getX(pointerIndex)
                val y = event.getY(pointerIndex)

                if (y <= candidateStripHeightPx) {
                    activePointers.put(
                        pointerId,
                        PointerState(pointerId, null, x, y, x, y, startedInStrip = true),
                    )
                    return true
                }

                // Check one-handed gutter controls
                if (settings.oneHandedMode != OneHandedMode.OFF &&
                    (oneHandedExpandRect.contains(x, y) || oneHandedFlipRect.contains(x, y))
                ) {
                    activePointers.put(
                        pointerId,
                        PointerState(pointerId, null, x, y, x, y, startedInStrip = true),
                    )
                    return true
                }

                val keyBounds = findKeyAt(x, y)
                val ptr = PointerState(pointerId, keyBounds, x, y, x, y)
                activePointers.put(pointerId, ptr)

                if (keyBounds != null) handlePointerKeyDown(ptr, keyBounds)
                else spawnRipple(x, y, intensity = 0.7f)

                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                var changed = false
                for (i in 0 until event.pointerCount) {
                    val pId = event.getPointerId(i)
                    val ptr = activePointers.get(pId) ?: continue
                    val x = event.getX(i)
                    val y = event.getY(i)

                    if (ptr.startedInStrip) {
                        if (!ptr.didStripScroll &&
                            !forceShowToolbar &&
                            maxCandidateScrollX > 0f &&
                            ptr.downX in stripViewportLeft..stripViewportRight &&
                            abs(x - ptr.downX) >= touchSlop * 0.55f
                        ) {
                            ptr.didStripScroll = true
                        }
                        if (ptr.didStripScroll) {
                            val dx = x - ptr.stripLastX
                            candidateScrollX = (candidateScrollX - dx).coerceIn(0f, maxCandidateScrollX)
                            ptr.stripLastX = x
                            changed = true
                        }
                        continue
                    }

                    // Long-press alternatives selection drag (slide horizontally to highlight)
                    if (ptr.isSelectingAltChars && pId == activeAltPointerId) {
                        if (!ptr.altSlideActivated && abs(x - ptr.longPressAnchorX) >= 4f * density) {
                            ptr.altSlideActivated = true
                        }
                        if (ptr.altSlideActivated) {
                            updateAltSelectionForX(x)
                        }
                        changed = true
                        ptr.lastX = x
                        ptr.lastY = y
                        continue
                    }

                    val currentKey = ptr.activeKey
                    if (currentKey?.key?.type == KeyType.SPACE) {
                        if (pId == activeAltPointerId && abs(x - ptr.downX) >= touchSlop) {
                            cancelAltLongPress()
                        }
                        val deltaX = x - ptr.swipeAnchorX
                        if (abs(deltaX) >= spaceSwipeThresholdPx) {
                            val dir = if (deltaX > 0f) 1 else -1
                            ptr.swipeAnchorX = x
                            ptr.didSwipeSwitch = true
                            cancelAltLongPress()
                            performLanguageSwitch(dir, currentKey)
                            changed = true
                        }
                    } else if (!ptr.didSwipeSwitch) {
                        val totalDx = x - ptr.downX
                        val totalDy = y - ptr.downY
                        if (abs(totalDx) >= surfaceSwipeThresholdPx && abs(totalDx) > abs(totalDy) * 2.4f) {
                            val dir = if (totalDx > 0f) 1 else -1
                            ptr.didSwipeSwitch = true
                            ptr.swipeAnchorX = x
                            if (pId == activeBackspacePointerId) stopBackspaceRepeat()
                            if (pId == activeShiftPointerId) cancelShiftLongPress()
                            cancelAltLongPress()
                            dismissKeyPopup()
                            performLanguageSwitch(dir, currentKey)
                            changed = true
                        } else {
                            val hovered = if (y > candidateStripHeightPx) findKeyAt(x, y) else null
                            if (hovered != null && hovered.key.id != currentKey?.key?.id) {
                                if (currentKey?.key?.type == KeyType.BACKSPACE && pId == activeBackspacePointerId) stopBackspaceRepeat()
                                if (currentKey?.key?.type == KeyType.SHIFT && pId == activeShiftPointerId) cancelShiftLongPress()
                                if (pId == activeAltPointerId) cancelAltLongPress()

                                ptr.activeKey = hovered
                                rebuildPressedKeys()
                                showKeyPopupIfApplicable(hovered)
                                if (hovered.key.type != KeyType.BACKSPACE && hovered.key.type != KeyType.SHIFT) {
                                    if (isEInk) {
                                        spawnEInkFlash(hovered.key.id)
                                    } else {
                                        spawnRipple(hovered.centerX, hovered.centerY, intensity = 0.72f)
                                    }
                                    listener?.onKeyFeedback(hovered.key, isRepeat = true)
                                }
                                changed = true
                            }
                        }
                    }
                    ptr.lastX = x
                    ptr.lastY = y
                }
                if (changed) invalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val ptr = activePointers.get(pointerId)
                if (ptr != null) {
                    if (ptr.startedInStrip) {
                        if (!ptr.didStripScroll) {
                            handleStripOrGutterTap(event.getX(pointerIndex), event.getY(pointerIndex))
                        }
                    } else if (ptr.isSelectingAltChars) {
                        commitSelectedAltChar()
                    } else if (!ptr.didSwipeSwitch) {
                        handlePointerKeyUp(ptr)
                    }
                    activePointers.remove(pointerId)
                }
                if (pointerId == activeBackspacePointerId) stopBackspaceRepeat()
                if (pointerId == activeShiftPointerId) cancelShiftLongPress()
                if (pointerId == activeAltPointerId) cancelAltLongPress()
                rebuildPressedKeys()
                if (activePointers.size() == 0) {
                    dismissKeyPopup()
                    dismissAltCharsSelector()
                    parent?.requestDisallowInterceptTouchEvent(false)
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                activePointers.clear()
                stopBackspaceRepeat()
                cancelShiftLongPress()
                cancelAltLongPress()
                pressedKeyIds.clear()
                dismissKeyPopup()
                dismissAltCharsSelector()
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handleStripOrGutterTap(x: Float, y: Float) {
        if (settings.oneHandedMode != OneHandedMode.OFF) {
            if (oneHandedExpandRect.contains(x, y)) {
                KeyboardPrefs.saveOneHandedMode(context, OneHandedMode.OFF)
                listener?.onToggleOneHandedMode(OneHandedMode.OFF)
                return
            }
            if (oneHandedFlipRect.contains(x, y)) {
                val flipped = if (settings.oneHandedMode == OneHandedMode.RIGHT) OneHandedMode.LEFT else OneHandedMode.RIGHT
                KeyboardPrefs.saveOneHandedMode(context, flipped)
                listener?.onToggleOneHandedMode(flipped)
                return
            }
        }

        for (item in stripActions) {
            if (item.rect.contains(x, y)) {
                spawnRipple(item.rect.centerX(), candidateStripHeightPx + 10f * density, intensity = 0.7f)
                item.action.invoke()
                return
            }
        }
        for (chip in candidateChips) {
            if (chip.rect.contains(x, y)) {
                spawnRipple(chip.rect.centerX(), candidateStripHeightPx + 10f * density, intensity = 0.8f)
                listener?.onKeyFeedback(
                    KeySpec(id = "cand_${chip.pill.text}", primaryLabel = chip.pill.text, type = KeyType.CHARACTER),
                    isRepeat = false,
                )
                listener?.onCandidateSelected(chip.pill.commitText)
                return
            }
        }
    }

    private fun performLanguageSwitch(direction: Int, sourceKey: KeyBounds?) {
        val nextMode = languageMode.next(direction)
        setLanguageMode(nextMode, triggerSweep = true, direction = direction)
        listener?.onLanguageModeChanged(nextMode)
        val feedbackKey = sourceKey?.key ?: KeySpec("space", nextMode.spaceLabel, type = KeyType.SPACE)
        listener?.onKeyFeedback(feedbackKey, isRepeat = false)
    }

    private fun handlePointerKeyDown(ptr: PointerState, keyBounds: KeyBounds) {
        val key = keyBounds.key
        pressedKeyIds.add(key.id)
        wpmTracker.recordKeystroke(SystemClock.uptimeMillis())
        mainHandler.removeCallbacks(wpmDecayRunnable)
        mainHandler.postDelayed(wpmDecayRunnable, 360L)

        if (isEInk) {
            spawnEInkFlash(key.id)
        } else {
            spawnRipple(keyBounds.centerX, keyBounds.centerY, intensity = 1f)
        }
        listener?.onKeyFeedback(key, isRepeat = false)
        showKeyPopupIfApplicable(keyBounds)

        when (key.type) {
            KeyType.BACKSPACE -> {
                activeBackspacePointerId = ptr.pointerId
                listener?.onBackspace(isRepeat = false, mode = languageMode)
                mainHandler.removeCallbacks(backspaceRepeatRunnable)
                mainHandler.postDelayed(backspaceRepeatRunnable, 360L)
            }
            KeyType.SHIFT -> {
                activeShiftPointerId = ptr.pointerId
                mainHandler.removeCallbacks(shiftLongPressRunnable)
                mainHandler.postDelayed(shiftLongPressRunnable, 420L)
            }
            else -> {
                if (key.altChars.isNotEmpty()) {
                    activeAltPointerId = ptr.pointerId
                    mainHandler.removeCallbacks(altCharsLongPressRunnable)
                    mainHandler.postDelayed(altCharsLongPressRunnable, ALT_LONG_PRESS_MS)
                }
            }
        }
    }

    private fun handlePointerKeyUp(ptr: PointerState) {
        val keyBounds = ptr.activeKey ?: return
        val key = keyBounds.key

        when (key.type) {
            KeyType.BACKSPACE -> Unit
            KeyType.SHIFT -> {
                if (!ptr.longPressTriggered) {
                    val now = SystemClock.uptimeMillis()
                    shiftState = when {
                        shiftState == ShiftState.CAPS_LOCK -> ShiftState.OFF
                        shiftState == ShiftState.SINGLE && (now - lastShiftTapTimeMs) <= 360L -> ShiftState.CAPS_LOCK
                        shiftState == ShiftState.SINGLE -> ShiftState.OFF
                        else -> ShiftState.SINGLE
                    }
                    lastShiftTapTimeMs = now
                }
            }
            KeyType.SYMBOLS_SWITCH -> {
                currentLayer = when (key.id) {
                    "sym" -> KeyboardLayer.SYMBOLS_1
                    "sym2" -> KeyboardLayer.SYMBOLS_2
                    "sym1_back" -> KeyboardLayer.SYMBOLS_1
                    else -> KeyboardLayer.PRIMARY
                }
                rebuildKeyBounds()
                requestLayout()
            }
            KeyType.EMOJI -> listener?.onOpenUtilityPanel(UtilityPanelMode.EMOJI)
            KeyType.ENTER -> listener?.onEnter(languageMode)
            KeyType.SPACE -> listener?.onSpaceKey(languageMode)
            KeyType.CHARACTER, KeyType.COMMA, KeyType.PERIOD -> {
                val isShifted = currentLayer == KeyboardLayer.PRIMARY && shiftState != ShiftState.OFF
                val output = if (key.type == KeyType.CHARACTER && isShifted) key.shiftOutputText else key.outputText
                listener?.onCharacterKey(key, output, languageMode)
                if (currentLayer == KeyboardLayer.PRIMARY && shiftState == ShiftState.SINGLE) {
                    shiftState = ShiftState.OFF
                }
            }
        }
    }

    private fun showAltCharsSelector(kb: KeyBounds, touchX: Float) {
        altSelectorKey = kb
        altCharsList = kb.key.altChars
        altSelectedIndex = 0

        val padX = 6f * density
        val totalW = altCharsList.size * altPopupCellWidthPx + padX * 2f

        if (isInlinePreview) {
            val viewW = max(1f, width.toFloat())
            val clampedLeft = (kb.centerX - totalW * 0.5f)
                .coerceIn(4f * density, max(4f * density, viewW - totalW - 4f * density))
            altPopupStartXInView = clampedLeft + padX
            return
        }
        if (!isAttachedToWindow || windowToken == null) return

        val popupW = totalW.toInt()
        val popupH = (56f * density).toInt()
        altPopupView.update(altCharsList, altSelectedIndex, isEInk)

        val location = IntArray(2)
        getLocationInWindow(location)
        val marginPx = (4f * density).toInt()
        val screenW = resources.displayMetrics.widthPixels
        val anchorX = (location[0] + kb.centerX - popupW * 0.5f).toInt()
            .coerceIn(marginPx, max(marginPx, screenW - popupW - marginPx))
        val anchorY = (location[1] + kb.rect.top - popupH - 6f * density).toInt()
        altPopupStartXInView = (anchorX - location[0]) + padX

        try {
            val win = altPopupWindow ?: PopupWindow(altPopupView, popupW, popupH, false).apply {
                isTouchable = false
                isClippingEnabled = false
                animationStyle = 0
                altPopupWindow = this
            }
            if (win.isShowing) win.update(anchorX, anchorY, popupW, popupH)
            else {
                win.width = popupW
                win.height = popupH
                win.showAtLocation(this, Gravity.NO_GRAVITY, anchorX, anchorY)
            }
        } catch (_: Throwable) {
        }
    }

    private fun updateAltSelectionForX(touchX: Float) {
        if (altCharsList.isEmpty()) return
        val idx = ((touchX - altPopupStartXInView) / altPopupCellWidthPx).toInt()
            .coerceIn(0, altCharsList.lastIndex)
        if (idx != altSelectedIndex) {
            altSelectedIndex = idx
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            if (!isInlinePreview) {
                altPopupView.update(altCharsList, altSelectedIndex, isEInk)
            }
        }
    }

    private fun commitSelectedAltChar() {
        val kb = altSelectorKey
        val selected = altCharsList.getOrNull(altSelectedIndex)
        dismissAltCharsSelector()
        if (kb != null && !selected.isNullOrEmpty()) {
            spawnRipple(kb.centerX, kb.centerY, intensity = 0.85f)
            listener?.onKeyFeedback(kb.key, isRepeat = false)
            listener?.onCharacterKey(kb.key, selected, languageMode)
            if (currentLayer == KeyboardLayer.PRIMARY && shiftState == ShiftState.SINGLE) {
                shiftState = ShiftState.OFF
            }
        }
    }

    private fun dismissAltCharsSelector() {
        altSelectorKey = null
        altCharsList = emptyList()
        altSelectedIndex = 0
        try {
            altPopupWindow?.takeIf { it.isShowing }?.dismiss()
        } catch (_: Throwable) {
        }
    }

    private fun rebuildPressedKeys() {
        pressedKeyIds.clear()
        for (i in 0 until activePointers.size()) {
            activePointers.valueAt(i).activeKey?.let { pressedKeyIds.add(it.key.id) }
        }
    }

    private fun stopBackspaceRepeat() {
        activeBackspacePointerId = MotionEvent.INVALID_POINTER_ID
        mainHandler.removeCallbacks(backspaceRepeatRunnable)
    }

    private fun cancelShiftLongPress() {
        activeShiftPointerId = MotionEvent.INVALID_POINTER_ID
        mainHandler.removeCallbacks(shiftLongPressRunnable)
    }

    private fun cancelAltLongPress() {
        activeAltPointerId = MotionEvent.INVALID_POINTER_ID
        mainHandler.removeCallbacks(altCharsLongPressRunnable)
    }

    private fun findKeyAt(x: Float, y: Float): KeyBounds? {
        for (kb in keyBoundsList) {
            if (kb.rect.contains(x, y)) return kb
        }
        var best: KeyBounds? = null
        var bestDist = Float.MAX_VALUE
        val maxSnap = 16f * density
        for (kb in keyBoundsList) {
            val clampedX = x.coerceIn(kb.rect.left, kb.rect.right)
            val clampedY = y.coerceIn(kb.rect.top, kb.rect.bottom)
            val d = hypot(x - clampedX, y - clampedY)
            if (d < bestDist && d <= maxSnap) {
                bestDist = d
                best = kb
            }
        }
        return best
    }

    private fun showKeyPopupIfApplicable(kb: KeyBounds) {
        if (!settings.showKeyPopups) {
            dismissKeyPopup()
            return
        }
        val key = kb.key
        if (key.type != KeyType.CHARACTER && key.type != KeyType.COMMA && key.type != KeyType.PERIOD) {
            dismissKeyPopup()
            return
        }
        val isShifted = currentLayer == KeyboardLayer.PRIMARY && shiftState != ShiftState.OFF
        val label = if (key.type == KeyType.CHARACTER && isShifted) {
            key.shiftLabel ?: key.primaryLabel.uppercase()
        } else {
            key.primaryLabel
        }
        val accent = if (isEInk) EINK_INK else ambientColorAt(kb.centerX, kb.centerY, max(1f, width.toFloat()))

        if (isInlinePreview) {
            inlinePopupKey = kb
            inlinePopupLabel = label
            inlinePopupAccent = accent
            return
        }

        if (!isAttachedToWindow || windowToken == null) return

        val popupW = max(kb.rect.width() * 1.45f, 50f * density).toInt()
        val popupH = (58f * density).toInt()
        popupBubbleView.update(label, accent, isEInk)

        val location = IntArray(2)
        getLocationInWindow(location)
        val anchorX = (location[0] + kb.centerX - popupW * 0.5f).toInt()
            .coerceIn(0, max(0, resources.displayMetrics.widthPixels - popupW))
        val anchorY = (location[1] + kb.rect.top - popupH - 6f * density).toInt()

        try {
            val win = keyPopupWindow ?: PopupWindow(popupBubbleView, popupW, popupH, false).apply {
                isTouchable = false
                isClippingEnabled = false
                animationStyle = 0
                keyPopupWindow = this
            }
            if (win.isShowing) win.update(anchorX, anchorY, popupW, popupH)
            else {
                win.width = popupW
                win.height = popupH
                win.showAtLocation(this, Gravity.NO_GRAVITY, anchorX, anchorY)
            }
        } catch (_: Throwable) {
        }
    }

    private fun dismissKeyPopup() {
        inlinePopupKey = null
        try {
            keyPopupWindow?.takeIf { it.isShowing }?.dismiss()
        } catch (_: Throwable) {
        }
    }

    private class KeyPreviewBubbleView(
        context: Context,
        typeface: Typeface,
        private val density: Float,
    ) : View(context) {
        private var label: String = ""
        private var accentColor: Int = 0xFF00F5D4.toInt()
        private var eInkMode: Boolean = false

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0D0F14.toInt() }
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            this.typeface = typeface
            textSize = 24f * density
            isFakeBoldText = true
        }
        private val rect = RectF()

        fun update(newLabel: String, newAccent: Int, isEInk: Boolean) {
            label = newLabel
            accentColor = newAccent
            eInkMode = isEInk
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val pad = 3f * density
            rect.set(pad, pad, width - pad, height - pad)
            val radius = 12f * density
            bgPaint.color = if (eInkMode) EINK_KEYCAP else 0xFF0D0F14.toInt()
            canvas.drawRoundRect(rect, radius, radius, bgPaint)
            if (!eInkMode) {
                glowPaint.color = ColorUtils.setAlphaComponent(accentColor, 48)
                canvas.drawRoundRect(rect, radius, radius, glowPaint)
            }
            borderPaint.strokeWidth = if (eInkMode) 1.5f * density else 2f * density
            borderPaint.color = if (eInkMode) EINK_INK else accentColor
            canvas.drawRoundRect(rect, radius, radius, borderPaint)
            textPaint.color = if (eInkMode) EINK_INK else Color.WHITE
            val textY = rect.centerY() - (textPaint.descent() + textPaint.ascent()) * 0.5f
            canvas.drawText(label, rect.centerX(), textY, textPaint)
        }
    }

    private class AltCharsPopupView(
        context: Context,
        typeface: Typeface,
        private val density: Float,
    ) : View(context) {
        private var chars: List<String> = emptyList()
        private var selectedIndex: Int = 0
        private var eInkMode: Boolean = false

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF161922.toInt() }
        private val selPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val selBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * density
            color = NEON_CYAN_COLOR
        }
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.8f * density
            color = NEON_CYAN_COLOR
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            this.typeface = typeface
            textSize = 18.5f * density
            isFakeBoldText = true
        }
        private val rect = RectF()
        private val cellRect = RectF()

        init {
            setLayerType(LAYER_TYPE_HARDWARE, null)
        }

        fun update(list: List<String>, selected: Int, isEInk: Boolean) {
            chars = list
            selectedIndex = selected
            eInkMode = isEInk
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (chars.isEmpty()) return
            val pad = 4f * density
            rect.set(pad, pad, width - pad, height - pad)
            val corner = 11f * density

            if (!eInkMode) {
                glowPaint.color = ColorUtils.setAlphaComponent(NEON_CYAN_COLOR, 45)
                glowPaint.strokeWidth = 5.5f * density
                canvas.drawRoundRect(rect, corner, corner, glowPaint)

                glowPaint.color = ColorUtils.setAlphaComponent(NEON_CYAN_COLOR, 100)
                glowPaint.strokeWidth = 3.0f * density
                canvas.drawRoundRect(rect, corner, corner, glowPaint)
            }

            bgPaint.color = if (eInkMode) EINK_KEYCAP else 0xFF161922.toInt()
            borderPaint.color = if (eInkMode) EINK_INK else NEON_CYAN_COLOR
            borderPaint.strokeWidth = if (eInkMode) 1.5f * density else 1.8f * density
            canvas.drawRoundRect(rect, corner, corner, bgPaint)
            canvas.drawRoundRect(rect, corner, corner, borderPaint)

            val innerPad = 2f * density
            val cellW = (rect.width() - innerPad * 2f) / chars.size
            chars.forEachIndexed { idx, ch ->
                val l = rect.left + innerPad + idx * cellW
                cellRect.set(l, rect.top + 3f * density, l + cellW, rect.bottom - 3f * density)
                val isSelected = idx == selectedIndex
                if (isSelected) {
                    if (eInkMode) {
                        selPaint.color = EINK_INK
                        canvas.drawRoundRect(cellRect, 8f * density, 8f * density, selPaint)
                    } else {
                        selPaint.color = ColorUtils.setAlphaComponent(NEON_CYAN_COLOR, 82)
                        canvas.drawRoundRect(cellRect, 8f * density, 8f * density, selPaint)
                        canvas.drawRoundRect(cellRect, 8f * density, 8f * density, selBorderPaint)
                    }
                }
                textPaint.color = when {
                    eInkMode && isSelected -> EINK_KEYCAP
                    eInkMode -> EINK_INK
                    isSelected -> Color.WHITE
                    else -> 0xFFE2E8F8.toInt()
                }
                val ty = cellRect.centerY() - (textPaint.descent() + textPaint.ascent()) * 0.5f
                canvas.drawText(ch, cellRect.centerX(), ty, textPaint)
            }
        }
    }

    companion object {
        private const val ALT_LONG_PRESS_MS = 350L
        private const val RIPPLE_FADE_MS = 420L
        private const val EINK_FLASH_DURATION_MS = 110L
        private const val NEON_CYAN_COLOR = 0xFF00F5D4.toInt()
        private const val SOLAR_ORANGE_COLOR = 0xFFFF6B00.toInt()

        private const val EINK_CHASSIS = 0xFFDFDBD2.toInt()
        private const val EINK_STRIP_BG = 0xFFE8E4DC.toInt()
        private const val EINK_KEYCAP = 0xFFF7F5F0.toInt()
        private const val EINK_MODIFIER_CAP = 0xFFEAE6DD.toInt()
        private const val EINK_INK = 0xFF18181B.toInt()
        private const val EINK_BEVEL = 0xFF27272A.toInt()
        private const val EINK_HINT_INK = 0xFF52525B.toInt()
        private const val EINK_AMBER = 0xFFD95D00.toInt()
    }
}
