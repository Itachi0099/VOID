package app.voidtv.launcher.ui.dot

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import app.voidtv.launcher.R
import app.voidtv.launcher.core.DotMatrixFont

/**
 * Draws text with [DotMatrixFont]. All dots go out in a single drawPoints() call with round caps.
 * Dot positions are recomputed only when the text or metrics change; onDraw allocates nothing.
 */
class DotMatrixView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private var points = FloatArray(0)
    private var columns = 0

    var text: String = ""
        set(value) {
            if (field == value) return
            val columnsChanged = DotMatrixFont.columns(value) != columns
            field = value
            rebuild()
            if (columnsChanged) requestLayout()
            invalidate()
        }

    /** Distance between dot centres, px. */
    var pitch: Float = 12f
        set(value) { field = value; rebuild(); requestLayout(); invalidate() }

    /** Dot diameter, px. */
    var dotSize: Float = 9f
        set(value) { field = value; paint.strokeWidth = value; requestLayout(); invalidate() }

    var dotColor: Int
        get() = paint.color
        set(value) { paint.color = value; invalidate() }

    init {
        val a = context.obtainStyledAttributes(attrs, R.styleable.DotMatrixView)
        try {
            pitch = a.getDimension(R.styleable.DotMatrixView_dotPitch, pitch)
            dotSize = a.getDimension(R.styleable.DotMatrixView_dotSize, dotSize)
            dotColor = a.getColor(R.styleable.DotMatrixView_dotColor, 0xFFF5F5F5.toInt())
            text = a.getString(R.styleable.DotMatrixView_dotText) ?: ""
        } finally {
            a.recycle()
        }
        paint.strokeWidth = dotSize
        // Purely decorative glyphs; callers set a spoken contentDescription where it carries meaning.
        if (contentDescription == null) importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun rebuild() {
        val dots = DotMatrixFont.dots(text)
        columns = DotMatrixFont.columns(text)
        if (points.size != dots.size) points = FloatArray(dots.size)
        val r = dotSize / 2f
        var i = 0
        while (i < dots.size) {
            points[i] = paddingLeft + r + dots[i] * pitch
            points[i + 1] = paddingTop + r + dots[i + 1] * pitch
            i += 2
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = if (columns == 0) 0f else (columns - 1) * pitch + dotSize
        val h = (DotMatrixFont.ROWS - 1) * pitch + dotSize
        setMeasuredDimension(
            resolveSize((w + paddingLeft + paddingRight).toInt() + 1, widthMeasureSpec),
            resolveSize((h + paddingTop + paddingBottom).toInt() + 1, heightMeasureSpec),
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = rebuild()

    override fun onDraw(canvas: Canvas) {
        if (points.isNotEmpty()) canvas.drawPoints(points, paint)
    }
}
