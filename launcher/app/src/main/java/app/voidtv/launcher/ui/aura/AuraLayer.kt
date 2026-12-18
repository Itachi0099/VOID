package app.voidtv.launcher.ui.aura

import android.graphics.Canvas
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.Build
import app.voidtv.launcher.core.aura.AuraMath
import app.voidtv.launcher.core.aura.AuraMode
import app.voidtv.launcher.core.aura.AuraPalette
import app.voidtv.launcher.core.aura.AuraPalettes
import app.voidtv.launcher.ui.aura.AuraGeometry.Companion.BOTTOM
import app.voidtv.launcher.ui.aura.AuraGeometry.Companion.EDGES
import app.voidtv.launcher.ui.aura.AuraGeometry.Companion.LEFT
import app.voidtv.launcher.ui.aura.AuraGeometry.Companion.RIGHT
import app.voidtv.launcher.ui.aura.AuraGeometry.Companion.TOP

/**
 * Shaders for one palette in one mode at one size. [build] is the only place that allocates (palette, mode or size
 * change); the draw methods only set Paint alpha and issue canvas ops. Two layers exist so a palette change can
 * cross-fade by drawing the old layer fading out under the new one.
 */
internal class AuraLayer {
    var palette: AuraPalette? = null; private set
    var built = false; private set

