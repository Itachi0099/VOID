package app.voidtv.launcher.ui.atmosphere.nowplaying

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.view.animation.DecelerateInterpolator
import app.voidtv.launcher.ui.atmosphere.TransportAction
import app.voidtv.launcher.ui.design.VoidColors

/**
 * One round transport button with a line-free filled glyph (previous / play / pause / next). Focus is drawn by the
 * host's controls model, not Android focus: a white plate fades in and the glyph turns dark. Paths are rebuilt
 * only on size or glyph change; onDraw allocates nothing.
 */
@SuppressLint("ViewConstructor")   // created in code only, with its action
internal class NpTransportButton(context: Context, val action: TransportAction) : View(context) {

    private val plate = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glyph = Path()
    private var focusFraction = 0f
    private var animator: ValueAnimator? = null

    /** For PLAY_PAUSE: true shows the pause glyph (currently playing). */
    var playing = false
        set(value) { if (field != value) { field = value; rebuild(); invalidate() } }

    var focused = false; private set

    var animate = true

    init {
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    fun setFocusedLook(f: Boolean) {
        if (f == focused) return
        focused = f
        animator?.cancel()
        val target = if (f) 1f else 0f
        if (!animate) { focusFraction = target; invalidate(); return }
        animator = ValueAnimator.ofFloat(focusFraction, target).apply {
            duration = 140
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { focusFraction = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = rebuild()

    private fun rebuild() {
        glyph.reset()
        val s = width.toFloat()
        if (s <= 0f) return
        val c = s / 2f
        val g = s * (if (action == TransportAction.PLAY_PAUSE) 0.30f else 0.26f)   // glyph half-extent
        when (action) {
            TransportAction.PLAY_PAUSE -> if (playing) {
                val bw = g * 0.62f; val gap = g * 0.42f
                glyph.addRoundRect(c - gap - bw, c - g, c - gap, c + g, bw * 0.25f, bw * 0.25f, Path.Direction.CW)
                glyph.addRoundRect(c + gap, c - g, c + gap + bw, c + g, bw * 0.25f, bw * 0.25f, Path.Direction.CW)
            } else {
                triangle(c - g * 0.62f, c, g * 1.75f, g, right = true)
            }
            TransportAction.NEXT -> {
                triangle(c - g, c, g * 1.1f, g * 0.82f, right = true)
                triangle(c - g * 0.05f, c, g * 1.1f, g * 0.82f, right = true)
            }
            TransportAction.PREVIOUS -> {
                triangle(c + g, c, g * 1.1f, g * 0.82f, right = false)
                triangle(c + g * 0.05f, c, g * 1.1f, g * 0.82f, right = false)
            }
        }
    }

    /** Triangle with its flat side at [x0] pointing right (or left), [len] long, [half] half-height. */
    private fun triangle(x0: Float, cy: Float, len: Float, half: Float, right: Boolean) {
        val tip = if (right) x0 + len else x0 - len
        glyph.moveTo(x0, cy - half)
        glyph.lineTo(tip, cy)
        glyph.lineTo(x0, cy + half)
        glyph.close()
    }

    override fun onDraw(canvas: Canvas) {
        val s = width / 2f
        val f = focusFraction
        plate.color = VoidColors.blend(PLATE_REST, VoidColors.TILE_FOCUSED, f)
        canvas.drawCircle(s, s, s, plate)
        glyphPaint.color = VoidColors.blend(GLYPH_REST, VoidColors.ON_FOCUSED, f)
        canvas.drawPath(glyph, glyphPaint)
    }

    private companion object {
        const val PLATE_REST = 0x14FFFFFF
        const val GLYPH_REST = 0xE6FFFFFF.toInt()
    }
}
