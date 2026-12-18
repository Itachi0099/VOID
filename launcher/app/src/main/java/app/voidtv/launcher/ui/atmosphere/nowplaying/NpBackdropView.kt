package app.voidtv.launcher.ui.atmosphere.nowplaying

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.DecelerateInterpolator
import app.voidtv.launcher.core.aura.AuraPalette
import app.voidtv.launcher.ui.design.VoidColors

/**
 * Album-derived background: a tiny (a few px) copy of the artwork drawn stretched with bilinear filtering (a soft,
 * blurred wash), two palette glows (behind the artwork and top-right) and a fixed shade that keeps the text column
 * near-black. Palette/art changes cross-fade (~700 ms). Shaders are built only on size/palette change; onDraw
 * allocates nothing. The view itself is static: the host drifts it with render-node translation (no redraw).
 * Owns (and recycles) the tiny bitmaps handed to [set].
 */
internal class NpBackdropView(context: Context) : View(context) {

    private class Layer {
        var palette: AuraPalette? = null
        var tiny: Bitmap? = null
        val tinyPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        val glowA = Paint(Paint.DITHER_FLAG)
        val glowB = Paint(Paint.DITHER_FLAG)
        var built = false
    }

    private var cur = Layer()
    private var prev = Layer()
    private var hasPrev = false
    private var fade = 1f
    private var animator: ValueAnimator? = null
    private val shade = Paint(Paint.DITHER_FLAG)
    private val floor = Paint(Paint.DITHER_FLAG)
    private val full = RectF()
    private val wash = RectF()

    /** Centre of the artwork in this view's coordinates (glow focus). */
    private var focusX = 0f
    private var focusY = 0f

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isFocusable = false
    }

    internal val ownedBitmaps: Int get() = (if (cur.tiny != null) 1 else 0) + (if (hasPrev && prev.tiny != null) 1 else 0)

    fun setFocus(x: Float, y: Float) {
        if (x == focusX && y == focusY) return
        focusX = x; focusY = y
        cur.built = false; prev.built = false
        invalidate()
    }

    /** Takes ownership of [tiny]. */
    fun set(palette: AuraPalette, tiny: Bitmap?, animate: Boolean) {
        if (palette == cur.palette && tiny === cur.tiny) return
        animator?.cancel()
        if (animate) {
            if (hasPrev) drop(prev)
            val t = prev; prev = cur; cur = t
            hasPrev = true
        } else {
            if (hasPrev) { drop(prev); hasPrev = false }
            if (cur.tiny !== tiny) cur.tiny?.recycle()
        }
        cur.palette = palette
        cur.tiny = tiny
        cur.built = false
        if (animate) {
            fade = 0f
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = FADE_MS
                interpolator = DecelerateInterpolator(1.2f)
                addUpdateListener { fade = it.animatedValue as Float; invalidate() }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        fade = 1f; animator = null
                        if (hasPrev) { drop(prev); hasPrev = false }
                        invalidate()
                    }
                })
                start()
            }
        } else {
            fade = 1f
        }
        invalidate()
    }

    private fun drop(l: Layer) {
        if (l.tiny !== cur.tiny) l.tiny?.recycle()
        l.tiny = null; l.palette = null; l.built = false
        l.glowA.shader = null; l.glowB.shader = null
    }

    fun clear() {
        animator?.cancel(); animator = null
        drop(prev); hasPrev = false
        cur.tiny?.recycle(); cur.tiny = null
        cur.palette = null; cur.built = false; cur.glowA.shader = null; cur.glowB.shader = null
        shade.shader = null; floor.shader = null
        fade = 1f
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        full.set(0f, 0f, w.toFloat(), h.toFloat())
        wash.set(-0.08f * w, -0.12f * h, 1.08f * w, 1.12f * h)
        shade.shader = LinearGradient(0.30f * w, 0f, 0.86f * w, 0f, intArrayOf(0, SHADE_RIGHT), null, Shader.TileMode.CLAMP)
        floor.shader = LinearGradient(0f, 0.55f * h, 0f, h.toFloat(), intArrayOf(0, SHADE_FLOOR), null, Shader.TileMode.CLAMP)
        cur.built = false; prev.built = false
    }

    private fun build(l: Layer) {
        val p = l.palette ?: return
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val c0 = p.colors[0]; val c1 = p.colors[1]
        l.glowA.shader = RadialGradient(
            focusX, focusY, h * 0.95f,
            intArrayOf(withAlpha(c0, 0.62f), withAlpha(c0, 0.26f), withAlpha(c0, 0f)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
        )
        l.glowB.shader = RadialGradient(
            w * 0.80f, h * 0.10f, h * 0.80f,
            intArrayOf(withAlpha(c1, 0.30f), withAlpha(c1, 0f)), null, Shader.TileMode.CLAMP,
        )
        l.built = true
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(VoidColors.BACKGROUND)
        if (hasPrev) drawLayer(canvas, prev, 1f - fade)
        drawLayer(canvas, cur, fade)
        if (shade.shader != null) canvas.drawRect(full, shade)
        if (floor.shader != null) canvas.drawRect(full, floor)
    }

    private fun drawLayer(canvas: Canvas, l: Layer, alpha: Float) {
        if (l.palette == null) return
        if (!l.built) build(l)   // only after a size/palette change, never in steady state
        val a = (alpha * 255f + 0.5f).toInt().coerceIn(0, 255)
        if (a == 0) return
        val tiny = l.tiny
        if (tiny != null && !tiny.isRecycled) {
            l.tinyPaint.alpha = (a * WASH_ALPHA) / 255
            canvas.drawBitmap(tiny, null, wash, l.tinyPaint)
        }
        l.glowA.alpha = a; canvas.drawRect(full, l.glowA)
        l.glowB.alpha = a; canvas.drawRect(full, l.glowB)
    }

    companion object {
        const val FADE_MS = 700L
        /** Edge length of the tiny artwork copy used for the wash. */
        const val TINY = 5
        private const val WASH_ALPHA = 0x70
        private const val SHADE_RIGHT = 0xD9080808.toInt()
        private const val SHADE_FLOOR = 0x99080808.toInt()

        private fun withAlpha(c: Int, a: Float) = ((a * 255f + 0.5f).toInt() shl 24) or (c and 0xFFFFFF)

        /** A [TINY]×[TINY] filtered copy of [art] for the wash, or null (owned by the caller until passed to [set]). */
        fun tinyOf(art: Bitmap?): Bitmap? {
            if (art == null || art.isRecycled || art.width <= 0 || art.height <= 0) return null
            if (art.config == Bitmap.Config.HARDWARE) return null
            return runCatching {
                val t = Bitmap.createScaledBitmap(art, TINY, TINY, true)
                if (t === art) art.copy(Bitmap.Config.ARGB_8888, false) else t
            }.getOrNull()
        }
    }
}
