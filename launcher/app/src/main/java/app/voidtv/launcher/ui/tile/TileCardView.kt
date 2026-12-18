package app.voidtv.launcher.ui.tile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.widget.FrameLayout
import app.voidtv.launcher.core.TileStyle
import app.voidtv.launcher.ui.art.Art
import app.voidtv.launcher.ui.design.VoidColors

/**
 * Application tile surface. At rest: transparent with an 8% hairline (default), a 4% soft fill, or the solid
 * graphite card. Focused: the off-white plate, inverted artwork and an outer ring drawn just outside the bounds
 * (parents use clipChildren=false). Monochrome masks are drawn with the paint colour; quiet colour draws the
 * original art through a cached desaturation filter. onDraw allocates nothing.
 */
class TileCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    private val density = resources.displayMetrics.density
    private val radius = 12f * density
    private val ringGap = 4f * density
    private val ringWidth = 2f * density
    private val hairline = 1f * density

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fullPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val quietPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(QUIET_SATURATION) })
    }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = hairline
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ringWidth
    }
    private val rect = RectF()
    private val outlineRect = RectF()
    private val ringRect = RectF()
    private val clip = Path()

    private var art: Art = Art.None
    private var focus = 0f

    var tileStyle: TileStyle = TileStyle.TRANSPARENT
        set(value) { if (field != value) { field = value; invalidate() } }

    /** Original art is desaturated at rest and blends to full colour with focus. */
    var quiet: Boolean = false
        set(value) { if (field != value) { field = value; invalidate() } }

    /** Logo/mask colour at rest and when focused. */
    var maskRest = VoidColors.SYMBOL_REST
    var maskFocused = VoidColors.ON_FOCUSED

    init { setWillNotDraw(false) }

    fun setArt(value: Art) {
        art = value
        invalidate()
    }

    val hasArt: Boolean get() = art !is Art.None

    fun setFocusFraction(f: Float) {
        focus = f
        invalidate()
    }

    private fun restFill(): Int = when (tileStyle) {
        TileStyle.TRANSPARENT -> VoidColors.TILE_CLEAR
        TileStyle.SOFT -> VoidColors.TILE_SOFT
        TileStyle.SOLID -> VoidColors.TILE
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        rect.set(0f, 0f, w.toFloat(), h.toFloat())
        outlineRect.set(rect); outlineRect.inset(hairline / 2f, hairline / 2f)
        val o = ringGap + ringWidth / 2f
        ringRect.set(-o, -o, w + o, h + o)
        clip.reset()
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW)
    }

    override fun onDraw(canvas: Canvas) {
        val a = art
        if (a is Art.Full) {
            canvas.save()
            canvas.clipPath(clip)
            val rest = restFill()
            if ((rest ushr 24) != 0) { fillPaint.color = rest; canvas.drawRect(rect, fillPaint) }
            drawFull(canvas, a.bitmap)
            canvas.restore()
            return
        }
        val fill = VoidColors.blend(restFill(), VoidColors.TILE_FOCUSED, focus)
        if ((fill ushr 24) != 0) {
            fillPaint.color = fill
            canvas.drawRoundRect(rect, radius, radius, fillPaint)
        }
        if (tileStyle == TileStyle.TRANSPARENT && focus < 1f) {
            outlinePaint.color = VoidColors.TILE_OUTLINE
            outlinePaint.alpha = ((VoidColors.TILE_OUTLINE ushr 24) * (1f - focus) + 0.5f).toInt()
            canvas.drawRoundRect(outlineRect, radius, radius, outlinePaint)
        }
        if (a is Art.Mask) {
            artPaint.color = VoidColors.blend(maskRest, maskFocused, focus)
            val b = a.bitmap
            canvas.drawBitmap(b, (width - b.width) / 2f, (height - b.height) / 2f, artPaint)
        }
    }

    private fun drawFull(canvas: Canvas, b: Bitmap) {
        val l = (width - b.width) / 2f
        val t = (height - b.height) / 2f
        if (!quiet) {
            fullPaint.alpha = 255
            canvas.drawBitmap(b, l, t, fullPaint)
            return
        }
        if (focus < 1f) canvas.drawBitmap(b, l, t, quietPaint)
        if (focus > 0f) {
            fullPaint.alpha = (focus * 255f + 0.5f).toInt()
            canvas.drawBitmap(b, l, t, fullPaint)
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (focus > 0.01f) {
            ringPaint.color = VoidColors.blend(0x00F5F5F5, 0x99F5F5F5.toInt(), focus)
            canvas.drawRoundRect(ringRect, radius + ringGap, radius + ringGap, ringPaint)
        }
    }

    private companion object {
        /** Quiet colour: 85% desaturated at rest. */
        const val QUIET_SATURATION = 0.15f
    }
}
