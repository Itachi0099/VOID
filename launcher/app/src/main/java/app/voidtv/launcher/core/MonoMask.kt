package app.voidtv.launcher.core

/**
 * Turns an app banner/icon into a single-channel alpha mask so VOID can draw the logo in one colour
 * (off-white on graphite, near-black when focused).
 *
 * Method: estimate the artwork's background from its border pixels (median per channel). Pixels that
 * differ from it become opaque, with a soft ramp for anti-aliasing. Artwork with a transparent
 * background uses its own alpha. Results that would not be recognisable (almost empty or almost
 * solid) are rejected so the caller can fall back to a text label.
 */
object MonoMask {

    const val MIN_COVERAGE = 0.02f
    const val MAX_COVERAGE = 0.80f
    private const val MAX_MIDTONE = 0.45f
    private const val RAMP_START = 28
    private const val RAMP_END = 96

    /** @return alpha mask (w*h bytes, 0..255 as unsigned) or null when unusable. */
    fun compute(argb: IntArray, w: Int, h: Int, facets: Boolean = false): ByteArray? {
        require(argb.size == w * h && w > 1 && h > 1)
        val border = borderPixels(argb, w, h)
        val transparentBorder = border.count { (it ushr 24) < 32 } > border.size / 2
        val out = ByteArray(argb.size)
        var sum = 0L
        if (transparentBorder) {
            for (i in argb.indices) {
                val a = argb[i] ushr 24
                out[i] = a.toByte(); sum += a
            }
            sum = knockOutPlate(argb, out) ?: if (facets) cutFacets(argb, out, w, h) else sum
        } else {
            val br = median(border) { (it shr 16) and 0xFF }
            val bg = median(border) { (it shr 8) and 0xFF }
            val bb = median(border) { it and 0xFF }
            for (i in argb.indices) {
                val p = argb[i]
                val a = p ushr 24
                val d = maxOf(
                    kotlin.math.abs(((p shr 16) and 0xFF) - br),
                    kotlin.math.abs(((p shr 8) and 0xFF) - bg),
                    kotlin.math.abs((p and 0xFF) - bb),
                )
                val ramp = when {
                    d <= RAMP_START -> 0
                    d >= RAMP_END -> 255
                    else -> (d - RAMP_START) * 255 / (RAMP_END - RAMP_START)
                }
                val m = ramp * a / 255
                out[i] = m.toByte(); sum += m
            }
        }
        val coverage = sum.toFloat() / (255f * argb.size)
        if (coverage < MIN_COVERAGE || coverage > MAX_COVERAGE) return null
        // Photographic/gradient artwork separates into mostly mid-grey: not a logo. Clean logos are mostly
        // solid with anti-aliased edges. (Alpha-defined artwork is exempt: its alpha is authored.)
        if (!transparentBorder) {
            var inked = 0; var mid = 0
            for (b in out) { val v = b.toInt() and 0xFF; if (v > 24) { inked++; if (v in 48..207) mid++ } }
            if (inked > 0 && mid > inked * MAX_MIDTONE) return null
        }
        return out
    }

    private fun borderPixels(p: IntArray, w: Int, h: Int): IntArray {
        val out = IntArray(2 * w + 2 * (h - 2))
        var k = 0
        for (x in 0 until w) { out[k++] = p[x]; out[k++] = p[(h - 1) * w + x] }
        for (y in 1 until h - 1) { out[k++] = p[y * w]; out[k++] = p[y * w + w - 1] }
        return out
    }

    private inline fun median(values: IntArray, channel: (Int) -> Int): Int {
        val hist = IntArray(256)
        for (v in values) hist[channel(v)]++
        var seen = 0
        val half = values.size / 2
        for (i in 0..255) { seen += hist[i]; if (seen > half) return i }
        return 255
    }

    /**
     * Multicolour symbols built from flat facets (e.g. a four-colour triangle) merge into one solid shape as an
     * alpha mask. Separate the facets with thin gaps where neighbouring opaque colours differ strongly, the way
     * official monochrome icons do. The outline is untouched; only interior boundaries are cut. Per-package
     * opt-in ([ArtOverride.facets]), not applied generally.
     */
    internal fun cutFacets(argb: IntArray, out: ByteArray, w: Int, h: Int): Long {
        // Compare pixels a few apart: upscaled artwork blurs facet boundaries over 2–3 px.
        val step = maxOf(2, w / 56)
        val gap = maxOf(2, w / 64)
        val edge = BooleanArray(argb.size)
        fun opaque(p: Int) = (p ushr 24) >= 200
        fun differs(p: Int, q: Int) = maxOf(
            kotlin.math.abs(((p shr 16) and 0xFF) - ((q shr 16) and 0xFF)),
            kotlin.math.abs(((p shr 8) and 0xFF) - ((q shr 8) and 0xFF)),
            kotlin.math.abs((p and 0xFF) - (q and 0xFF)),
        ) >= FACET_CONTRAST
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val p = argb[i]
            if (!opaque(p)) continue
            if (x + step < w && opaque(argb[i + step]) && differs(p, argb[i + step])) edge[i] = true
            if (y + step < h && opaque(argb[i + step * w]) && differs(p, argb[i + step * w])) edge[i] = true
        }
        for (y in 0 until h) for (x in 0 until w) {
            if (!edge[y * w + x]) continue
            for (yy in maxOf(0, y - gap / 2)..minOf(h - 1, y + gap / 2 + step / 2))
                for (xx in maxOf(0, x - gap / 2)..minOf(w - 1, x + gap / 2 + step / 2)) out[yy * w + xx] = 0
        }
        var sum = 0L
        for (b in out) sum += b.toInt() and 0xFF
        return sum
    }

    private const val FACET_CONTRAST = 56

    /**
     * A symbol drawn as one dominant colour "plate" with a contrasting interior (e.g. a play triangle) would
     * otherwise become a solid blob. Keep the plate and cut the interior out, like official monochrome icons.
     * Returns the new mask sum, or null when the artwork is not plate-like (single colour, multicolour).
     */
    private fun knockOutPlate(argb: IntArray, out: ByteArray): Long? {
        val hist = IntArray(4096)
        var opaque = 0
        for (p in argb) {
            if ((p ushr 24) < 200) continue
            opaque++
            hist[(((p shr 20) and 0xF) shl 8) or (((p shr 12) and 0xF) shl 4) or ((p shr 4) and 0xF)]++
        }
        if (opaque == 0) return null
        var key = 0
        for (k in hist.indices) if (hist[k] > hist[key]) key = k
        if (hist[key] < opaque / 2) return null
        val pr = ((key shr 8) and 0xF) * 16 + 8
        val pg = ((key shr 4) and 0xF) * 16 + 8
        val pb = (key and 0xF) * 16 + 8
        fun diff(p: Int) = maxOf(
            kotlin.math.abs(((p shr 16) and 0xFF) - pr),
            kotlin.math.abs(((p shr 8) and 0xFF) - pg),
            kotlin.math.abs((p and 0xFF) - pb),
        )
        var contrast = 0
        for (p in argb) if ((p ushr 24) >= 200 && diff(p) >= RAMP_END) contrast++
        if (contrast < opaque * 3 / 100) return null
        var sum = 0L
        for (i in argb.indices) {
            val p = argb[i]
            val a = p ushr 24
            val d = diff(p)
            val keep = when {
                d <= RAMP_START -> 255
                d >= RAMP_END -> 0
                else -> 255 - (d - RAMP_START) * 255 / (RAMP_END - RAMP_START)
            }
            val m = keep * a / 255
            out[i] = m.toByte(); sum += m
        }
        return sum
    }
}
