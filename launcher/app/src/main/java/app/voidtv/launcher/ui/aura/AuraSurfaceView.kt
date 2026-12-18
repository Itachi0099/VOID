package app.voidtv.launcher.ui.aura

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PorterDuff
import android.graphics.Region
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.view.Choreographer
import android.view.SurfaceHolder
import android.view.SurfaceView
import app.voidtv.launcher.core.aura.AuraConfig
import app.voidtv.launcher.core.aura.AuraPalette
import app.voidtv.launcher.core.aura.AuraSurface

/**
 * EXPERIMENTAL Aura renderer on its own surface (renderer A/B, not the default). Same drawing as [AuraView]
 * ([AuraRenderer]), but frames go to a SurfaceView buffer behind the window, so an Aura frame no longer makes HWUI
 * redraw the whole window (dock tiles, clock).
 *
 * - Z-order: default (behind the window). SurfaceView punches a transparent hole in the window over its bounds, which
 *   removes the window background there; each frame therefore fills the buffer with [backgroundColor] (the theme's
 *   window background) before drawing the band, so the screen looks the same as with [AuraView]. When the view is
 *   INVISIBLE / GONE (Aura off) the surface and the hole are gone and the window background shows as before.
 * - Threading: frames are drawn with [SurfaceHolder.lockHardwareCanvas] on a dedicated "VoidAura" thread, paced by that
 *   thread's Choreographer at the configured fps. The thread exists only while running with a valid surface; [stop],
 *   surface destruction (pause, hide) and [release] quit it. Static frames (stopped, reduced motion) are drawn once on
 *   the caller's thread.
 * - [halfResolution]: buffer at w/2 × h/2, scaled up by the compositor (the band is a soft gradient).
 * - All renderer state is guarded by [lock]; a frame allocates nothing.
 */
@SuppressLint("ViewConstructor") // created only in code by AuraFactory
class AuraSurfaceView(
    context: Context,
    private val halfResolution: Boolean = false,
    /** Opaque fill under the band; must match the window background. */
    private val backgroundColor: Int,
) : SurfaceView(context), AuraSurface, SurfaceHolder.Callback {

    /** Animation time source; replace in tests. */
    @Volatile var clock: AuraClock = AuraClock.SYSTEM

    private val lock = Any()
    private val renderer = AuraRenderer { clock }

    // Guarded by lock.
    private var running = false
    private var surfaceReady = false
    private var bufferW = 0
    private var bufferH = 0

    /** Render loop; created and quit on the main thread only. */
    private var loop: RenderLoop? = null

    /** Frames drawn so far (diagnostics / tests). */
    @Volatile internal var framesDrawn = 0; private set
    internal val hasRenderThread: Boolean get() = loop != null

    init {
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        holder.addCallback(this)
    }

    override val isRunning: Boolean get() = synchronized(lock) { running }

    override fun setConfig(config: AuraConfig) {
        val changed = synchronized(lock) { renderer.setConfig(config) }
        if (changed) requestFrame()
    }

    override fun setPalette(palette: AuraPalette, animate: Boolean) {
        val changed = synchronized(lock) { renderer.setPalette(palette, animate, running) }
        if (changed) requestFrame()
    }

    override fun flare() {
        val changed = synchronized(lock) { renderer.flare(running) }
        if (changed) requestFrame()
    }

    override fun start() {
        synchronized(lock) {
            if (running) return
            running = true
            renderer.onStart()
        }
        ensureThread()
        requestFrame()
    }

    override fun stop() {
        synchronized(lock) {
            if (!running) return
            running = false
            renderer.onStop()
        }
        quitThread()
    }

    override fun release() {
        stop()
        synchronized(lock) { renderer.release() }
        requestFrame()   // one frame with no band, so no stale glow remains
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (halfResolution && w > 0 && h > 0) holder.setFixedSize((w / 2).coerceAtLeast(1), (h / 2).coerceAtLeast(1))
    }

    /**
     * Adds nothing to the window's transparent-region hint. The default marks the whole (full-screen) surface area as
     * transparent and lets only sibling view *bounds* back in, so anything drawn outside its view's bounds (the focused
     * dock tile's scale and ring overflow) was dropped by the compositor. The window stays translucent-format and the
     * hole is still punched, so the surface shows through wherever the window is transparent.
     */
    override fun gatherTransparentRegion(region: Region?): Boolean = true

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    // --- SurfaceHolder.Callback (main thread) ---

    override fun surfaceCreated(holder: SurfaceHolder) = Unit

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        synchronized(lock) {
            surfaceReady = true
            if (width != bufferW || height != bufferH) {
                bufferW = width; bufferH = height
                // Band and stroke are in view dp; scale density with the buffer so geometry matches the full-size view.
                val scale = if (this.width > 0) width.toFloat() / this.width else 1f
                renderer.resize(width, height, resources.displayMetrics.density * scale, rebuildNow = running)
            }
        }
        if (isRunning) ensureThread()
        requestFrame()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        // Holding the lock guarantees no frame is mid-draw on the render thread when this returns.
        synchronized(lock) { surfaceReady = false }
        quitThread()
    }

    // --- frames ---

    private fun ensureThread() {
        if (loop != null) return
        val ready = synchronized(lock) { running && surfaceReady }
        if (ready) loop = RenderLoop()
    }

    private fun quitThread() {
        loop?.quit()
        loop = null
    }

    /** Animated frames go to the render thread; static ones are drawn here, once. */
    private fun requestFrame() {
        val l = loop
        if (l != null) l.request() else drawFrame()
    }

    /**
     * Draws one frame if the surface is valid. Any thread.
     * @return the fps for the next frame if animation should continue, else 0.
     */
    private fun drawFrame(): Int {
        synchronized(lock) {
            if (!surfaceReady) return 0
            val canvas = try {
                holder.lockHardwareCanvas()
            } catch (_: IllegalStateException) {
                null
            } ?: return 0
            var again = false
            try {
                canvas.drawColor(backgroundColor, PorterDuff.Mode.SRC)
                again = renderer.draw(canvas, running)
                framesDrawn++
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
            return if (again) renderer.config.fps else 0
        }
    }

    /** One "VoidAura" HandlerThread, paced by its own Choreographer. All fields below are confined to that thread. */
    private inner class RenderLoop {
        private val thread = HandlerThread("VoidAura", Process.THREAD_PRIORITY_DISPLAY).also { it.start() }
        private val handler = Handler(thread.looper)
        private var choreographer: Choreographer? = null
        private var pending = false
        private val pacer = AuraPacer()
        private val frame = Choreographer.FrameCallback { t -> pending = false; pacer.onFrame(t); step() }
        private val requested = Runnable { if (!pending) step() }

        init {
            handler.post { choreographer = Choreographer.getInstance(); step() }
        }

        fun request() { handler.post(requested) }

        fun quit() {
            handler.removeCallbacksAndMessages(null)
            handler.post { choreographer?.removeFrameCallback(frame); pending = false }
            thread.quitSafely()
        }

        private fun step() {
            val fps = drawFrame()
            val c = choreographer ?: return
            if (fps > 0 && !pending) {
                pending = true
                c.postFrameCallbackDelayed(frame, pacer.delayMs(fps, SystemClock.uptimeMillis()))
            }
        }
    }
}
