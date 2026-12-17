package app.voidtv.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MonoMaskTest {
    private val w = 40
    private val h = 20

    private fun image(bg: Int, fg: Int, logo: (Int, Int) -> Boolean) =
        IntArray(w * h) { i -> if (logo(i % w, i / w)) fg else bg }

    private fun Byte.u() = toInt() and 0xFF

    @Test fun logoOnSolidBackgroundBecomesOpaqueMask() {
        val px = image(0xFFFFFFFF.toInt(), 0xFFFF0000.toInt()) { x, y -> x in 10..29 && y in 5..14 }
        val m = MonoMask.compute(px, w, h)
        assertNotNull(m); m!!
        assertEquals(255, m[7 * w + 15].u())   // logo
        assertEquals(0, m[1 * w + 1].u())      // background
    }

    @Test fun darkBackgroundWithLightLogoWorksToo() {
        val px = image(0xFF000000.toInt(), 0xFFFFFFFF.toInt()) { x, y -> x in 5..34 && y in 8..11 }
        val m = MonoMask.compute(px, w, h)!!
        assertEquals(255, m[9 * w + 20].u())
        assertEquals(0, m[0].u())
    }

    @Test fun transparentBackgroundUsesAlpha() {
        val px = image(0x00000000, 0x80FFFFFF.toInt()) { x, y -> x in 10..29 && y in 5..14 }
        val m = MonoMask.compute(px, w, h)!!
        assertEquals(0x80, m[7 * w + 15].u())
        assertEquals(0, m[0].u())
    }

    @Test fun plateSymbolKeepsItsInteriorAsAHole() {
        // Red plate with a white "triangle" block on a transparent background (like a play-button symbol).
        val px = IntArray(w * h) { i -> val x = i % w; val y = i / w
            when {
                x in 16..23 && y in 7..12 -> 0xFFFFFFFF.toInt()
                x in 6..33 && y in 3..16 -> 0xFFFF0000.toInt()
                else -> 0
            } }
        val m = MonoMask.compute(px, w, h)!!
        assertEquals(255, m[4 * w + 8].u())   // plate kept
        assertEquals(0, m[9 * w + 20].u())    // interior cut out
        assertEquals(0, m[0].u())             // background
    }

    @Test fun gradientArtIsRejected() {
        // Soft grey ramp (like a photographic banner) on an opaque frame: separates into mid-tones, so it is not a logo.
        val px = IntArray(w * h) { i -> val x = i % w; val y = i / w
            if (x == 0 || y == 0 || x == w - 1 || y == h - 1) 0xFF000000.toInt()
            else { val g = (x * 110 / w); (0xFF shl 24) or (g shl 16) or (g shl 8) or g } }
        assertNull(MonoMask.compute(px, w, h))
    }

    @Test fun nearlyEmptyOrSolidArtIsRejected() {
        assertNull(MonoMask.compute(IntArray(w * h) { 0xFF202020.toInt() }, w, h))
        // Logo covering everything except the border → >80 % coverage → rejected.
        val solid = image(0xFFFFFFFF.toInt(), 0xFF000000.toInt()) { x, y -> x in 1 until w - 1 && y in 1 until h - 1 }
        assertNull(MonoMask.compute(solid, w, h))
    }
}
