package app.voidtv.launcher.ui.aura

import android.graphics.Canvas
import app.voidtv.launcher.core.aura.AuraConfig
import app.voidtv.launcher.core.aura.AuraMath
import app.voidtv.launcher.core.aura.AuraMode
import app.voidtv.launcher.core.aura.AuraPalette
import app.voidtv.launcher.core.aura.AuraPalettes
import app.voidtv.launcher.core.aura.AuraProfile

/**
 * Renderer-independent Aura state and drawing, shared by [AuraView] (Canvas, in the window) and [AuraSurfaceView]
 * (its own surface). Not thread-safe: the owner serialises access. [draw] allocates nothing.
 */
internal class AuraRenderer(private val clock: () -> AuraClock) {
    var config = AuraConfig(); private set
    var palette: AuraPalette = AuraPalettes.FALLBACK; private set
    val geom = AuraGeometry()
    private var current = AuraLayer()
    private var previous = AuraLayer()
    private var fadeStartMs = NO_TIME
    private val point = FloatArray(4)

    private var phase = 0f
    private var lastFrameMs = NO_TIME

    // Last size, so a profile change (band depth) can rebuild the geometry.
    private var sizeW = 0
    private var sizeH = 0
    private var sizeDensity = 1f

    // STAGE only.
    private var breathPhase = 0f
    private var flareStartMs = NO_TIME
    private val stage: Boolean get() = config.profile == AuraProfile.STAGE

    val isBuilt: Boolean get() = current.built

    /** @return true if the owner should redraw. */
    fun setConfig(config: AuraConfig): Boolean {
        val old = this.config
        if (old == config) return false
        this.config = config
        if (old.profile != config.profile) {
            flareStartMs = NO_TIME
            if (sizeW > 0 && sizeH > 0) geom.update(sizeW, sizeH, sizeDensity, bandFraction())
        }
        if (old.mode != config.mode || old.profile != config.profile) {
            fadeStartMs = NO_TIME
            previous.forget()
            rebuild()
        }
        if (config.reducedMotion) { finishFade(); flareStartMs = NO_TIME }
        return true
    }

    /** @return true if the owner should redraw. */
    fun setPalette(palette: AuraPalette, animate: Boolean, running: Boolean): Boolean {
        if (palette == this.palette && current.palette == palette) return false
        this.palette = palette
        val fade = animate && running && !config.reducedMotion && config.intensity > 0f && current.built && !geom.isEmpty
        if (fade) {
            val t = previous; previous = current; current = t
            current.build(geom, palette, config.mode, stage)
            fadeStartMs = clock().nowMs()
        } else {
            finishFade()
            rebuild()
        }
        return true
    }

    /** Called on start: time spent stopped does not advance the animation. */
    fun onStart() {
        lastFrameMs = NO_TIME
        if (!current.built) rebuild()
    }

    fun onStop() { lastFrameMs = NO_TIME; flareStartMs = NO_TIME }

    /**
     * Starts a one-off flare (STAGE, animating only). @return true if the owner should redraw.
     */
    fun flare(running: Boolean): Boolean {
        if (!stage || !running || config.reducedMotion || config.intensity <= 0f) return false
        flareStartMs = clock().nowMs()
        return true
    }

    fun release() {
        fadeStartMs = NO_TIME
        flareStartMs = NO_TIME
        current.clear()
        previous.forget()
    }

    fun resize(w: Int, h: Int, density: Float, rebuildNow: Boolean) {
        sizeW = w; sizeH = h; sizeDensity = density
        geom.update(w, h, density, bandFraction())
        finishFade()
        if (rebuildNow || current.built) rebuild()
    }

    /**
     * Draws one frame (transparent outside the band; the canvas is not cleared here).
     * @return true if another animation frame should be scheduled.
     */
    fun draw(canvas: Canvas, running: Boolean): Boolean {
        if (!current.built || config.intensity <= 0f) return false
        val now = clock().nowMs()
        val animated = running && !config.reducedMotion
        if (stage) return drawStage(canvas, now, animated)
        if (animated) {
            if (lastFrameMs != NO_TIME) phase = AuraMath.advancePhase(phase, now - lastFrameMs, config.speed, periodMs())
            lastFrameMs = now
        }
        val peak = AuraMath.alphaFor(config.intensity)
        var weight = 1f
        if (fadeStartMs != NO_TIME) {
            weight = AuraMath.crossFade(now - fadeStartMs, AuraMath.CROSS_FADE_MS)
            if (weight >= 1f) finishFade() else if (previous.built) drawLayer(canvas, previous, peak * (1f - weight), animated)
        }
        drawLayer(canvas, current, peak * weight, animated)
        return animated
    }

