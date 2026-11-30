package vn.edu.se405.arvocabulary

import android.content.Context
import android.graphics.Color
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout

/**
 * Presentation HUD: a top bar (status + four-stage pipeline strip) and a bottom bar
 * (next-step hint, detected-word chips, actions). Detail views (metrics) are hidden by default.
 */
class Hud(private val context: Context, private val actions: Actions) {
    interface Actions {
        fun placeWord(word: String)
        fun toggleManual()
        fun clearCards()
    }

    val root = FrameLayout(context)
    val surface = GLSurfaceView(context)
    val overlay = DetectionOverlay(context)
    private val status = context.label("Đang khởi động AR…", 15f, Color.WHITE, bold = true)
    private val strip = PipelineStrip(context)
    private val aiStatus = context.label("Đang tải mô hình trên thiết bị…", 11f, Palette.MUTED, mono = true)
    private val metrics = context.label("AI — · TIỀN XỬ LÝ — · — KQ/S", 11f, Palette.TEXT, mono = true)
    private val hint = context.label(nextStepHint(PipelineState(false, false, false, false)), 15f, Color.WHITE)
    private val wordsRow = LinearLayout(context)
    private val count = context.label("0/${ArRenderer.MAX_ANCHORS} THẺ", 11f, Palette.AMBER, mono = true, bold = true)
    private val manualButton = context.pillButton("Đặt thủ công", primary = false) { actions.toggleManual() }
    private val details = mutableListOf<View>()
    private var shownWords = emptyList<String>()
    private var noticeUntil = 0L

    init {
        root.setBackgroundColor(Palette.INK)
        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            } else @Suppress("DEPRECATION") view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            insets
        }
        root.addView(surface, FrameLayout.LayoutParams(-1, -1))
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        val top = topBar()
        val bottom = bottomBar()
        root.addView(top, FrameLayout.LayoutParams(-1, -2, Gravity.TOP).apply { setMargins(m(), m(), m(), 0) })
        root.addView(bottom, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(m(), 0, m(), m()) })
        // Keep detection boxes and AR cards out of the areas covered by the bars. Listen on the bars
        // themselves: they change height when chips appear, the hint wraps or details expand.
        val updateSafeArea = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            overlay.safeTop = (top.bottom - overlay.top).coerceAtLeast(0).toFloat()
            overlay.safeBottom = (overlay.bottom - bottom.top).coerceAtLeast(0).toFloat()
        }
        top.addOnLayoutChangeListener(updateSafeArea)
        bottom.addOnLayoutChangeListener(updateSafeArea)
        overlay.addOnLayoutChangeListener(updateSafeArea)
        setDetails(false)
    }

    private fun m() = context.dpi(12)

    private fun bar() = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = context.panelBackground()
        setPadding(context.dpi(16), context.dpi(12), context.dpi(16), context.dpi(12))
    }

    private fun topBar() = bar().apply {
        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(context.label("AR VOCABULARY LENS", 10f, Palette.MINT, mono = true, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
        // Only this toggle is clickable, so taps on boxes under the bar still reach the overlay.
        header.addView(context.label("ⓘ CHI TIẾT", 10f, Palette.MUTED, mono = true, bold = true).apply {
            setPadding(context.dpi(8), context.dpi(4), 0, context.dpi(4))
            setOnClickListener { setDetails(details.firstOrNull()?.visibility != View.VISIBLE) }
        })
        addView(header)
        status.compoundDrawablePadding = context.dpi(8)
        addView(status, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dpi(4); bottomMargin = context.dpi(8) })
        addView(strip)
        addView(detail(aiStatus), LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dpi(6) })
        addView(detail(metrics))
    }

    private fun bottomBar() = bar().apply {
        addView(hint)
        addView(HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(wordsRow) },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dpi(8) })
        val buttons = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        buttons.addView(manualButton)
        buttons.addView(context.pillButton("Xóa thẻ", primary = false) { actions.clearCards() },
            LinearLayout.LayoutParams(-2, -2).apply { leftMargin = context.dpi(8) })
        buttons.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        buttons.addView(count)
        addView(buttons, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dpi(10) })
        addView(detail(context.label("Thẻ neo tại mặt bàn; không tự chạy theo vật di chuyển.", 11f, Palette.MUTED)),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dpi(6) })
    }

    private fun <T : View> detail(view: T): T = view.also { details.add(it) }
    private fun setDetails(visible: Boolean) = details.forEach { it.visibility = if (visible) View.VISIBLE else View.GONE }

    fun showScene(scene: SceneState) {
        overlay.scene = scene; overlay.invalidate()
        val state = pipelineState(scene, !overlay.liveDetections().isNullOrEmpty())
        strip.state = state
        status.text = scene.message
        status.setCompoundDrawablesRelative(dotDrawable(if (scene.tracking) Palette.MINT else Palette.AMBER, context.dpi(9)).apply {
            setBounds(0, 0, context.dpi(9), context.dpi(9))
        }, null, null, null)
        count.text = "${scene.anchorCount}/${ArRenderer.MAX_ANCHORS} THẺ"
        if (SystemClock.uptimeMillis() > noticeUntil && !overlay.placing) hint.text = nextStepHint(state)
    }

    fun showStatus(message: String) { status.text = message }
    fun showAiStatus(message: String) { aiStatus.text = message }
    fun showMetrics(text: String) { metrics.text = text }

    /** Temporary message (placement result, errors) that overrides the next-step hint for a while. */
    fun notice(message: String, durationMs: Long = NOTICE_MS) {
        hint.text = message
        noticeUntil = SystemClock.uptimeMillis() + durationMs
    }

    fun showWords(words: List<String>) {
        if (words == shownWords) return
        shownWords = words
        wordsRow.removeAllViews()
        words.forEach { word ->
            wordsRow.addView(context.wordChip(word) { actions.placeWord(word) },
                LinearLayout.LayoutParams(-2, -2).apply { rightMargin = context.dpi(8) })
        }
    }

    fun setManual(active: Boolean) {
        overlay.placing = active
        manualButton.text = if (active) "Xong" else "Đặt thủ công"
    }

    private companion object {
        const val NOTICE_MS = 4000L
    }
}
