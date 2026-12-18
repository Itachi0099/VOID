package app.voidtv.launcher.core.aura

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** STAGE profile (Now Playing only): bounded, and HOME defaults untouched. */
class AuraStageTest {
    private val eps = 1e-4f

    @Test fun defaultProfileIsHomeAndHomeConstantsAreUnchanged() {
        assertEquals(AuraProfile.HOME, AuraConfig().profile)
        assertEquals(0.45f, AuraMath.MAX_ALPHA, eps)
        assertEquals(0.10f, AuraMath.BAND_FRACTION, eps)
        assertEquals(0.27f, AuraMath.alphaFor(0.6f), eps)
        assertEquals(72f, AuraMath.bandPx(1280, 720, 36f), eps)   // default fraction = Home's
    }

    @Test fun stageAlphaIsBrighterThanHomeAndNeverAboveTheCap() {
        assertTrue(AuraMath.stageAlphaFor(0.6f) > AuraMath.alphaFor(0.6f))
        assertEquals(0f, AuraMath.stageAlphaFor(0f, 1f), eps)
        assertEquals(0f, AuraMath.stageAlphaFor(-1f, 1f), eps)
        var i = 0f
        while (i <= 1.5f) {
            var f = -0.5f
            while (f <= 1.5f) {
                val a = AuraMath.stageAlphaFor(i, f)
                assertTrue("i=$i f=$f a=$a", a in 0f..AuraMath.STAGE_ALPHA_CAP)
                f += 0.25f
            }
            i += 0.05f
        }
        assertTrue(AuraMath.STAGE_ALPHA_CAP <= 0.8f)
        // The user's intensity is a multiplier on the stage baseline.
        assertEquals(0.5f * AuraMath.STAGE_MAX_ALPHA, AuraMath.stageAlphaFor(0.5f), eps)
        // A flare lifts it.
        assertTrue(AuraMath.stageAlphaFor(0.6f, 1f) > AuraMath.stageAlphaFor(0.6f, 0f))
    }

    @Test fun flareDecaysToZeroOverItsDuration() {
        assertEquals(1f, AuraMath.flare(0L), eps)
        assertEquals(0f, AuraMath.flare(-1L), eps)
        assertEquals(0f, AuraMath.flare(AuraMath.FLARE_MS), eps)
        assertEquals(0f, AuraMath.flare(10_000L), eps)
        var last = 2f
        for (t in 0L until AuraMath.FLARE_MS step 100L) {
            val f = AuraMath.flare(t)
            assertTrue(f < last); last = f
        }
    }

    @Test fun stageBandIsDeeperButBounded() {
        assertEquals(122.4f, AuraMath.bandPx(1280, 720, 36f, AuraMath.STAGE_BAND_FRACTION), 0.01f)
        assertEquals(30f, AuraMath.bandPx(400, 120, 50f, AuraMath.STAGE_BAND_FRACTION), eps)   // ≤ quarter of short side
    }

    private fun hsv(c: Int): FloatArray {
        val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
        val mx = maxOf(r, g, b); val mn = minOf(r, g, b)
        return floatArrayOf(if (mx == 0) 0f else (mx - mn).toFloat() / mx, mx / 255f)
    }

    @Test fun stageColoursAreRicherButClamped() {
        for (p in AuraPalettes.ALL) for (c in p.colors) {
            val s = AuraMath.stageColor(c)
            assertEquals(0xFF, s ushr 24)
            val (s0, v0) = hsv(c).let { it[0] to it[1] }
            val (s1, v1) = hsv(s).let { it[0] to it[1] }
            assertTrue("sat ${p.name}", s1 <= AuraMath.STAGE_MAX_SAT + 0.01f)
            assertTrue("val ${p.name}", v1 <= AuraMath.STAGE_MAX_VAL + 0.01f && v1 >= AuraMath.STAGE_MIN_VAL - 0.01f)
            assertTrue("sat not lowered ${p.name}", s1 >= minOf(s0, AuraMath.STAGE_MAX_SAT) - 0.02f)
            assertTrue("val not lowered ${p.name}", v1 >= minOf(v0, AuraMath.STAGE_MAX_VAL) - 0.01f)
        }
        // Grey stays grey; extremes stay in range.
        val g = AuraMath.stageColor(0xFF808080.toInt())
        assertEquals((g shr 16) and 0xFF, g and 0xFF)
        assertEquals((g shr 8) and 0xFF, g and 0xFF)
        AuraMath.stageColor(0xFF000000.toInt()); AuraMath.stageColor(0xFFFFFFFF.toInt()); AuraMath.stageColor(0xFFFF0000.toInt())
    }

    @Test fun stagePaletteKeepsSizeAndName() {
        for (p in AuraPalettes.ALL) {
            val s = AuraPalettes.stage(p)
            assertEquals(p.colors.size, s.colors.size)
            assertEquals(p.name, s.name)
        }
        // Hue preserved: Ember's strongest colour stays warm (red channel dominant).
        val e = AuraPalettes.stage(AuraPalettes.EMBER).colors[0]
        assertTrue(((e shr 16) and 0xFF) > (e and 0xFF))
    }
}