    /**
     * STAGE frame: the band breathes (≈8 s) under travelling glows of the palette's colours (≈18 s per lap) that lift
     * it back to the peak where they pass; a flare raises the peak for ~1.5 s. Same draw ops as WAVE.
     */
    private fun drawStage(canvas: Canvas, now: Long, animated: Boolean): Boolean {
        if (animated) {
            if (lastFrameMs != NO_TIME) {
                val dt = now - lastFrameMs
                phase = AuraMath.advancePhase(phase, dt, config.speed, STAGE_DRIFT_PERIOD_MS)
                breathPhase = AuraMath.advancePhase(breathPhase, dt, config.speed, STAGE_BREATH_PERIOD_MS)
            }
            lastFrameMs = now
        }
        var flare = 0f
        if (flareStartMs != NO_TIME) {
            flare = AuraMath.flare(now - flareStartMs)
            if (flare <= 0f) flareStartMs = NO_TIME
        }
        val peak = AuraMath.stageAlphaFor(config.intensity, flare)
        var weight = 1f
        if (fadeStartMs != NO_TIME) {
            weight = AuraMath.crossFade(now - fadeStartMs, AuraMath.CROSS_FADE_MS)
            if (weight >= 1f) finishFade() else if (previous.built) drawStageLayer(canvas, previous, peak * (1f - weight), animated)
        }
        drawStageLayer(canvas, current, peak * weight, animated)
        return animated
    }

    private fun drawStageLayer(canvas: Canvas, layer: AuraLayer, peak: Float, animated: Boolean) {
        val b = if (animated) AuraMath.breath(breathPhase, STAGE_BREATH) else 1f
        if (config.mode == AuraMode.MINIMAL) {
            layer.drawBorder(canvas, geom, peak * b)
            return
        }
        val base = peak * STAGE_BASE * b
        layer.drawEdges(canvas, geom, base)
        val glow = peak * (STAGE_GLOW_FLOOR + (1f - STAGE_GLOW_FLOOR) * b)
        layer.drawBlobs(canvas, geom, phase, AuraMath.overAlpha(glow, base), point, STAGE_BLOB_STRETCH)
    }

    private fun bandFraction(): Float = if (stage) AuraMath.STAGE_BAND_FRACTION else AuraMath.BAND_FRACTION

    private fun drawLayer(canvas: Canvas, layer: AuraLayer, peak: Float, animated: Boolean) {
        when (config.mode) {
            AuraMode.AURA -> layer.drawEdges(canvas, geom, peak * breath(AURA_BREATH, animated))
            AuraMode.WAVE -> {
                val base = peak * WAVE_BASE
                layer.drawEdges(canvas, geom, base)
                layer.drawBlobs(canvas, geom, phase, AuraMath.overAlpha(peak, base), point)
            }
            AuraMode.MINIMAL -> layer.drawBorder(canvas, geom, peak * breath(MINIMAL_BREATH, animated))
        }
    }

    /** Reduced motion / stopped-from-start: full, static brightness. */
    private fun breath(depth: Float, animated: Boolean) = if (animated) AuraMath.breath(phase, depth) else 1f

    private fun periodMs(): Long = when (config.mode) {
        AuraMode.AURA -> AURA_PERIOD_MS
        AuraMode.WAVE -> WAVE_PERIOD_MS
        AuraMode.MINIMAL -> MINIMAL_PERIOD_MS
    }

    private fun finishFade() {
        fadeStartMs = NO_TIME
        previous.forget()
    }

    private fun rebuild() {
        if (geom.isEmpty) { current.clear(); return }
        current.build(geom, palette, config.mode, stage)
    }

    companion object {
        private const val NO_TIME = Long.MIN_VALUE
        /** Post a little early so the callback lands on the vsync at (not after) the frame interval. */
        const val VSYNC_SLOP_MS = 4L
        private const val AURA_PERIOD_MS = 9_000L
        private const val WAVE_PERIOD_MS = 32_000L
        private const val MINIMAL_PERIOD_MS = 14_000L
        private const val AURA_BREATH = 0.3f
        private const val MINIMAL_BREATH = 0.12f
        /** WAVE's resting band, as a share of the peak; the travelling glows fill the rest up to the cap. */
        private const val WAVE_BASE = 0.35f

        // STAGE (Now Playing). Period values are at speed 1.
        private const val STAGE_DRIFT_PERIOD_MS = 18_000L
        private const val STAGE_BREATH_PERIOD_MS = 8_000L
        /** Breathing depth of the band: 1 → 0.6 → 1. */
        private const val STAGE_BREATH = 0.4f
        /** Resting band as a share of the peak; the glows fill the rest. */
        private const val STAGE_BASE = 0.7f
        /** The glows breathe less than the band: their total stays within 0.8..1 of the peak. */
        private const val STAGE_GLOW_FLOOR = 0.8f
        /** Shorter than Home's 5 so up to 4 glows on the deeper band never overlap each other. */
        const val STAGE_BLOB_STRETCH = 4f

        fun frameDelayMs(fps: Int): Long = (AuraMath.frameIntervalMs(fps) - VSYNC_SLOP_MS).coerceAtLeast(0L)
    }
}
