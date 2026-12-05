package com.example.ime

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.R
import com.example.prefs.DisplayMode
import com.example.prefs.KeyboardPrefs
import com.example.prefs.KeyboardSettings

/**
 * Dedicated RGB-themed Emoji Picker panel for AstraKey.
 * Styled in AstraKey's cosmic palette (#0D0F14 background, #00F5D4 cyan, #FF006E magenta)
 * featuring a top category tab bar, smooth 8-column RecyclerView grid, and a bottom
 * control bar with ABC switch and continuous-repeat Backspace.
 */
class EmojiPanelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : LinearLayout(context, attrs, defStyleAttr) {

    interface Listener {
        fun onEmojiSelected(emoji: String)
        fun onCloseEmojiPanel()
        fun onEmojiBackspace(isRepeat: Boolean)
        fun onEmojiFeedbackTick()
    }

    var listener: Listener? = null
    var controller: ClipboardAndEmojiController? = null

    private var settings: KeyboardSettings = KeyboardPrefs.load(context)
    private var selectedCategory: EmojiCategory = EmojiCategory.SMILEYS

    private val density = resources.displayMetrics.density
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isBackspaceHeld = false

    private val spaceGrotesk: Typeface = try {
        ResourcesCompat.getFont(context, R.font.space_grotesk) ?: Typeface.DEFAULT_BOLD
    } catch (_: Throwable) {
        Typeface.DEFAULT_BOLD
    }

    private val topRgbStrip: View
    private val categoryTabRow: LinearLayout
    private val categoryTabViews = mutableMapOf<EmojiCategory, TextView>()
    private val emojiRecyclerView: RecyclerView
    private val emojiAdapter: EmojiGridAdapter
    private val bottomDivider: View
    private val bottomBar: LinearLayout
    private val abcButton: TextView
    private val categoryTitleView: TextView
    private val backspaceButton: TextView

    private val isEInkMode: Boolean
        get() = settings.displayMode == DisplayMode.E_INK_PAPER

