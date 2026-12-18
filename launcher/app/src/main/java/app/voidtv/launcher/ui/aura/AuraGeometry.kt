package app.voidtv.launcher.ui.aura

import android.graphics.Path
import android.graphics.RectF
import app.voidtv.launcher.core.aura.AuraMath

/**
 * Size-dependent geometry shared by both palette layers: four mitred edge trapezoids (top, right, bottom, left) that
 * tile the edge band without overlap, so stacked alpha never exceeds the cap at the corners, and the inset rect of the
 * thin MINIMAL border. Rebuilt only on size change.
 */
internal class AuraGeometry {
    var width = 0f; private set
    var height = 0f; private set
    /** Edge band depth, px. */
    var band = 0f; private set
    var stroke = 0f; private set
    val edges = Array(EDGES) { Path() }
    val border = RectF()

    val isEmpty: Boolean get() = band <= 0f

    fun update(w: Int, h: Int, density: Float, bandFraction: Float = AuraMath.BAND_FRACTION) {
        width = w.toFloat(); height = h.toFloat()
        band = AuraMath.bandPx(w, h, MIN_BAND_DP * density, bandFraction)
        stroke = STROKE_DP * density
        val b = band
        val fw = width; val fh = height
        edges[TOP].reset(); edges[TOP].apply { moveTo(0f, 0f); lineTo(fw, 0f); lineTo(fw - b, b); lineTo(b, b); close() }
        edges[RIGHT].reset(); edges[RIGHT].apply { moveTo(fw, 0f); lineTo(fw, fh); lineTo(fw - b, fh - b); lineTo(fw - b, b); close() }
        edges[BOTTOM].reset(); edges[BOTTOM].apply { moveTo(fw, fh); lineTo(0f, fh); lineTo(b, fh - b); lineTo(fw - b, fh - b); close() }
        edges[LEFT].reset(); edges[LEFT].apply { moveTo(0f, fh); lineTo(0f, 0f); lineTo(b, b); lineTo(b, fh - b); close() }
        val half = stroke / 2f
        border.set(half, half, width - half, height - half)
    }

    companion object {
        const val EDGES = 4
        const val TOP = 0
        const val RIGHT = 1
        const val BOTTOM = 2
        const val LEFT = 3
        const val MIN_BAND_DP = 24f
        /** MINIMAL border width. */
        const val STROKE_DP = 2f
    }
}
