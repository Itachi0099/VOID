package app.voidtv.launcher.ui.atmosphere.nowplaying

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.DecelerateInterpolator
import app.voidtv.launcher.core.DotMatrixFont

/**
 * Square album artwork with subtle rounded corners. The bitmap is drawn through a BitmapShader with bilinear
 * filtering, aspect ratio preserved and upscaled by at most [NpMath.MAX_UPSCALE]. Missing artwork draws a dot-matrix
 * monogram placeholder. A change cross-fades (~400 ms) between at most two bitmaps (current + previous); the previous
 * reference is dropped when the fade ends. Bitmaps are referenced, never copied or recycled (the provider owns them).
 * onDraw allocates nothing.
 */
internal class NpArtworkView(context: Context) : View(context) {

    private class Slot {
        var bitmap: Bitmap? = null
        var monogram: Char = NOTE
        var dim = false
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        val rect = RectF()
        val matrix = Matrix()
        var dots = EMPTY
        var ghost = EMPTY
        fun clear() { bitmap = null; paint.shader = null; dots = EMPTY; ghost = EMPTY }
    }

    private var cur = Slot()
    private var prev = Slot()
    private var hasPrev = false
    private var fade = 1f
    private var animator: ValueAnimator? = null
    private val fit = FloatArray(4)
    private val src = RectF()

    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = OUTLINE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val ghostPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private var radius = 0f

