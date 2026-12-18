package app.voidtv.launcher.core.aura

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuraMathTest {
    private val eps = 1e-4f

    @Test fun lerpArgbBlendsPerChannelAndClamps() {
        val a = 0xFF000000.toInt(); val b = 0xFFFFFFFF.toInt()
        assertEquals(a, AuraMath.lerpArgb(a, b, -1f))
        assertEquals(b, AuraMath.lerpArgb(a, b, 2f))
        assertEquals(0xFF808080.toInt(), AuraMath.lerpArgb(a, b, 0.5f))
        assertEquals(0x80FF0000.toInt(), AuraMath.lerpArgb(0x00FF0000, 0xFFFF0000.toInt(), 0.5f))
    }

    @Test fun alphaIsCappedAndZeroIntensityDrawsNothing() {
        assertEquals(0f, AuraMath.alphaFor(0f), eps)
        assertEquals(0f, AuraMath.alphaFor(-0.2f), eps)
        assertEquals(AuraMath.MAX_ALPHA, AuraMath.alphaFor(1f), eps)
        assertEquals(AuraMath.MAX_ALPHA, AuraMath.alphaFor(5f), eps)
        assertTrue(AuraMath.MAX_ALPHA <= 0.45f)
        assertEquals(0, AuraMath.alpha255(0f))
        assertEquals(115, AuraMath.alpha255(AuraMath.MAX_ALPHA))
        assertEquals(255, AuraMath.alpha255(3f))
    }

    @Test fun overAlphaKeepsStackAtOrBelowTotal() {
        val total = AuraMath.MAX_ALPHA
        for (under in floatArrayOf(0f, 0.05f, 0.1575f, 0.3f, 0.45f, 0.6f)) {
            val over = AuraMath.overAlpha(total, under)
            val stacked = under + over * (1f - under)
            assertTrue("under=$under", stacked <= maxOf(total, under) + eps)
            if (under < total) assertEquals(total, stacked, eps)
        }
    }

    @Test fun frameIntervalFollowsClampedFps() {
        assertEquals(50L, AuraMath.frameIntervalMs(20))
        assertEquals(67L, AuraMath.frameIntervalMs(15))
        assertEquals(42L, AuraMath.frameIntervalMs(24))
        assertEquals(67L, AuraMath.frameIntervalMs(1))
        assertEquals(42L, AuraMath.frameIntervalMs(120))
    }

    @Test fun phaseUsesElapsedTimeTimesSpeedSoFrameDropsDoNotChangeSpeed() {
        var smooth = 0f
        repeat(20) { smooth = AuraMath.advancePhase(smooth, 50L, 1f, 10_000L) }
        val dropped = AuraMath.advancePhase(0f, 1_000L, 1f, 10_000L)
        assertEquals(0.1f, smooth, eps)
        assertEquals(smooth, dropped, eps)
        assertEquals(0.2f, AuraMath.advancePhase(0f, 1_000L, 2f, 10_000L), eps)
        assertEquals(0.05f, AuraMath.advancePhase(0f, 1_000L, 0.5f, 10_000L), eps)
    }

    @Test fun phaseWrapsAndIgnoresNonPositiveDelta() {
        assertEquals(0.25f, AuraMath.advancePhase(0.75f, 5_000L, 1f, 10_000L), eps)
        assertEquals(0.5f, AuraMath.advancePhase(0.5f, 35_000L, 2f, 10_000L), eps)  // 7 turns
        assertEquals(0.3f, AuraMath.advancePhase(0.3f, 0L, 1f, 10_000L), eps)
        assertEquals(0.3f, AuraMath.advancePhase(0.3f, -500L, 1f, 10_000L), eps)
        val p = AuraMath.advancePhase(0.999f, 1L, 1f, 1_000_000L)
        assertTrue(p in 0f..1f && p < 1f)
    }

    @Test fun crossFadeIsEasedAndClamped() {
        assertEquals(0f, AuraMath.crossFade(-10L, 600L), eps)
        assertEquals(0f, AuraMath.crossFade(0L, 600L), eps)
        assertEquals(0.5f, AuraMath.crossFade(300L, 600L), eps)
        assertEquals(1f, AuraMath.crossFade(600L, 600L), eps)
        assertEquals(1f, AuraMath.crossFade(10_000L, 600L), eps)
        assertEquals(1f, AuraMath.crossFade(5L, 0L), eps)
        assertTrue(AuraMath.crossFade(100L, 600L) < 100f / 600f)   // eased in
    }

    @Test fun breathStaysWithinDepth() {
        assertEquals(1f, AuraMath.breath(0f, 0.3f), eps)
        assertEquals(0.7f, AuraMath.breath(0.5f, 0.3f), eps)
        assertEquals(1f, AuraMath.breath(1f, 0.3f), eps)
        for (i in 0..100) {
            val b = AuraMath.breath(i / 100f, 0.3f)
            assertTrue(b in 0.7f - eps..1f + eps)
        }
    }

    @Test fun bandIsTenPercentOfShortSideWithLimits() {
        assertEquals(72f, AuraMath.bandPx(1280, 720, 36f), eps)
        assertEquals(54f, AuraMath.bandPx(960, 540, 24f), eps)
        assertEquals(30f, AuraMath.bandPx(400, 120, 50f), eps)   // never more than a quarter
        assertEquals(0f, AuraMath.bandPx(0, 720, 36f), eps)
    }

    @Test fun perimeterPointWalksClockwise() {
        val out = FloatArray(4)
        val w = 100f; val h = 50f   // perimeter 300
        AuraMath.perimeterPoint(0f, w, h, out); assertPoint(out, 0f, 0f, 0f, 0f)
        AuraMath.perimeterPoint(50f / 300f, w, h, out); assertPoint(out, 50f, 0f, 0f, 50f)
        AuraMath.perimeterPoint(110f / 300f, w, h, out); assertPoint(out, 100f, 10f, 90f, 10f)
        AuraMath.perimeterPoint(180f / 300f, w, h, out); assertPoint(out, 70f, 50f, 0f, 30f)
        AuraMath.perimeterPoint(280f / 300f, w, h, out); assertPoint(out, 0f, 20f, 90f, 20f)
        AuraMath.perimeterPoint(1f + 50f / 300f, w, h, out); assertPoint(out, 50f, 0f, 0f, 50f)
        AuraMath.perimeterPoint(-250f / 300f, w, h, out); assertPoint(out, 50f, 0f, 0f, 50f)
    }

    @Test fun blobIsRoundAtCornersAndStretchedAlongEdges() {
        assertEquals(1f, AuraMath.blobStretch(0f, 10f, 5f), eps)
        assertEquals(3f, AuraMath.blobStretch(25f, 10f, 5f), eps)
        assertEquals(5f, AuraMath.blobStretch(500f, 10f, 5f), eps)
        assertEquals(1f, AuraMath.blobStretch(500f, 0f, 5f), eps)
    }

    private fun assertPoint(out: FloatArray, x: Float, y: Float, angle: Float, corner: Float) {
        assertEquals(x, out[0], 0.01f); assertEquals(y, out[1], 0.01f)
        assertEquals(angle, out[2], eps); assertEquals(corner, out[3], 0.01f)
    }
}
