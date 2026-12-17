package app.voidtv.launcher.ui.tile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.widget.FrameLayout
import app.voidtv.launcher.ui.art.Art
import app.voidtv.launcher.ui.design.VoidColors

/**
 * Application tile surface: rounded graphite card, artwork, and an outer focus ring drawn just outside
 * its bounds (parents use clipChildren=false). Monochrome masks are drawn with the paint colour, so the
 * focused/unfocused colour change costs no allocation.
 */
class TileCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    private val density = resources.displayMetrics.density
    private val radius = 12f * density
    private val ringGap = 4f * density
    private val ringWidth = 2f * density

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ringWidth
    }
    private val rect = RectF()
    private val ringRect = RectF()
    private val clip = Path()

    private var art: Art = Art.None
    private var focus = 0f

    /** Colours at rest and when focused; logo/mask colour follows [maskRest] → [maskFocused]. */
    var fillRest = VoidColors.TILE
    var fillFocused = VoidColors.TILE_FOCUSED
    var maskRest = VoidColors.TEXT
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

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        rect.set(0f, 0f, w.toFloat(), h.toFloat())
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
            fillPaint.color = fillRest
            canvas.drawRect(rect, fillPaint)
            drawCentered(canvas, a.bitmap, null)
            canvas.restore()
            return
        }
        fillPaint.color = VoidColors.blend(fillRest, fillFocused, focus)
        canvas.drawRoundRect(rect, radius, radius, fillPaint)
        if (a is Art.Mask) {
            artPaint.color = VoidColors.blend(maskRest, maskFocused, focus)
            drawCentered(canvas, a.bitmap, artPaint)
        }
    }

    private fun drawCentered(canvas: Canvas, b: Bitmap, paint: Paint?) {
        canvas.drawBitmap(b, (width - b.width) / 2f, (height - b.height) / 2f, paint ?: artPaint.also { it.color = -1 })
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (focus > 0.01f) {
            ringPaint.color = VoidColors.blend(0x00F5F5F5, 0x99F5F5F5.toInt(), focus)
            canvas.drawRoundRect(ringRect, radius + ringGap, radius + ringGap, ringPaint)
        }
    }
}
