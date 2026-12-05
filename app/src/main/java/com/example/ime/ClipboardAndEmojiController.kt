package com.example.ime

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.example.R
import com.example.prefs.DisplayMode
import com.example.prefs.KeyboardPrefs
import com.example.prefs.KeyboardSettings
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class UtilityPanelMode {
    NONE,
    EMOJI,
    CLIPBOARD,
    CURSOR,
}

enum class EmojiCategory(val label: String, val icon: String, val emojis: List<String>) {
    RECENT("Recent", "🕒", emptyList()),
    SMILEYS(
        "Smileys",
        "😊",
        listOf(
            "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣",
            "😊", "😇", "🙂", "🙃", "😉", "😌", "😍", "🥰",
            "😘", "😗", "😙", "😚", "😋", "😛", "😝", "😜",
            "🤪", "🤨", "🧐", "🤓", "😎", "🤩", "🥳", "😏",
            "😒", "😞", "😔", "😟", "😕", "🙁", "☹️", "😣",
            "😖", "😫", "😩", "🥺", "😢", "😭", "😤", "😠",
            "😡", "🤬", "🤯", "😳", "🥵", "🥶", "😱", "😨",
            "😰", "😥", "😓", "🤗", "🤔", "🤭", "🤫", "🫡",
        ),
    ),
    GESTURES(
        "Gestures & Hearts",
        "🫶",
        listOf(
            "👍", "👎", "👏", "🙌", "🤝", "🙏", "✌️", "🤞",
            "🤟", "🤘", "👌", "🤌", "🤏", "👈", "👉", "👆",
            "👇", "☝️", "👋", "🤚", "🖐️", "✋", "🖖", "💪",
            "🫶", "✍️", "🫂", "👀", "🧠", "❤️", "🩷", "🧡",
            "💛", "💚", "💙", "🩵", "💜", "🤎", "🖤", "🩶",
            "🤍", "💔", "❤️‍🔥", "❤️‍🩹", "💖", "💗", "💓", "💞",
        ),
    ),
    HEARTS(
        "Flags & Celebration",
        "🎉",
        listOf(
            "🇧🇩", "🇺🇸", "🇬🇧", "🇮🇳", "🇵🇰", "🇨🇦", "🇦🇺", "🇩🇪",
            "🇫🇷", "🇯🇵", "🇰🇷", "🇸🇦", "🇦🇪", "🇹🇷", "🇪🇸", "🇮🇹",
            "🎉", "🎊", "🎈", "🎁", "🎂", "🍰", "🥂", "🍾",
            "🎇", "🎆", "✨", "🌟", "💫", "🔥", "🏆", "🥇",
            "🥈", "🥉", "🏅", "🎖️", "🎗️", "🎫", "🎭", "🎶",
        ),
    ),
    TECH(
        "Objects & Symbols",
        "⚡",
        listOf(
            "⌨️", "💻", "🖥️", "📱", "🎧", "🎮", "🕹️", "🔋",
            "⚙️", "🔧", "🔨", "🔒", "🔑", "💡", "🔦", "📌",
            "📋", "📝", "📚", "🚀", "🛸", "🌌", "🌙", "☀️",
            "⚡", "💎", "👑", "☕", "🍵", "🍕", "🍔", "🎵",
            "📸", "🎬", "✅", "❌", "⚠️", "💯", "♾️", "🔔",
        ),
    ),
}

enum class CursorAction {
    LEFT,
    RIGHT,
    UP,
    DOWN,
    WORD_LEFT,
    WORD_RIGHT,
    HOME,
    END,
    TOGGLE_SELECT,
    SELECT_ALL,
    COPY,
    CUT,
    PASTE,
    BACKSPACE,
}

/**
 * Coordinates Android system [ClipboardManager] history (persisted in SharedPreferences),
 * categorized Emoji picker state with recents, and Cursor/Selection pad dispatch.
 */
