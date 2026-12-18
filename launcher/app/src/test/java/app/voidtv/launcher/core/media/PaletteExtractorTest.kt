package app.voidtv.launcher.core.media

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteExtractorTest {
    private val hsv = FloatArray(3)
    private fun px(r: Int, g: Int, b: Int, a: Int = 255) = (a shl 24) or (r shl 16) or (g shl 8) or b

    @Test fun deterministic() {
        val p = IntArray(576) { px(200, (it * 7) % 256, (it * 13) % 256) }
        assertArrayEquals(PaletteExtractor.extract(p).colors, PaletteExtractor.extract(p.copyOf()).colors)
    }

    @Test fun emptyAndGreyAndTransparentFallBack() {
        assertEquals(PaletteExtractor.FALLBACK, PaletteExtractor.extract(IntArray(0)))
        assertEquals(PaletteExtractor.FALLBACK, PaletteExtractor.extract(IntArray(100) { px(128, 128, 128) }))
        assertEquals(PaletteExtractor.FALLBACK, PaletteExtractor.extract(IntArray(100) { px(255, 0, 0, 0) }))
    }

    @Test fun clampsToQuietValues() {
        val pal = PaletteExtractor.extract(IntArray(100) { px(255, 0, 0) })
        assertTrue(pal.colors.size in 2..4)
        for (c in pal.colors) {
            assertEquals(0xFF, c ushr 24)
            PaletteExtractor.rgbToHsv((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF, hsv)
            assertTrue("sat ${hsv[1]}", hsv[1] <= PaletteExtractor.MAX_SAT + 0.01f)
            assertTrue("val ${hsv[2]}", hsv[2] <= PaletteExtractor.MAX_VAL + 0.01f)
        }
    }

    @Test fun dominantFollowsArtHue() {
        val pal = PaletteExtractor.extract(IntArray(100) { px(20, 40, 220) })
        val c = pal.colors[0]
        PaletteExtractor.rgbToHsv((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF, hsv)
        assertTrue("hue ${hsv[0]}", hsv[0] in 200f..250f)
    }

    @Test fun darkSwatchIsDark() {
        val c = PaletteExtractor.extract(IntArray(100) { px(30, 200, 90) }).colors[2]
        PaletteExtractor.rgbToHsv((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF, hsv)
        assertTrue(hsv[2] <= PaletteExtractor.MAX_DARK_VAL + 0.01f)
    }
}

/** Extreme artwork inputs (synthetic). */
class PaletteExtractorExtremesTest {
    private fun px(r: Int, g: Int, b: Int, a: Int = 255) = (a shl 24) or (r shl 16) or (g shl 8) or b
    private fun assertQuiet(p: app.voidtv.launcher.core.aura.AuraPalette) {
        val hsv = FloatArray(3)
        for (c in p.colors) {
            assertEquals(0xFF, c ushr 24)
            PaletteExtractor.rgbToHsv((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF, hsv)
            assertTrue(hsv[1] <= PaletteExtractor.MAX_SAT + 0.01f)
            assertTrue(hsv[2] <= PaletteExtractor.MAX_VAL + 0.01f)
        }
    }

    @Test fun allWhiteAndAllBlackFallBack() {
        assertEquals(PaletteExtractor.FALLBACK, PaletteExtractor.extract(IntArray(576) { px(255, 255, 255) }))
        assertEquals(PaletteExtractor.FALLBACK, PaletteExtractor.extract(IntArray(576) { px(0, 0, 0) }))
    }

    @Test fun singleChromaticPixelInGreyFallsBack() {
        val a = IntArray(576) { px(128, 128, 128) }; a[0] = px(255, 0, 0)
        assertEquals(PaletteExtractor.FALLBACK, PaletteExtractor.extract(a))
    }

    @Test fun singlePixelAndHalfAlphaBoundary() {
        assertQuiet(PaletteExtractor.extract(intArrayOf(px(255, 0, 0))))
        assertEquals(PaletteExtractor.FALLBACK, PaletteExtractor.extract(IntArray(10) { px(255, 0, 0, 127) }))
        assertTrue(PaletteExtractor.extract(IntArray(10) { px(255, 0, 0, 128) }) !== PaletteExtractor.FALLBACK)
    }

    @Test fun pureSaturatedPrimariesStayQuiet() {
        for ((r, g, b) in listOf(Triple(255, 0, 0), Triple(0, 255, 0), Triple(0, 0, 255), Triple(255, 255, 0), Triple(255, 0, 255)))
            assertQuiet(PaletteExtractor.extract(IntArray(576) { px(r, g, b) }))
    }

    @Test fun twoHueArtYieldsDistinctDominantAndVibrant() {
        val a = IntArray(576) { if (it % 3 == 0) px(220, 30, 30) else px(30, 40, 220) }
        val p = PaletteExtractor.extract(a)
        assertQuiet(p)
        assertTrue(p.colors[0] != p.colors[1])
    }

    @Test fun nearBlackNoiseAndLargeInputDoNotThrow() {
        assertEquals(PaletteExtractor.FALLBACK, PaletteExtractor.extract(IntArray(576) { px(it % 8, 0, 0) }))
        assertQuiet(PaletteExtractor.extract(IntArray(100_000) { px(it % 256, (it / 7) % 256, (it / 13) % 256) }))
    }
}
