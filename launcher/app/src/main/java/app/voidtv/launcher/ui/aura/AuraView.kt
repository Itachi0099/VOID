package app.voidtv.launcher.ui.aura

import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.util.AttributeSet
import android.view.Choreographer
import android.view.View
import app.voidtv.launcher.core.aura.AuraConfig
import app.voidtv.launcher.core.aura.AuraMath
import app.voidtv.launcher.core.aura.AuraPalette
import app.voidtv.launcher.core.aura.AuraSurface

/**
 * Ambient edge light for VOID's own screen. Native Canvas only; draws only inside an edge band (10% of the short side,
 * fading to transparent towards the centre) at no more than [AuraMath.MAX_ALPHA] opacity.
 *
 * - AURA: soft gradients on all four edges with slow breathing.
 * - WAVE: a dim AURA band plus one glow per palette colour travelling around the perimeter.
 * - MINIMAL: a 2 dp border, colour swept around the screen, breathing barely.
 *
 * Cost model: shaders are built only on size / palette / mode change. A frame sets Paint alphas and issues at most
 * 4 paths + 4 ovals (+ the same again for ~600 ms during a palette cross-fade); it allocates nothing. Frames are
 * scheduled at the configured fps through Choreographer (not every vsync), paced from vsync frame time ([AuraPacer]),
 * and only while running, visible, animated and intensity > 0. Stopped: no callbacks, no invalidation (the last frame stays as drawn). Hide the view or call
 * [release] to remove it.
 *
 * Purely decorative: not focusable, hidden from accessibility.
 */
class AuraView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs), AuraSurface {

    /** Animation time source; replace in tests. */
    var clock: AuraClock = AuraClock.SYSTEM

    private val renderer = AuraRenderer { clock }

    private var running = false

    private var framePending = false
    private val choreographer: Choreographer by lazy { Choreographer.getInstance() }
    private var frameListener: (() -> Unit)? = null
    private val pacer = AuraPacer()
    private val frameCallback = Choreographer.FrameCallback { frameTimeNanos ->
        framePending = false
        pacer.onFrame(frameTimeNanos)
        if (running) { frameListener?.invoke(); invalidate() }
    }

    override fun setFrameListener(listener: (() -> Unit)?): Boolean { frameListener = listener; return true }

    /** Frames requested so far (diagnostics / tests). */
    internal var frameRequests = 0; private set
    internal val hasPendingFrame: Boolean get() = framePending

    init {
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setWillNotDraw(false)
    }

    override val isRunning: Boolean get() = running

    override fun setConfig(config: AuraConfig) {
        if (!renderer.setConfig(config)) return
        if (config.reducedMotion) cancelFrame()
        if (running) invalidate()
    }

    override fun setPalette(palette: AuraPalette, animate: Boolean) {
        if (!renderer.setPalette(palette, animate, running)) return
        if (running) invalidate()
    }

    override fun flare() {
        if (renderer.flare(running)) invalidate()
    }

    override fun start() {
        if (running) return
        running = true
        pacer.reset()
        renderer.onStart()
        invalidate()
    }

    override fun stop() {
        if (!running) return
        running = false
        cancelFrame()
        pacer.reset()
        renderer.onStop()
    }

    override fun release() {
        stop()
        renderer.release()
        invalidate()   // one redraw that draws nothing, so no stale band remains
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        renderer.resize(w, h, resources.displayMetrics.density, rebuildNow = running)
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (renderer.draw(canvas, running)) scheduleFrame()
    }

    private fun scheduleFrame() {
        if (framePending || !isAttachedToWindow) return
        framePending = true
        frameRequests++
        choreographer.postFrameCallbackDelayed(frameCallback, pacer.delayMs(renderer.config.fps, SystemClock.uptimeMillis()))
    }

    private fun cancelFrame() {
        if (!framePending) return
        framePending = false
        choreographer.removeFrameCallback(frameCallback)
    }
}
