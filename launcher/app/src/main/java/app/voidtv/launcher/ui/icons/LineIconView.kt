package app.voidtv.launcher.ui.icons

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import app.voidtv.launcher.R
import app.voidtv.launcher.ui.design.VoidColors

/**
 * VOID's original monochrome outline icons, drawn with a few strokes — no image assets.
 * When the view is focusable it shows the VOID focus treatment: off-white disc, dark glyph.
 */
class LineIconView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    enum class Kind { GEAR, INPUT, GRID, NOTE }

    var kind: Kind = Kind.GEAR
        set(value) { field = value; rebuildPath(); invalidate() }

    /** Glyph colour when not focused. */
    var tint: Int = VoidColors.TEXT
        set(value) { field = value; invalidate() }

    /** 0 = resting, 1 = focused. Driven by a focus animator or set directly. */
    var focusFraction: Float = 0f
        set(value) { field = value; invalidate() }

    /** Draw the focus disc behind the glyph (top bar buttons) or not (glyph inside a tile). */
    var drawFocusDisc: Boolean = true

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val path = Path()

    init {
        val a = context.obtainStyledAttributes(attrs, R.styleable.LineIconView)
        try {
            kind = Kind.entries[a.getInt(R.styleable.LineIconView_iconKind, 0)]
            drawFocusDisc = a.getBoolean(R.styleable.LineIconView_focusDisc, true)
        } finally {
            a.recycle()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = rebuildPath()

    private fun rebuildPath() {
        path.reset()
        val s = minOf(width, height).toFloat()
        if (s <= 0f) return
        val ox = (width - s) / 2f
        val oy = (height - s) / 2f
        fun x(f: Float) = ox + f * s
        fun y(f: Float) = oy + f * s
        stroke.strokeWidth = s * 0.06f
        when (kind) {
            Kind.GEAR -> {
                // One closed outline: 8 flat-topped teeth on a ring, plus the axle hole.
                val cx = x(0.5f); val cy = y(0.5f)
                val inner = s * 0.235f
                val outer = s * 0.315f
                val teeth = 8
                val half = Math.PI / teeth * 0.42 // tooth half-width (angle)
                for (i in 0 until teeth) {
                    val a = Math.PI * 2 * i / teeth
                    fun pt(r: Float, ang: Double) = (cx + r * Math.cos(ang).toFloat()) to (cy + r * Math.sin(ang).toFloat())
                    val (x0, y0) = pt(inner, a - Math.PI / teeth + half * 0.2)
                    val (x1, y1) = pt(inner, a - half)
                    val (x2, y2) = pt(outer, a - half * 0.8)
                    val (x3, y3) = pt(outer, a + half * 0.8)
                    val (x4, y4) = pt(inner, a + half)
                    if (i == 0) path.moveTo(x0, y0) else path.lineTo(x0, y0)
                    path.lineTo(x1, y1); path.lineTo(x2, y2); path.lineTo(x3, y3); path.lineTo(x4, y4)
                }
                path.close()
                path.addCircle(cx, cy, s * 0.09f, Path.Direction.CW)
            }
            Kind.INPUT -> {
                // A screen open on its left side, with an arrow entering it.
                path.moveTo(x(0.40f), y(0.33f)); path.lineTo(x(0.40f), y(0.24f))
                path.lineTo(x(0.80f), y(0.24f)); path.lineTo(x(0.80f), y(0.76f))
                path.lineTo(x(0.40f), y(0.76f)); path.lineTo(x(0.40f), y(0.67f))
                path.moveTo(x(0.18f), y(0.50f)); path.lineTo(x(0.62f), y(0.50f))
                path.moveTo(x(0.52f), y(0.40f)); path.lineTo(x(0.62f), y(0.50f)); path.lineTo(x(0.52f), y(0.60f))
            }
            Kind.GRID -> Unit // drawn as dots in onDraw
            Kind.NOTE -> {
                // A beamed pair of notes (Now Playing): two heads, two stems, one beam.
                path.addCircle(x(0.33f), y(0.70f), s * 0.075f, Path.Direction.CW)
                path.addCircle(x(0.67f), y(0.64f), s * 0.075f, Path.Direction.CW)
                path.moveTo(x(0.405f), y(0.70f)); path.lineTo(x(0.405f), y(0.30f))
                path.lineTo(x(0.745f), y(0.24f)); path.lineTo(x(0.745f), y(0.64f))
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        val s = minOf(width, height).toFloat()
        if (s <= 0f) return
        val f = focusFraction
        if (drawFocusDisc && f > 0f) {
            fill.color = VoidColors.blend(0x00F5F5F5, VoidColors.TILE_FOCUSED, f)
            canvas.drawCircle(width / 2f, height / 2f, s / 2f, fill)
        }
        val color = if (drawFocusDisc) VoidColors.blend(tint, VoidColors.ON_FOCUSED, f) else tint
        if (kind == Kind.GRID) {
            fill.color = color
            val step = s * 0.2f
            val r = s * 0.055f
            for (row in -1..1) for (col in -1..1) {
                canvas.drawCircle(width / 2f + col * step, height / 2f + row * step, r, fill)
            }
        } else {
            stroke.color = color
            canvas.drawPath(path, stroke)
        }
    }
}