    /** Placeholder tint (album palette, dark). */
    var placeholderColor: Int = PLACEHOLDER
        set(value) { if (field != value) { field = value; invalidate() } }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isFocusable = false
    }

    val bitmap: Bitmap? get() = cur.bitmap
    internal val heldBitmaps: Int get() = (if (cur.bitmap != null) 1 else 0) + (if (hasPrev && prev.bitmap != null) 1 else 0)
    internal val isFading: Boolean get() = animator?.isRunning == true

    /**
     * @param animate cross-fade from what is shown now; false swaps in place (same track, new Bitmap instance).
     * @param monogram letter for the placeholder when [bitmap] is null.
     */
    fun setArtwork(bitmap: Bitmap?, monogram: Char, dim: Boolean, animate: Boolean) {
        if (bitmap === cur.bitmap && monogram == cur.monogram && dim == cur.dim) return
        animator?.cancel()
        if (animate) {
            val t = prev; prev = cur; cur = t
            hasPrev = true
        } else {
            hasPrev = false
            prev.clear()
        }
        cur.clear()
        cur.bitmap = bitmap
        cur.monogram = monogram
        cur.dim = dim
        prepare(cur)
        if (animate) {
            fade = 0f
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = FADE_MS
                interpolator = EASE
                addUpdateListener { fade = it.animatedValue as Float; invalidate() }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) { endFade() }
                })
                start()
            }
        } else {
            fade = 1f
        }
        invalidate()
    }

    private fun endFade() {
        fade = 1f
        hasPrev = false
        prev.clear()   // bounded: only the current artwork stays referenced
        animator = null
        invalidate()
    }

    /** Drop every bitmap reference and shader. */
    fun clear() {
        animator?.cancel()
        animator = null
        cur.clear(); prev.clear(); hasPrev = false; fade = 1f
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        radius = w * RADIUS
        outline.strokeWidth = maxOf(1f, w / 432f)
        prepare(cur)
        if (hasPrev) prepare(prev)
    }

    private fun prepare(s: Slot) {
        val size = width.toFloat()
        if (size <= 0f) return
        val b = s.bitmap
        if (b != null && !b.isRecycled) {
            NpMath.fitArt(b.width, b.height, size, NpMath.MAX_UPSCALE, fit)
            s.rect.set(fit[0], fit[1], fit[2], fit[3])
            src.set(0f, 0f, b.width.toFloat(), b.height.toFloat())
            s.matrix.setRectToRect(src, s.rect, Matrix.ScaleToFit.FILL)
            val shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            shader.setLocalMatrix(s.matrix)
            s.paint.shader = shader
            s.dots = EMPTY; s.ghost = EMPTY
        } else {
            s.bitmap = null
            s.paint.shader = null
            s.rect.set(0f, 0f, size, size)
            val text = s.monogram.toString()
            val cols = if (s.monogram == NOTE) NOTE_ROWS[0].length else DotMatrixFont.columns(text)
            val pitch = size / 15f
            dotPaint.strokeWidth = pitch * 0.62f
            ghostPaint.strokeWidth = pitch * 0.62f
            val ox = (size - (cols - 1) * pitch) / 2f
            val oy = (size - (DotMatrixFont.ROWS - 1) * pitch) / 2f
            val lit = if (s.monogram == NOTE) noteCells(true) else DotMatrixFont.dots(text)
            val unlit = if (s.monogram == NOTE) noteCells(false) else DotMatrixFont.unlit(text)
            s.dots = place(lit, ox, oy, pitch)
            s.ghost = place(unlit, ox, oy, pitch)
        }
    }

    private fun place(cells: IntArray, ox: Float, oy: Float, pitch: Float): FloatArray {
        val out = FloatArray(cells.size)
        var i = 0
        while (i < cells.size) { out[i] = ox + cells[i] * pitch; out[i + 1] = oy + cells[i + 1] * pitch; i += 2 }
        return out
    }

    override fun onDraw(canvas: Canvas) {
        if (hasPrev) {
            val sameFrame = prev.bitmap != null && cur.bitmap != null && prev.rect == cur.rect
            drawSlot(canvas, prev, if (sameFrame) 1f else 1f - fade)
        }
        drawSlot(canvas, cur, fade)
    }

    private fun drawSlot(canvas: Canvas, s: Slot, alpha: Float) {
        val a = (alpha * 255f + 0.5f).toInt().coerceIn(0, 255)
        if (a == 0) return
        if (s.paint.shader != null) {
            s.paint.alpha = a
            canvas.drawRoundRect(s.rect, radius, radius, s.paint)
            outline.alpha = (a * OUTLINE_ALPHA) / 255
            canvas.drawRoundRect(s.rect, radius, radius, outline)
        } else {
            fill.color = placeholderColor
            fill.alpha = (a * (placeholderColor ushr 24)) / 255
            canvas.drawRoundRect(s.rect, radius, radius, fill)
            outline.alpha = (a * OUTLINE_ALPHA) / 255
            canvas.drawRoundRect(s.rect, radius, radius, outline)
            ghostPaint.color = GHOST
            ghostPaint.alpha = (a * (GHOST ushr 24)) / 255
            if (s.ghost.isNotEmpty()) canvas.drawPoints(s.ghost, ghostPaint)
            val lit = if (s.dim) DOT_DIM else DOT
            dotPaint.color = lit
            dotPaint.alpha = (a * (lit ushr 24)) / 255
            if (s.dots.isNotEmpty()) canvas.drawPoints(s.dots, dotPaint)
        }
    }

    companion object {
        /** Placeholder glyph when there is no usable letter: an eighth note. */
        const val NOTE = '♫'
        private val NOTE_ROWS = arrayOf(
            "  ## ",
            "  # #",
            "  #  ",
            "  #  ",
            " ##  ",
            "###  ",
            " #   ",
        )

        private fun noteCells(lit: Boolean): IntArray {
            val out = ArrayList<Int>()
            for (col in 0 until NOTE_ROWS[0].length) for (row in NOTE_ROWS.indices) {
                if ((NOTE_ROWS[row][col] == '#') == lit) { out.add(col); out.add(row) }
            }
            return out.toIntArray()
        }

        /** Monogram for a title: its first supported letter/digit, else the note glyph. */
        fun monogramFor(title: String?): Char {
            val c = title?.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() ?: return NOTE
            return if (c in 'A'..'Z' || c in '0'..'9') c else NOTE
        }

        const val FADE_MS = 420L
        private const val RADIUS = 0.028f
        private const val OUTLINE = 0x1FFFFFFF
        private const val OUTLINE_ALPHA = 0x1F
        private const val PLACEHOLDER = 0x14FFFFFF
        private const val GHOST = 0x12FFFFFF
        private const val DOT = 0x8CFFFFFF.toInt()
        private const val DOT_DIM = 0x40FFFFFF
        private val EMPTY = FloatArray(0)
        private val EASE = DecelerateInterpolator(1.4f)
    }
}