    private val backspaceRepeatRunnable = object : Runnable {
        override fun run() {
            if (isBackspaceHeld) {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                listener?.onEmojiBackspace(isRepeat = true)
                mainHandler.postDelayed(this, BACKSPACE_REPEAT_INTERVAL_MS)
            }
        }
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(COLOR_BG)
        isClickable = true

        // Top 2dp RGB accent bar
        topRgbStrip = View(context).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(COLOR_CYAN, COLOR_VIOLET, COLOR_MAGENTA),
            )
        }
        addView(
            topRgbStrip,
            LayoutParams(LayoutParams.MATCH_PARENT, dp(2)),
        )

        // Top category tab bar
        categoryTabRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(COLOR_SURFACE_TOP)
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        addView(
            categoryTabRow,
            LayoutParams(LayoutParams.MATCH_PARENT, dp(48)),
        )

        buildCategoryTabs()

        // Smooth 8-column RecyclerView grid
        emojiAdapter = EmojiGridAdapter(
            onEmojiClick = { emoji ->
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                controller?.recordEmojiUsed(emoji)
                listener?.onEmojiFeedbackTick()
                listener?.onEmojiSelected(emoji)
                if (selectedCategory == EmojiCategory.RECENT) {
                    refreshGridData()
                }
            },
        )

        emojiRecyclerView = RecyclerView(context).apply {
            layoutManager = GridLayoutManager(context, GRID_SPAN_COUNT)
            adapter = emojiAdapter
            setHasFixedSize(true)
            setItemViewCacheSize(32)
            overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
            clipToPadding = false
            setPadding(dp(6), dp(6), dp(6), dp(6))
            setBackgroundColor(COLOR_BG)
        }
        addView(
            emojiRecyclerView,
            LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f),
        )

        // Subtle divider above bottom bar
        bottomDivider = View(context).apply {
            setBackgroundColor(ColorUtils.setAlphaComponent(COLOR_CYAN, 48))
        }
        addView(
            bottomDivider,
            LayoutParams(LayoutParams.MATCH_PARENT, dp(1)),
        )

        // Bottom control bar: ABC | Category Badge | Backspace
        bottomBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(COLOR_SURFACE_BOTTOM)
            setPadding(dp(8), dp(4), dp(8), dp(6))
        }

        abcButton = TextView(context).apply {
            text = "ABC"
            typeface = spaceGrotesk
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(COLOR_CYAN)
            gravity = Gravity.CENTER
            contentDescription = "Return to keyboard"
            minimumWidth = dp(74)
            minimumHeight = dp(48)
            setPadding(dp(16), 0, dp(16), 0)
            background = buildPillRipple(
                fillColor = COLOR_KEYCAP,
                strokeColor = COLOR_CYAN,
                rippleColor = COLOR_CYAN,
                cornerRadiusDp = 10f,
            )
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                listener?.onEmojiFeedbackTick()
                listener?.onCloseEmojiPanel()
            }
        }

        categoryTitleView = TextView(context).apply {
            typeface = spaceGrotesk
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(COLOR_TEXT_MUTED)
            gravity = Gravity.CENTER
            maxLines = 1
            text = selectedCategory.label
        }

        backspaceButton = TextView(context).apply {
            text = "⌫"
            typeface = spaceGrotesk
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTextColor(COLOR_MAGENTA)
            gravity = Gravity.CENTER
            contentDescription = "Backspace"
            minimumWidth = dp(74)
            minimumHeight = dp(48)
            setPadding(dp(16), 0, dp(16), 0)
            background = buildPillRipple(
                fillColor = COLOR_KEYCAP,
                strokeColor = COLOR_MAGENTA,
                rippleColor = COLOR_MAGENTA,
                cornerRadiusDp = 10f,
            )
            setupHoldToRepeatBackspace(this)
        }

        bottomBar.addView(abcButton, LayoutParams(LayoutParams.WRAP_CONTENT, dp(48)))
        bottomBar.addView(categoryTitleView, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        bottomBar.addView(backspaceButton, LayoutParams(LayoutParams.WRAP_CONTENT, dp(48)))

        addView(
            bottomBar,
            LayoutParams(LayoutParams.MATCH_PARENT, dp(58)),
        )

        applyThemeVisuals()
        refreshContent()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupHoldToRepeatBackspace(button: TextView) {
        button.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    isBackspaceHeld = true
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    listener?.onEmojiBackspace(isRepeat = false)
                    mainHandler.removeCallbacks(backspaceRepeatRunnable)
                    mainHandler.postDelayed(backspaceRepeatRunnable, BACKSPACE_INITIAL_DELAY_MS)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    stopBackspaceRepeat()
                    true
                }
                else -> false
            }
        }
    }

    private fun stopBackspaceRepeat() {
        isBackspaceHeld = false
        mainHandler.removeCallbacks(backspaceRepeatRunnable)
    }

    private fun buildCategoryTabs() {
        categoryTabRow.removeAllViews()
        categoryTabViews.clear()

        EmojiCategory.entries.forEach { category ->
            val tabView = TextView(context).apply {
                text = category.icon
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                gravity = Gravity.CENTER
                contentDescription = category.label
                minimumHeight = dp(40)
                setOnClickListener {
                    if (selectedCategory != category) {
                        selectedCategory = category
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        listener?.onEmojiFeedbackTick()
                        updateTabSelectionStyles()
                        refreshGridData()
                        emojiRecyclerView.scrollToPosition(0)
                    }
                }
            }
            val lp = LayoutParams(0, dp(40), 1f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            }
            categoryTabRow.addView(tabView, lp)
            categoryTabViews[category] = tabView
        }
    }

    private fun updateTabSelectionStyles() {
        val eInk = isEInkMode
        val accent = settings.rgbTheme.palette.firstOrNull() ?: COLOR_CYAN
        val secondary = settings.rgbTheme.palette.lastOrNull() ?: COLOR_MAGENTA
        categoryTitleView.text = selectedCategory.label

        categoryTabViews.forEach { (cat, view) ->
            val selected = cat == selectedCategory
            view.background = if (eInk) {
                if (selected) {
                    buildPillRipple(
                        fillColor = COLOR_EINK_INK,
                        strokeColor = COLOR_EINK_INK,
                        rippleColor = COLOR_EINK_AMBER,
                        cornerRadiusDp = 9f,
                    )
                } else {
                    buildPillRipple(
                        fillColor = COLOR_EINK_KEYCAP,
                        strokeColor = COLOR_EINK_MUTED,
                        rippleColor = COLOR_EINK_INK,
                        cornerRadiusDp = 9f,
                    )
                }
            } else {
                if (selected) {
                    buildPillRipple(
                        fillColor = ColorUtils.setAlphaComponent(accent, 38),
                        strokeColor = COLOR_CYAN,
                        rippleColor = secondary,
                        cornerRadiusDp = 9f,
                    )
                } else {
                    buildPillRipple(
                        fillColor = COLOR_KEYCAP,
                        strokeColor = ColorUtils.setAlphaComponent(COLOR_BORDER_DIM, 180),
                        rippleColor = COLOR_CYAN,
                        cornerRadiusDp = 9f,
                    )
                }
            }
            view.alpha = if (selected) 1f else if (eInk) 0.88f else 0.72f
        }
    }

    private fun applyThemeVisuals() {
        val eInk = isEInkMode
        if (eInk) {
            setBackgroundColor(COLOR_EINK_BG)
            topRgbStrip.setBackgroundColor(COLOR_EINK_INK)
            categoryTabRow.setBackgroundColor(COLOR_EINK_SURFACE)
            emojiRecyclerView.setBackgroundColor(COLOR_EINK_BG)
            bottomDivider.setBackgroundColor(COLOR_EINK_INK)
            bottomBar.setBackgroundColor(COLOR_EINK_SURFACE)
            categoryTitleView.setTextColor(COLOR_EINK_MUTED)

            abcButton.setTextColor(COLOR_EINK_INK)
            abcButton.background = buildPillRipple(
                fillColor = COLOR_EINK_KEYCAP,
                strokeColor = COLOR_EINK_INK,
                rippleColor = COLOR_EINK_INK,
                cornerRadiusDp = 10f,
            )
            backspaceButton.setTextColor(COLOR_EINK_AMBER)
            backspaceButton.background = buildPillRipple(
                fillColor = COLOR_EINK_KEYCAP,
                strokeColor = COLOR_EINK_INK,
                rippleColor = COLOR_EINK_AMBER,
                cornerRadiusDp = 10f,
            )
        } else {
            setBackgroundColor(COLOR_BG)
            val palette = settings.rgbTheme.palette
            val c1 = palette.getOrElse(0) { COLOR_CYAN }
            val c2 = palette.getOrElse(1) { COLOR_VIOLET }
            val c3 = palette.getOrElse(2) { COLOR_MAGENTA }
            topRgbStrip.background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(c1, c2, c3),
            )
            categoryTabRow.setBackgroundColor(COLOR_SURFACE_TOP)
            emojiRecyclerView.setBackgroundColor(COLOR_BG)
            bottomDivider.setBackgroundColor(ColorUtils.setAlphaComponent(COLOR_CYAN, 48))
            bottomBar.setBackgroundColor(COLOR_SURFACE_BOTTOM)
            categoryTitleView.setTextColor(COLOR_TEXT_MUTED)

            abcButton.setTextColor(COLOR_CYAN)
            abcButton.background = buildPillRipple(
                fillColor = COLOR_KEYCAP,
                strokeColor = COLOR_CYAN,
                rippleColor = COLOR_CYAN,
                cornerRadiusDp = 10f,
            )
            backspaceButton.setTextColor(COLOR_MAGENTA)
            backspaceButton.background = buildPillRipple(
                fillColor = COLOR_KEYCAP,
                strokeColor = COLOR_MAGENTA,
                rippleColor = COLOR_MAGENTA,
                cornerRadiusDp = 10f,
            )
        }
        emojiAdapter.setEInkMode(eInk)
    }

    fun updateSettings(newSettings: KeyboardSettings) {
        settings = newSettings
        applyThemeVisuals()
        updateTabSelectionStyles()
        requestLayout()
    }

    fun refreshContent() {
        updateTabSelectionStyles()
        refreshGridData()
    }

    private fun refreshGridData() {
        val list = controller?.getEmojisForCategory(selectedCategory)
            ?: selectedCategory.emojis
        emojiAdapter.submitList(list)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopBackspaceRepeat()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val targetHeight = (272f * density * settings.keyHeightScale).toInt()
            .coerceIn(dp(220), dp(380))
        val heightMode = MeasureSpec.getMode(heightMeasureSpec)
        val heightSize = MeasureSpec.getSize(heightMeasureSpec)
        val finalHeight = when (heightMode) {
            MeasureSpec.EXACTLY -> heightSize
            MeasureSpec.AT_MOST -> targetHeight.coerceAtMost(heightSize)
            else -> targetHeight
        }
        super.onMeasure(
            widthMeasureSpec,
            MeasureSpec.makeMeasureSpec(finalHeight, MeasureSpec.EXACTLY),
        )
    }

    private fun buildPillRipple(
        fillColor: Int,
        strokeColor: Int,
        rippleColor: Int,
        cornerRadiusDp: Float,
    ): RippleDrawable {
        val strokePx = ((if (isEInkMode) 1.5f else 1.2f) * density).toInt().coerceAtLeast(1)
        val shape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerRadiusDp * density
            setColor(fillColor)
            setStroke(strokePx, strokeColor)
        }
        return RippleDrawable(
            ColorStateList.valueOf(ColorUtils.setAlphaComponent(rippleColor, 72)),
            shape,
            shape,
        )
    }

    private fun dp(value: Int): Int = (value * density).toInt()

    private inner class EmojiGridAdapter(
        private val onEmojiClick: (String) -> Unit,
    ) : RecyclerView.Adapter<EmojiGridAdapter.EmojiViewHolder>() {

        private var items: List<String> = emptyList()
        private var eInkEnabled: Boolean = isEInkMode

        init {
            setHasStableIds(true)
        }

        @SuppressLint("NotifyDataSetChanged")
        fun setEInkMode(enabled: Boolean) {
            if (eInkEnabled != enabled) {
                eInkEnabled = enabled
                notifyDataSetChanged()
            }
        }

        @SuppressLint("NotifyDataSetChanged")
        fun submitList(newItems: List<String>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun getItemId(position: Int): Long {
            return items[position].hashCode().toLong()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EmojiViewHolder {
            val tv = TextView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(48),
                )
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
            }
            return EmojiViewHolder(tv)
        }

        override fun onBindViewHolder(holder: EmojiViewHolder, position: Int) {
            val emoji = items[position]
            holder.bind(emoji, eInkEnabled)
        }

        override fun getItemCount(): Int = items.size

        inner class EmojiViewHolder(private val textView: TextView) : RecyclerView.ViewHolder(textView) {
            fun bind(emoji: String, eInk: Boolean) {
                textView.text = emoji
                textView.contentDescription = emoji
                textView.setTextColor(if (eInk) COLOR_EINK_INK else Color.WHITE)
                val rippleTint = if (eInk) COLOR_EINK_INK else COLOR_CYAN
                textView.background = RippleDrawable(
                    ColorStateList.valueOf(ColorUtils.setAlphaComponent(rippleTint, if (eInk) 42 else 90)),
                    null,
                    GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.WHITE)
                    },
                )
                textView.setOnClickListener {
                    onEmojiClick(emoji)
                }
            }
        }
    }

    companion object {
        private const val GRID_SPAN_COUNT = 8
        private const val BACKSPACE_INITIAL_DELAY_MS = 360L
        private const val BACKSPACE_REPEAT_INTERVAL_MS = 55L

        private const val COLOR_BG = 0xFF0D0F14.toInt()
        private const val COLOR_SURFACE_TOP = 0xFF0A0C12.toInt()
        private const val COLOR_SURFACE_BOTTOM = 0xFF0A0C12.toInt()
        private const val COLOR_KEYCAP = 0xFF161922.toInt()
        private const val COLOR_BORDER_DIM = 0xFF23293D.toInt()
        private const val COLOR_TEXT_MUTED = 0xFF8C97B5.toInt()
        private const val COLOR_CYAN = 0xFF00F5D4.toInt()
        private const val COLOR_MAGENTA = 0xFFFF006E.toInt()
        private const val COLOR_VIOLET = 0xFF7B2CBF.toInt()

        private const val COLOR_EINK_BG = 0xFFDFDBD2.toInt()
        private const val COLOR_EINK_SURFACE = 0xFFEFECE6.toInt()
        private const val COLOR_EINK_KEYCAP = 0xFFF7F5F0.toInt()
        private const val COLOR_EINK_INK = 0xFF18181B.toInt()
        private const val COLOR_EINK_MUTED = 0xFF4C4B47.toInt()
        private const val COLOR_EINK_AMBER = 0xFFD95D00.toInt()
    }
}
