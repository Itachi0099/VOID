package app.voidtv.launcher.ui.atmosphere.nowplaying

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.positionAt

/**
 * Minimal progress: a thin track, the elapsed fill, elapsed time (left) and remaining time (right).
 * Values are interpolated with [positionAt] — never polled — and re-drawn only when the visible second or fill
 * pixel changes. Unknown duration → elapsed only, no bar; unknown position → nothing (the host hides the view).
 * onDraw allocates nothing (time text lives in reused char buffers).
 */
internal class NpProgressView(context: Context) : View(context) {

    enum class Mode { NONE, ELAPSED_ONLY, FULL }

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TRACK }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = FILL }
    private val leftPaint = textPaint(Paint.Align.LEFT)
    private val rightPaint = textPaint(Paint.Align.RIGHT)
    private val bar = RectF()
    private val filled = RectF()
    private val elapsed = CharArray(12)
    private val remaining = CharArray(12)
    private var elapsedLen = 0
    private var remainingLen = 0
    private var info: PlaybackInfo? = null
    private var lastSecond = Long.MIN_VALUE
    private var lastFillPx = -1
    private var fraction = 0f

    var mode = Mode.NONE; private set
    internal val elapsedText: String get() = String(elapsed, 0, elapsedLen)
    internal val remainingText: String get() = String(remaining, 0, remainingLen)

    /** Scale unit (px per 720p px), set by the host. */
    var unit = 1f
        set(value) {
            field = value
            leftPaint.textSize = TEXT * value; rightPaint.textSize = TEXT * value
            requestLayout(); invalidate()
        }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isFocusable = false
    }

    private fun textPaint(align: Paint.Align) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = TEXT_COLOR
        textAlign = align
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        fontFeatureSettings = "tnum"
        letterSpacing = 0.02f
    }

    fun bind(playback: PlaybackInfo?, now: Long) {
        info = playback
        mode = when {
            playback == null || playback.positionMs < 0 -> Mode.NONE
            playback.durationMs <= 0 -> Mode.ELAPSED_ONLY
            else -> Mode.FULL
        }
        lastSecond = Long.MIN_VALUE
        lastFillPx = -1
        update(now)
    }

    /** Recompute from the snapshot at [now] (elapsedRealtime). Invalidates only on a visible change. */
    fun update(now: Long) {
        val p = info ?: return
        if (mode == Mode.NONE) return
        val pos = p.positionAt(now)
        if (pos < 0) return
        val sec = pos / 1000
        val dur = p.durationMs
        fraction = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        val px = (fraction * bar.width()).toInt()
        if (sec == lastSecond && px == lastFillPx) return
        if (sec != lastSecond) {
            elapsedLen = NpMath.formatTime(pos, false, elapsed)
            remainingLen = if (dur > 0) NpMath.formatTime(dur - (sec * 1000).coerceAtMost(dur), true, remaining) else 0
            lastSecond = sec
        }
        lastFillPx = px
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = ((BAR + GAP + TEXT + 4f) * unit).toInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), resolveSize(h, heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        bar.set(0f, 0f, w.toFloat(), BAR * unit)
        lastFillPx = -1
    }

    override fun onDraw(canvas: Canvas) {
        if (mode == Mode.NONE) return
        val r = bar.height() / 2f
        if (mode == Mode.FULL) {
            canvas.drawRoundRect(bar, r, r, trackPaint)
            filled.set(bar.left, bar.top, bar.left + bar.width() * fraction, bar.bottom)
            if (filled.width() > 0f) canvas.drawRoundRect(filled, r, r, fillPaint)
        }
        val baseline = (BAR + GAP + TEXT * 0.8f) * unit
        if (elapsedLen > 0) canvas.drawText(elapsed, 0, elapsedLen, 0f, baseline, leftPaint)
        if (remainingLen > 0) canvas.drawText(remaining, 0, remainingLen, width.toFloat(), baseline, rightPaint)
    }

    private companion object {
        const val BAR = 4f
        const val GAP = 14f
        const val TEXT = 16f
        const val TRACK = 0x2EFFFFFF
        const val FILL = 0xD9FFFFFF.toInt()
        const val TEXT_COLOR = 0x99FFFFFF.toInt()
    }
}
