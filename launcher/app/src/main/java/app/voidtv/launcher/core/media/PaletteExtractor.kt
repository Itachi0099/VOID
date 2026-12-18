package app.voidtv.launcher.core.media

import app.voidtv.launcher.core.aura.AuraPalette
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin colour extraction for Aura. Input: ARGB pixels (caller downsamples to at most 24x24).
 * Output: a quiet 3-colour palette (dominant, vibrant, dark), always opaque. Deterministic: same pixels, same palette.
 * Values are clamped so VOID's monochrome stays the hero: saturation <= [MAX_SAT], brightness <= [MAX_VAL].
 */
object PaletteExtractor {
    const val MAX_SAT = 0.6f
    const val MAX_VAL = 0.6f
    const val MAX_DARK_VAL = 0.18f
    private const val MIN_CHROMA_SAT = 0.15f      // below this a pixel counts as grey
    private const val MIN_CHROMA_VAL = 0.12f      // near-black has no usable hue
    private const val MIN_CHROMATIC_SHARE = 0.08f // else the art is "grey" -> fallback

    private const val HUE_BUCKETS = 12
    private const val SAT_BUCKETS = 3
    private const val VAL_BUCKETS = 3

    /** Neutral cool-grey fallback (grey / empty / transparent art). */
    val FALLBACK = AuraPalette(intArrayOf(0xFF3A3F47.toInt(), 0xFF4A5060.toInt(), 0xFF101216.toInt()), "fallback")

    private class Bucket { var n = 0; var h = 0.0; var s = 0.0; var v = 0.0 }

    fun extract(pixels: IntArray): AuraPalette {
        val buckets = arrayOfNulls<Bucket>(HUE_BUCKETS * SAT_BUCKETS * VAL_BUCKETS)
        var opaque = 0
        var chromatic = 0
        val hsv = FloatArray(3)
        for (p in pixels) {
            if ((p ushr 24) < 128) continue
            opaque++
            rgbToHsv((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF, hsv)
            if (hsv[1] < MIN_CHROMA_SAT || hsv[2] < MIN_CHROMA_VAL) continue
            chromatic++
            val hb = min((hsv[0] / 360f * HUE_BUCKETS).toInt(), HUE_BUCKETS - 1)
            val sb = min((hsv[1] * SAT_BUCKETS).toInt(), SAT_BUCKETS - 1)
            val vb = min((hsv[2] * VAL_BUCKETS).toInt(), VAL_BUCKETS - 1)
            val key = (hb * SAT_BUCKETS + sb) * VAL_BUCKETS + vb
            val b = buckets[key] ?: Bucket().also { buckets[key] = it }
            b.n++; b.h += hsv[0]; b.s += hsv[1]; b.v += hsv[2]
        }
        if (opaque == 0 || chromatic.toFloat() / opaque < MIN_CHROMATIC_SHARE) return FALLBACK

        // Dominant: most populated bucket (lowest key wins ties). Vibrant: best count * sat * val, preferring another hue.
        var domKey = -1
        for (k in buckets.indices) { val b = buckets[k] ?: continue; if (domKey < 0 || b.n > buckets[domKey]!!.n) domKey = k }
        val dom = buckets[domKey]!!
        val domHue = dom.h / dom.n
        var vibKey = -1
        var vibScore = -1.0
        for (k in buckets.indices) {
            val b = buckets[k] ?: continue
            val hue = b.h / b.n
            val dist = hueDistance(hue, domHue)
            val score = b.n * (b.s / b.n) * (b.v / b.n) * (if (dist >= 30f) 1.0 else 0.4)
            if (score > vibScore) { vibScore = score; vibKey = k }
        }
        val vib = buckets[vibKey]!!

        val dominant = argb(domHue.toFloat(), (dom.s / dom.n).toFloat().coerceIn(0.18f, MAX_SAT), (dom.v / dom.n).toFloat().coerceIn(0.28f, MAX_VAL))
        val vibrant = argb((vib.h / vib.n).toFloat(), (vib.s / vib.n).toFloat().coerceIn(0.25f, MAX_SAT), (vib.v / vib.n).toFloat().coerceIn(0.35f, MAX_VAL))
        val dark = argb(domHue.toFloat(), min((dom.s / dom.n).toFloat(), 0.45f), MAX_DARK_VAL)
        return AuraPalette(intArrayOf(dominant, vibrant, dark), "art")
    }

    private fun hueDistance(a: Double, b: Double): Float { val d = abs(a - b).toFloat(); return min(d, 360f - d) }

    internal fun rgbToHsv(r: Int, g: Int, b: Int, out: FloatArray) {
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val d = (mx - mn).toFloat()
        out[2] = mx / 255f
        out[1] = if (mx == 0) 0f else d / mx
        out[0] = when {
            d == 0f -> 0f
            mx == r -> 60f * (((g - b) / d + 6f) % 6f)
            mx == g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }
    }

    internal fun argb(h: Float, s: Float, v: Float): Int {
        val c = v * s
        val hp = (h % 360f) / 60f
        val x = c * (1f - abs(hp % 2f - 1f))
        val (r1, g1, b1) = when (hp.toInt()) {
            0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x)
        }
        val m = v - c
        fun ch(f: Float) = ((f + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r1) shl 16) or (ch(g1) shl 8) or ch(b1)
    }
}
