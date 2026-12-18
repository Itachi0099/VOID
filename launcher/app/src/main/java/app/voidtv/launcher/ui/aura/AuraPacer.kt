package app.voidtv.launcher.ui.aura

import app.voidtv.launcher.core.aura.AuraMath

/**
 * Frame pacing for ambient Aura frames, anchored to Choreographer frame (vsync) time.
 *
 * The next frame is due at `anchor + interval`, where `anchor` is the frame time of the last Aura frame callback, not
 * the moment the frame finished drawing. The callback is posted [HALF_VSYNC_MS] early so it lands on the vsync nearest
 * the due time: at 60 Hz and 15 fps every frame is exactly 4 vsyncs apart. Measuring the delay from the end of onDraw
 * (the previous approach) added the draw latency to every cycle and slipped to 5 vsyncs (≈12–14 fps) whenever the frame
 * was slow to draw. A late frame moves the anchor with it, so there is never a catch-up burst. Allocation-free.
 */
internal class AuraPacer {
    private var anchorMs = NONE

    /** Frame time of the Aura frame callback that is about to draw ([System.nanoTime] base, as Choreographer gives it). */
    fun onFrame(frameTimeNanos: Long) { anchorMs = frameTimeNanos / NANOS_PER_MS }

    /** Forget the anchor (stopped / restarted): the first frame after a reset is one interval from now. */
    fun reset() { anchorMs = NONE }

    /**
     * Delay to pass to `Choreographer.postFrameCallbackDelayed` from [nowMs] (SystemClock.uptimeMillis, same clock as
     * the frame time) so the next frame lands on the vsync nearest `anchor + interval`. Never negative.
     */
    fun delayMs(fps: Int, nowMs: Long): Long {
        val base = if (anchorMs == NONE) nowMs else anchorMs
        return (base + AuraMath.frameIntervalMs(fps) - HALF_VSYNC_MS - nowMs).coerceAtLeast(0L)
    }

    companion object {
        private const val NONE = Long.MIN_VALUE
        private const val NANOS_PER_MS = 1_000_000L
        /** Half a 60 Hz vsync period: the callback runs on the first vsync after its due time. */
        const val HALF_VSYNC_MS = 8L
    }
}
