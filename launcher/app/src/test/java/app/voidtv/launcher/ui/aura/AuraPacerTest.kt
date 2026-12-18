package app.voidtv.launcher.ui.aura

import org.junit.Assert.assertEquals
import org.junit.Test

class AuraPacerTest {
    private val vsync = 1000.0 / 60

    /** Choreographer semantics: a delayed callback runs on the first vsync at or after its due time. */
    private fun nextVsyncAtOrAfter(t: Double): Double = kotlin.math.ceil(t / vsync - 1e-9) * vsync

    @Test fun firstFrameAfterResetIsOneIntervalFromNow() {
        val p = AuraPacer()
        assertEquals(67L - AuraPacer.HALF_VSYNC_MS, p.delayMs(15, nowMs = 5_000))
    }

    @Test fun delayIsMeasuredFromFrameTimeNotFromTheEndOfDraw() {
        val p = AuraPacer()
        p.onFrame(10_000L * 1_000_000)
        // onDraw finished 12 ms after the vsync: the delay shrinks by the same 12 ms.
        assertEquals(10_000 + 67 - AuraPacer.HALF_VSYNC_MS - 10_012, p.delayMs(15, nowMs = 10_012))
    }

    @Test fun lateDrawNeverGivesANegativeDelay() {
        val p = AuraPacer()
        p.onFrame(10_000L * 1_000_000)
        assertEquals(0L, p.delayMs(15, nowMs = 10_200))
    }

    @Test fun resetForgetsTheAnchor() {
        val p = AuraPacer()
        p.onFrame(10_000L * 1_000_000)
        p.reset()
        assertEquals(67L - AuraPacer.HALF_VSYNC_MS, p.delayMs(15, nowMs = 20_000))
    }

    /** Simulated 60 Hz: whatever the draw latency (up to 3/4 of a vsync), 15 fps lands exactly every 4 vsyncs. */
    @Test fun holdsFifteenFpsAt60HzDespiteDrawLatency() {
        for (latency in listOf(0.5, 4.0, 9.0, 12.5)) {
            val p = AuraPacer()
            var frame = 600 * vsync
            val times = ArrayList<Double>()
            repeat(60) {
                times += frame
                p.onFrame((frame * 1_000_000).toLong())
                val now = frame + latency
                val due = now.toLong() + p.delayMs(15, now.toLong())
                frame = nextVsyncAtOrAfter(due.toDouble())
            }
            val gaps = times.zipWithNext { a, b -> Math.round((b - a) / vsync) }.toSet()
            assertEquals("latency $latency", setOf(4L), gaps)
        }
    }
}