    // Band paths are not anti-aliased: mitred neighbours then share the diagonal exactly, with no AA seam.
    private val edgePaints = Array(EDGES) { Paint().apply { isDither = true } }
    private val blobPaints = Array(MAX_BLOBS) { Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true } }
    private var blobCount = 0
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; isDither = true }
    private val edge = IntArray(EDGES)
    /** Band falloff in use: Home's, or STAGE's fuller one (set per build). */
    private var maskAlpha = MASK_ALPHA
    private var maskColors = MASK_COLORS

    /**
     * @param stage STAGE profile: colours come from [AuraPalettes.stage] (brighter, more saturated) and AURA mode also
     * gets the travelling glows. [palette] is still what the layer reports, so palette identity checks are unchanged.
     */
    fun build(geom: AuraGeometry, palette: AuraPalette, mode: AuraMode, stage: Boolean = false) {
        clear()
        this.palette = palette
        if (geom.isEmpty) return
        val src = if (stage) AuraPalettes.stage(palette) else palette
        maskAlpha = if (stage) STAGE_MASK_ALPHA else MASK_ALPHA
        maskColors = if (stage) STAGE_MASK_COLORS else MASK_COLORS
        AuraPalettes.edgeColors(src, edge)
        when (mode) {
            AuraMode.AURA -> { buildEdges(geom); if (stage) buildBlobs(geom, src) }
            AuraMode.WAVE -> { buildEdges(geom); buildBlobs(geom, src) }
            AuraMode.MINIMAL -> buildBorder(geom, src)
        }
        built = true
    }

    /** Drops every shader (memory); [palette] is kept so the owner can rebuild. */
    fun clear() {
        for (p in edgePaints) p.shader = null
        for (p in blobPaints) p.shader = null
        borderPaint.shader = null
        blobCount = 0
        built = false
    }

    fun forget() { clear(); palette = null }

    // --- drawing (no allocation) ---

    fun drawEdges(canvas: Canvas, geom: AuraGeometry, alpha: Float) {
        val a = AuraMath.alpha255(alpha)
        if (a == 0) return
        for (i in 0 until EDGES) {
            val p = edgePaints[i]
            if (p.shader == null) continue
            p.alpha = a
            canvas.drawPath(geom.edges[i], p)
        }
    }

    /** Travelling glows centred on the perimeter; [pt] is a reused 4-float scratch array. */
    fun drawBlobs(
        canvas: Canvas, geom: AuraGeometry, phase: Float, alpha: Float, pt: FloatArray, maxStretch: Float = BLOB_STRETCH,
    ) {
        val a = AuraMath.alpha255(alpha)
        if (a == 0 || blobCount == 0) return
        val r = geom.band
        for (i in 0 until blobCount) {
            val p = blobPaints[i]
            p.alpha = a
            AuraMath.perimeterPoint(phase + i.toFloat() / blobCount, geom.width, geom.height, pt)
            val stretch = AuraMath.blobStretch(pt[3], r, maxStretch)
            val save = canvas.save()
            canvas.translate(pt[0], pt[1])
            canvas.rotate(pt[2])
            canvas.scale(stretch, 1f)
            canvas.drawCircle(0f, 0f, r, p)
            canvas.restoreToCount(save)
        }
    }

    fun drawBorder(canvas: Canvas, geom: AuraGeometry, alpha: Float) {
        val a = AuraMath.alpha255(alpha)
        if (a == 0 || borderPaint.shader == null) return
        borderPaint.alpha = a
        canvas.drawRect(geom.border, borderPaint)
    }

    // --- building (allocates; only on palette/mode/size change) ---

    private fun buildEdges(geom: AuraGeometry) {
        val w = geom.width; val h = geom.height; val b = geom.band
        val tl = AuraMath.lerpArgb(edge[LEFT], edge[TOP], 0.5f)
        val tr = AuraMath.lerpArgb(edge[TOP], edge[RIGHT], 0.5f)
        val br = AuraMath.lerpArgb(edge[RIGHT], edge[BOTTOM], 0.5f)
        val bl = AuraMath.lerpArgb(edge[BOTTOM], edge[LEFT], 0.5f)
        // Depth falloff (edge → centre) and, on API 28+, colour flowing along the edge into blended corners.
        edgePaints[TOP].shader = edgeShader(edge[TOP], 0f, 0f, 0f, b, 0f, 0f, w, 0f, tl, tr)
        edgePaints[RIGHT].shader = edgeShader(edge[RIGHT], w, 0f, w - b, 0f, 0f, 0f, 0f, h, tr, br)
        edgePaints[BOTTOM].shader = edgeShader(edge[BOTTOM], 0f, h, 0f, h - b, 0f, 0f, w, 0f, bl, br)
        edgePaints[LEFT].shader = edgeShader(edge[LEFT], 0f, 0f, b, 0f, 0f, 0f, 0f, h, tl, bl)
    }

    private fun edgeShader(
        color: Int,
        mx0: Float, my0: Float, mx1: Float, my1: Float,
        cx0: Float, cy0: Float, cx1: Float, cy1: Float,
        startCorner: Int, endCorner: Int,
    ): Shader {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            // Pre-P hardware rendering cannot compose two gradients; use one colour with the same falloff.
            val c = IntArray(maskAlpha.size) { (maskAlpha[it] shl 24) or (color and RGB) }
            return LinearGradient(mx0, my0, mx1, my1, c, MASK_POS, Shader.TileMode.CLAMP)
        }
        val mask = LinearGradient(mx0, my0, mx1, my1, maskColors, MASK_POS, Shader.TileMode.CLAMP)
        val along = LinearGradient(cx0, cy0, cx1, cy1, intArrayOf(startCorner, color, endCorner), null, Shader.TileMode.CLAMP)
        return ComposeShader(along, mask, PorterDuff.Mode.DST_IN)
    }

    private fun buildBlobs(geom: AuraGeometry, palette: AuraPalette) {
        blobCount = palette.colors.size.coerceAtMost(MAX_BLOBS)
        for (i in 0 until blobCount) {
            val c = palette.colors[i] and RGB
            val colors = IntArray(maskAlpha.size) { (maskAlpha[it] shl 24) or c }
            blobPaints[i].shader = RadialGradient(0f, 0f, geom.band, colors, MASK_POS, Shader.TileMode.CLAMP)
        }
    }

    private fun buildBorder(geom: AuraGeometry, src: AuraPalette) {
        val c = src.colors
        val ring = IntArray(c.size + 1) { c[it % c.size] or OPAQUE }   // closed loop: no seam where the sweep wraps
        borderPaint.strokeWidth = geom.stroke
        borderPaint.shader = SweepGradient(geom.width / 2f, geom.height / 2f, ring, null)
    }

    companion object {
        const val MAX_BLOBS = 4
        /** Glow length along its edge, in band radii. */
        const val BLOB_STRETCH = 5f
        private const val RGB = 0x00FFFFFF
        private const val OPAQUE = 0xFF shl 24
        /** Falloff from the screen edge (0) to the inner end of the band (1): eased, reaching 0. */
        private val MASK_POS = floatArrayOf(0f, 0.3f, 0.62f, 1f)
        private val MASK_ALPHA = intArrayOf(0xFF, 0x8C, 0x2E, 0x00)
        private val MASK_COLORS = IntArray(MASK_ALPHA.size) { MASK_ALPHA[it] shl 24 }
        /** STAGE: same stops, more body through the middle of the (deeper) band, still reaching 0. */
        private val STAGE_MASK_ALPHA = intArrayOf(0xFF, 0xB4, 0x52, 0x00)
        private val STAGE_MASK_COLORS = IntArray(STAGE_MASK_ALPHA.size) { STAGE_MASK_ALPHA[it] shl 24 }
    }
}
