package app.voidtv.launcher.ui.atmosphere

import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import app.voidtv.launcher.core.CinemaPolicy
import app.voidtv.launcher.core.aura.AuraPalette
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.ui.design.Motion

/**
 * Cinema mode (v0.6.0 behaviour, extracted unchanged in v0.8.0): after the configured idle delay on the plain home layer
 * the [chrome] fades out (600 ms) leaving only the clock; the first navigation key only wakes it (180 ms fade-in) and the
 * rest of that key (repeats, UP) is swallowed. One delayed callback while started; no polling and no running animation
 * while faded. Never keeps the screen on ([isAnimating] is always false).
 */
class CinemaScene(
    override val view: View,
    private val chrome: List<View>,
    private val delayMs: () -> Long,
    /** Plain home layer of a focused window (no drawer, menu or reorder); otherwise wait another full period. */
    private val canEnter: () -> Boolean,
    private val motion: () -> Motion,
    private val handler: Handler = Handler(Looper.getMainLooper()),
) : AtmosphereScene {

    private val enterRunnable = Runnable { enter() }
    private var started = false
    var isFaded = false
        private set
    /** Key whose remaining events (repeats and UP) are consumed because its DOWN only woke the interface. */
    private var swallowKey = -1

    override val isAnimating: Boolean get() = false
    override fun bind(playback: PlaybackInfo?) = Unit
    override fun setPalette(palette: AuraPalette, animate: Boolean) = Unit

    override fun start() {
        started = true
        reschedule()
    }

    override fun stop() {
        started = false
        handler.removeCallbacks(enterRunnable)
        exit(animate = false)
    }

    override fun release() = stop()

    /** Re-arm the idle timer (settings changed, or user activity). */
    fun reschedule() {
        handler.removeCallbacks(enterRunnable)
        val ms = delayMs()
        if (ms > 0 && started && !isFaded) handler.postDelayed(enterRunnable, ms)
    }

    /**
     * Explicit entry (remote BLUE shortcut, v0.8.1): fade now, regardless of the idle delay (also when the delay is Off).
     * The caller closes drawer/menu first. Leaves exactly as before: the first navigation key wakes the interface.
     */
    fun enterNow() {
        if (!started || isFaded) return
        handler.removeCallbacks(enterRunnable)
        isFaded = true
        fade(0f, OUT_MS)
    }

    /** Explicit wake (remote RED shortcut on Home): fade the interface back in and re-arm the idle timer. */
    fun wake() {
        if (!isFaded) return
        exit(animate = true)
        reschedule()
    }

    private fun enter() {
        if (!started || isFaded) return
        if (!canEnter()) { reschedule(); return }
        isFaded = true
        fade(0f, OUT_MS)
    }

    private fun exit(animate: Boolean) {
        if (!isFaded) return
        isFaded = false
        fade(1f, if (animate) IN_MS else 0L)
    }

    private fun fade(to: Float, ms: Long) {
        val m = motion()
        for (v in chrome) {
            v.animate().cancel()
            if (ms == 0L || !m.enabled) v.alpha = to
            else v.animate().alpha(to).setDuration(ms).setInterpolator(m.interpolator).start()
        }
    }

    /** @return true when consumed by cinema mode. Non-navigation keys are never consumed. */
    override fun onKey(event: KeyEvent): Boolean {
        if (event.keyCode == swallowKey) {
            if (event.action == KeyEvent.ACTION_UP) swallowKey = -1
            return true
        }
        if (isFaded && CinemaPolicy.wakes(event.keyCode)) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                exit(animate = true)
                swallowKey = event.keyCode
                reschedule()
            }
            return true
        }
        if (event.action == KeyEvent.ACTION_DOWN && !isFaded) reschedule()
        return false
    }

    companion object {
        const val OUT_MS = 600L
        const val IN_MS = 180L
    }
}