class ClipboardAndEmojiController(private val context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_UTIL, Context.MODE_PRIVATE)
    private val clipboardManager =
        appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

    private val clipHistory = mutableListOf<String>()
    private val recentEmojis = mutableListOf<String>()
    private var listenerRegistered = false

    var onHistoryChanged: (() -> Unit)? = null

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        captureCurrentPrimaryClip()
    }

    init {
        loadPersistedState()
        captureCurrentPrimaryClip()
    }

    fun startClipboardMonitoring() {
        if (!listenerRegistered) {
            try {
                clipboardManager?.addPrimaryClipChangedListener(clipListener)
                listenerRegistered = true
            } catch (_: Throwable) {
            }
        }
        captureCurrentPrimaryClip()
    }

    fun stopClipboardMonitoring() {
        if (listenerRegistered) {
            try {
                clipboardManager?.removePrimaryClipChangedListener(clipListener)
            } catch (_: Throwable) {
            }
            listenerRegistered = false
        }
    }

    fun captureCurrentPrimaryClip() {
        val cm = clipboardManager ?: return
        val clip = try {
            cm.primaryClip
        } catch (_: Throwable) {
            null
        } ?: return
        if (clip.itemCount <= 0) return
        val text = clip.getItemAt(0).coerceToText(appContext)?.toString()?.trim()
        if (!text.isNullOrEmpty()) {
            addClip(text)
        }
    }

    fun addClip(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        clipHistory.remove(text)
        clipHistory.add(0, text)
        while (clipHistory.size > MAX_CLIPS) {
            clipHistory.removeAt(clipHistory.lastIndex)
        }
        saveClips()
        onHistoryChanged?.invoke()
    }

    fun removeClip(index: Int) {
        if (index in clipHistory.indices) {
            clipHistory.removeAt(index)
            saveClips()
            onHistoryChanged?.invoke()
        }
    }

    fun clearClips() {
        clipHistory.clear()
        saveClips()
        onHistoryChanged?.invoke()
    }

    fun getClips(): List<String> = clipHistory.toList()

    fun recordEmojiUsed(emoji: String) {
        recentEmojis.remove(emoji)
        recentEmojis.add(0, emoji)
        while (recentEmojis.size > MAX_RECENT_EMOJIS) {
            recentEmojis.removeAt(recentEmojis.lastIndex)
        }
        prefs.edit().putString(KEY_RECENT_EMOJIS, recentEmojis.joinToString(SEP)).apply()
    }

    fun getEmojisForCategory(category: EmojiCategory): List<String> {
        return if (category == EmojiCategory.RECENT) {
            if (recentEmojis.isNotEmpty()) recentEmojis.toList() else EmojiCategory.SMILEYS.emojis.take(16)
        } else {
            category.emojis
        }
    }

    private fun loadPersistedState() {
        val rawClips = prefs.getString(KEY_CLIPS, "") ?: ""
        clipHistory.clear()
        if (rawClips.isNotEmpty()) {
            rawClips.split(SEP).filter { it.isNotEmpty() }.forEach { clipHistory.add(it) }
        }

        val rawEmojis = prefs.getString(KEY_RECENT_EMOJIS, "") ?: ""
        recentEmojis.clear()
        if (rawEmojis.isNotEmpty()) {
            rawEmojis.split(SEP).filter { it.isNotEmpty() }.forEach { recentEmojis.add(it) }
        }
    }

    private fun saveClips() {
        prefs.edit().putString(KEY_CLIPS, clipHistory.joinToString(SEP)).apply()
    }

    companion object {
        private const val PREFS_UTIL = "astra_utility_prefs"
        private const val KEY_CLIPS = "clipboard_history"
        private const val KEY_RECENT_EMOJIS = "recent_emojis"
        private const val SEP = "\u001E"
        private const val MAX_CLIPS = 25
        private const val MAX_RECENT_EMOJIS = 24
    }
}

/**
 * Hardware-accelerated Canvas utility panel for Emoji Picker, Clipboard Manager,
 * and Cursor/Text Selection D-Pad inside AstraKey.
 */
class AstraUtilityPanelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    interface Listener {
        fun onClosePanel()
        fun onEmojiSelected(emoji: String)
        fun onClipboardPaste(text: String)
        fun onClipboardDelete(index: Int)
        fun onClipboardClearAll()
        fun onCursorAction(action: CursorAction, isSelectionActive: Boolean)
        fun onFeedbackTick()
    }

    private data class ClickItem(
        val rect: RectF,
        val action: () -> Unit,
    )

    var listener: Listener? = null
    var controller: ClipboardAndEmojiController? = null

    private var mode: UtilityPanelMode = UtilityPanelMode.NONE
    private var settings: KeyboardSettings = KeyboardPrefs.load(context)
    private var selectedEmojiCategory: EmojiCategory = EmojiCategory.SMILEYS
    private var isSelectionLocked: Boolean = false
    private var scrollOffsetPx: Float = 0f
    private var maxScrollPx: Float = 0f

    private val clickItems = mutableListOf<ClickItem>()
    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var isDragging = false

    private val keyTypeface: Typeface = try {
        ResourcesCompat.getFont(context, R.font.space_grotesk) ?: Typeface.DEFAULT_BOLD
    } catch (_: Throwable) {
        Typeface.DEFAULT_BOLD
    }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF06070B.toInt() }
    private val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0B0D14.toInt() }
    private val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0D0F14.toInt() }
    private val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.1f * density
    }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF2F6FF.toInt()
        typeface = keyTypeface
        textSize = 14f * density
        isFakeBoldText = true
    }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF8C97B5.toInt()
        typeface = keyTypeface
        textSize = 12.5f * density
    }
    private val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 24f * density
    }
    private val btnTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = keyTypeface
        textSize = 13.5f * density
        isFakeBoldText = true
    }

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
        isClickable = true
    }

    fun showMode(newMode: UtilityPanelMode, currentSettings: KeyboardSettings) {
        mode = newMode
        settings = currentSettings
        scrollOffsetPx = 0f
        invalidate()
    }

    fun updateSettings(newSettings: KeyboardSettings) {
        settings = newSettings
        requestLayout()
        invalidate()
    }

    fun refreshContent() {
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = (272f * density * settings.keyHeightScale).toInt()
            .coerceIn((220f * density).toInt(), (350f * density).toInt())
        setMeasuredDimension(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || mode == UtilityPanelMode.NONE) return

        clickItems.clear()
        val isEInk = settings.displayMode == DisplayMode.E_INK_PAPER
        val accent = settings.rgbTheme.palette[0]
        val secondaryAccent = settings.rgbTheme.palette.last()

        bgPaint.color = if (isEInk) 0xFFDFDBD2.toInt() else 0xFF06070B.toInt()
        headerBgPaint.color = if (isEInk) 0xFFEFECE6.toInt() else 0xFF0B0D14.toInt()
        titlePaint.color = if (isEInk) 0xFF141413.toInt() else 0xFFF2F6FF.toInt()
        subTextPaint.color = if (isEInk) 0xFF4C4B47.toInt() else 0xFF8C97B5.toInt()
        cardBorderPaint.strokeWidth = (if (isEInk) 1.5f else 1.1f) * density

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val headerH = 44f * density
        canvas.drawRect(0f, 0f, w, headerH, headerBgPaint)
        if (isEInk) {
            cardBorderPaint.color = 0xFF18181B.toInt()
            canvas.drawLine(0f, headerH, w, headerH, cardBorderPaint)
        }

        // Back-to-keyboard pill on left
        val backRect = RectF(8f * density, 7f * density, 78f * density, headerH - 7f * density)
        drawKeyButton(canvas, backRect, "⌨ Keys", accent, highlighted = false) {
            listener?.onClosePanel()
        }

        when (mode) {
            UtilityPanelMode.EMOJI -> drawEmojiPanel(canvas, w, h, headerH, accent)
            UtilityPanelMode.CLIPBOARD -> drawClipboardPanel(canvas, w, h, headerH, accent, secondaryAccent)
            UtilityPanelMode.CURSOR -> drawCursorPanel(canvas, w, h, headerH, accent, secondaryAccent)
            UtilityPanelMode.NONE -> Unit
        }
    }

    private fun drawEmojiPanel(
        canvas: Canvas,
        w: Float,
        h: Float,
        headerH: Float,
        accent: Int,
    ) {
        val cats = EmojiCategory.entries
        val startX = 86f * density
        val availW = w - startX - 8f * density
        val tabW = (availW / cats.size) - 4f * density

        cats.forEachIndexed { idx, cat ->
            val left = startX + idx * (tabW + 4f * density)
            val rect = RectF(left, 7f * density, left + tabW, headerH - 7f * density)
            val active = selectedEmojiCategory == cat
            drawKeyButton(canvas, rect, cat.icon, accent, highlighted = active) {
                selectedEmojiCategory = cat
                scrollOffsetPx = 0f
                listener?.onFeedbackTick()
                invalidate()
            }
        }

        val emojis = controller?.getEmojisForCategory(selectedEmojiCategory)
            ?: selectedEmojiCategory.emojis

        val cols = max(6, (w / (50f * density)).toInt().coerceAtMost(9))
        val pad = 10f * density
        val cellW = (w - pad * 2f) / cols
        val cellH = 46f * density
        val rows = (emojis.size + cols - 1) / cols
        val contentHeight = rows * cellH + pad * 2f
        val viewportHeight = h - headerH
        maxScrollPx = max(0f, contentHeight - viewportHeight)
        scrollOffsetPx = scrollOffsetPx.coerceIn(0f, maxScrollPx)

        canvas.save()
        canvas.clipRect(0f, headerH, w, h)

        emojis.forEachIndexed { idx, emoji ->
            val r = idx / cols
            val c = idx % cols
            val left = pad + c * cellW
            val top = headerH + pad + r * cellH - scrollOffsetPx
            val rect = RectF(left + 2f * density, top + 2f * density, left + cellW - 2f * density, top + cellH - 2f * density)
            if (rect.bottom >= headerH && rect.top <= h) {
                val ty = rect.centerY() - (emojiPaint.descent() + emojiPaint.ascent()) * 0.5f
                canvas.drawText(emoji, rect.centerX(), ty, emojiPaint)
                clickItems.add(
                    ClickItem(rect) {
                        controller?.recordEmojiUsed(emoji)
                        listener?.onEmojiSelected(emoji)
                        listener?.onFeedbackTick()
                    }
                )
            }
        }
        canvas.restore()
    }

    private fun drawClipboardPanel(
        canvas: Canvas,
        w: Float,
        h: Float,
        headerH: Float,
        accent: Int,
        secondaryAccent: Int,
    ) {
        titlePaint.textAlign = Paint.Align.LEFT
        val titleY = headerH * 0.5f - (titlePaint.descent() + titlePaint.ascent()) * 0.5f
        canvas.drawText("Clipboard History", 90f * density, titleY, titlePaint)

        val clearRect = RectF(w - 86f * density, 7f * density, w - 8f * density, headerH - 7f * density)
        drawKeyButton(canvas, clearRect, "Clear All", secondaryAccent, highlighted = false) {
            listener?.onClipboardClearAll()
            listener?.onFeedbackTick()
        }

        val clips = controller?.getClips().orEmpty()
        if (clips.isEmpty()) {
            maxScrollPx = 0f
            scrollOffsetPx = 0f
            subTextPaint.textAlign = Paint.Align.CENTER
            val cy = headerH + (h - headerH) * 0.5f
            canvas.drawText("Copy any text to save it here for 1-tap paste", w * 0.5f, cy, subTextPaint)
            return
        }

        val pad = 10f * density
        val itemH = 48f * density
        val gap = 7f * density
        val contentHeight = clips.size * (itemH + gap) + pad * 2f
        val viewportHeight = h - headerH
        maxScrollPx = max(0f, contentHeight - viewportHeight)
        scrollOffsetPx = scrollOffsetPx.coerceIn(0f, maxScrollPx)

        canvas.save()
        canvas.clipRect(0f, headerH, w, h)

        clips.forEachIndexed { idx, clip ->
            val top = headerH + pad + idx * (itemH + gap) - scrollOffsetPx
            val cardRect = RectF(pad, top, w - pad, top + itemH)
            if (cardRect.bottom >= headerH && cardRect.top <= h) {
                val isEInk = settings.displayMode == DisplayMode.E_INK_PAPER
                cardBgPaint.color = if (isEInk) 0xFFF7F5F0.toInt() else 0xFF0D0F14.toInt()
                canvas.drawRoundRect(cardRect, 10f * density, 10f * density, cardBgPaint)
                cardBorderPaint.color = if (isEInk) {
                    if (idx == 0) 0xFF18181B.toInt() else 0xFF4C4B47.toInt()
                } else {
                    ColorUtils.setAlphaComponent(accent, if (idx == 0) 170 else 75)
                }
                canvas.drawRoundRect(cardRect, 10f * density, 10f * density, cardBorderPaint)

                val delSize = 32f * density
                val delRect = RectF(
                    cardRect.right - delSize - 8f * density,
                    cardRect.centerY() - delSize * 0.5f,
                    cardRect.right - 8f * density,
                    cardRect.centerY() + delSize * 0.5f,
                )

                val singleLine = clip.replace('\n', ' ')
                val maxTextW = delRect.left - cardRect.left - 20f * density
                val truncated = ellipsizeText(singleLine, titlePaint, maxTextW)
                titlePaint.textAlign = Paint.Align.LEFT
                val ty = cardRect.centerY() - (titlePaint.descent() + titlePaint.ascent()) * 0.5f
                canvas.drawText(truncated, cardRect.left + 12f * density, ty, titlePaint)

                val pasteRect = RectF(cardRect.left, cardRect.top, delRect.left - 4f * density, cardRect.bottom)
                clickItems.add(
                    ClickItem(pasteRect) {
                        listener?.onClipboardPaste(clip)
                        listener?.onFeedbackTick()
                    }
                )

                drawKeyButton(canvas, delRect, "✕", secondaryAccent, highlighted = false) {
                    listener?.onClipboardDelete(idx)
                    listener?.onFeedbackTick()
                }
            }
        }
        canvas.restore()
    }

    private fun drawCursorPanel(
        canvas: Canvas,
        w: Float,
        h: Float,
        headerH: Float,
        accent: Int,
        secondaryAccent: Int,
    ) {
        maxScrollPx = 0f
        scrollOffsetPx = 0f
        titlePaint.textAlign = Paint.Align.LEFT
        val titleY = headerH * 0.5f - (titlePaint.descent() + titlePaint.ascent()) * 0.5f
        canvas.drawText("Cursor & Selection Pad", 90f * density, titleY, titlePaint)

        val pad = 10f * density
        val bodyTop = headerH + pad
        val bodyH = h - bodyTop - pad
        val gap = 7f * density
        val rowH = (bodyH - gap * 2f) / 3f

        // 4 columns across 3 rows for ergonomic D-pad + clipboard actions
        val colW = (w - pad * 2f - gap * 3f) / 4f

        fun cell(col: Int, row: Int, colSpan: Int = 1): RectF {
            val l = pad + col * (colW + gap)
            val t = bodyTop + row * (rowH + gap)
            val r = l + colW * colSpan + gap * (colSpan - 1)
            return RectF(l, t, r, t + rowH)
        }

        // Row 0: Select toggle | Up | Select All | Backspace
        drawKeyButton(
            canvas,
            cell(0, 0),
            if (isSelectionLocked) "Select ON" else "Select",
            secondaryAccent,
            highlighted = isSelectionLocked,
        ) {
            isSelectionLocked = !isSelectionLocked
            listener?.onCursorAction(CursorAction.TOGGLE_SELECT, isSelectionLocked)
            listener?.onFeedbackTick()
            invalidate()
        }
        drawKeyButton(canvas, cell(1, 0), "▲", accent, false) {
            listener?.onCursorAction(CursorAction.UP, isSelectionLocked)
            listener?.onFeedbackTick()
        }
        drawKeyButton(canvas, cell(2, 0), "Select All", accent, false) {
            listener?.onCursorAction(CursorAction.SELECT_ALL, isSelectionLocked)
            listener?.onFeedbackTick()
        }
        drawKeyButton(canvas, cell(3, 0), "⌫", secondaryAccent, false) {
            listener?.onCursorAction(CursorAction.BACKSPACE, isSelectionLocked)
            listener?.onFeedbackTick()
        }

        // Row 1: Left | Down | Right | Copy
        drawKeyButton(canvas, cell(0, 1), "◀", accent, false) {
            listener?.onCursorAction(CursorAction.LEFT, isSelectionLocked)
            listener?.onFeedbackTick()
        }
        drawKeyButton(canvas, cell(1, 1), "▼", accent, false) {
            listener?.onCursorAction(CursorAction.DOWN, isSelectionLocked)
            listener?.onFeedbackTick()
        }
        drawKeyButton(canvas, cell(2, 1), "▶", accent, false) {
            listener?.onCursorAction(CursorAction.RIGHT, isSelectionLocked)
            listener?.onFeedbackTick()
        }
        drawKeyButton(canvas, cell(3, 1), "Copy", accent, false) {
            listener?.onCursorAction(CursorAction.COPY, isSelectionLocked)
            listener?.onFeedbackTick()
        }

        // Row 2: Word Left | Word Right | Cut | Paste
        drawKeyButton(canvas, cell(0, 2), "⇤ Word", accent, false) {
            listener?.onCursorAction(CursorAction.WORD_LEFT, isSelectionLocked)
            listener?.onFeedbackTick()
        }
        drawKeyButton(canvas, cell(1, 2), "Word ⇥", accent, false) {
            listener?.onCursorAction(CursorAction.WORD_RIGHT, isSelectionLocked)
            listener?.onFeedbackTick()
        }
        drawKeyButton(canvas, cell(2, 2), "Cut", secondaryAccent, false) {
            listener?.onCursorAction(CursorAction.CUT, isSelectionLocked)
            listener?.onFeedbackTick()
        }
        drawKeyButton(canvas, cell(3, 2), "Paste", accent, highlighted = true) {
            listener?.onCursorAction(CursorAction.PASTE, isSelectionLocked)
            listener?.onFeedbackTick()
        }
    }

    private fun drawKeyButton(
        canvas: Canvas,
        rect: RectF,
        label: String,
        accent: Int,
        highlighted: Boolean,
        onClick: () -> Unit,
    ) {
        val isEInk = settings.displayMode == DisplayMode.E_INK_PAPER
        if (isEInk) {
            cardBgPaint.color = if (highlighted) 0xFF18181B.toInt() else 0xFFF7F5F0.toInt()
            canvas.drawRoundRect(rect, 9f * density, 9f * density, cardBgPaint)
            cardBorderPaint.color = 0xFF18181B.toInt()
            canvas.drawRoundRect(rect, 9f * density, 9f * density, cardBorderPaint)
            btnTextPaint.color = if (highlighted) 0xFFF7F5F0.toInt() else 0xFF18181B.toInt()
        } else {
            cardBgPaint.color = if (highlighted) {
                ColorUtils.setAlphaComponent(accent, 45)
            } else {
                0xFF0D0F14.toInt()
            }
            canvas.drawRoundRect(rect, 9f * density, 9f * density, cardBgPaint)
            cardBorderPaint.color = if (highlighted) accent else ColorUtils.setAlphaComponent(accent, 115)
            canvas.drawRoundRect(rect, 9f * density, 9f * density, cardBorderPaint)

            btnTextPaint.color = if (highlighted) Color.WHITE else 0xFFE2E8F8.toInt()
        }
        val ty = rect.centerY() - (btnTextPaint.descent() + btnTextPaint.ascent()) * 0.5f
        canvas.drawText(label, rect.centerX(), ty, btnTextPaint)

        clickItems.add(ClickItem(RectF(rect), onClick))
    }

    private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = min(text.length, 64)
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                downX = event.x
                downY = event.y
                lastY = event.y
                isDragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = event.y - lastY
                if (!isDragging && (abs(event.y - downY) > touchSlop || abs(event.x - downX) > touchSlop)) {
                    isDragging = true
                }
                if (isDragging && maxScrollPx > 0f) {
                    scrollOffsetPx = (scrollOffsetPx - dy).coerceIn(0f, maxScrollPx)
                    invalidate()
                }
                lastY = event.y
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!isDragging) {
                    val x = event.x
                    val y = event.y
                    val target = clickItems.lastOrNull { it.rect.contains(x, y) }
                    target?.action?.invoke()
                }
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
