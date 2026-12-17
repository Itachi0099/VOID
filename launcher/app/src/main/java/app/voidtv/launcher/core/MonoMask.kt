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
    private const val RAMP_START = 28
    private const val RAMP_END = 96

    /** @return alpha mask (w*h bytes, 0..255 as unsigned) or null when unusable. */
    fun compute(argb: IntArray, w: Int, h: Int): ByteArray? {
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
        return if (coverage < MIN_COVERAGE || coverage > MAX_COVERAGE) null else out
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
}
