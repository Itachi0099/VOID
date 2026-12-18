package app.voidtv.launcher.core.aura

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Pure, allocation-free helpers for the Aura renderer (ui/aura). Deterministic and JVM-testable: no Android types.
 */
object AuraMath {
    /**
     * Hard opacity cap of anything Aura draws, at intensity 1 and at the very screen edge. Everything else (band
     * falloff, breathing, layering) only lowers it. 0.45 keeps the monochrome UI the hero and text near the edge
     * readable; the band itself fades to 0 before it reaches the content area.
     */
    const val MAX_ALPHA = 0.45f

    /** Edge band depth as a fraction of the screen's short side (720p → 72 px, 54 dp). */
    const val BAND_FRACTION = 0.10f

    // --- STAGE profile (Now Playing only) ---

    /** STAGE opacity at intensity 1 before any flare. */
    const val STAGE_MAX_ALPHA = 0.78f
    /** Absolute STAGE ceiling, flare included. */
    const val STAGE_ALPHA_CAP = 0.8f
    /** STAGE edge band depth as a fraction of the short side (720p → 122 px). */
    const val STAGE_BAND_FRACTION = 0.17f
    /** STAGE colour ceilings (Home's palette extraction clamps both at 0.6). */
    const val STAGE_MAX_SAT = 0.85f
    const val STAGE_MAX_VAL = 0.9f
    /** Floor so the palette's dark colour still reads as light on black. */
    const val STAGE_MIN_VAL = 0.5f
    private const val STAGE_SAT_GAIN = 1.4f
    private const val STAGE_VAL_GAIN = 1.6f
    /** Peak extra brightness of a track-change flare (multiplier − 1). */
    const val FLARE_GAIN = 0.45f
    const val FLARE_MS = 1_500L

    /** Default palette cross-fade, ms. */
    const val CROSS_FADE_MS = 600L

    const val MIN_FPS = 15
    const val MAX_FPS = 24

    fun clamp01(v: Float): Float = if (v < 0f) 0f else if (v > 1f) 1f else v

    /** Wraps any value into [0, 1). */
    fun wrap01(v: Float): Float {
        val r = v - floor(v)
        return if (r >= 1f) 0f else r
    }

    /** Per-channel linear blend of two ARGB colours (f clamped to 0..1). */
    fun lerpArgb(from: Int, to: Int, f: Float): Int {
        if (f <= 0f) return from
        if (f >= 1f) return to
        return (ch(from, to, 24, f) shl 24) or (ch(from, to, 16, f) shl 16) or (ch(from, to, 8, f) shl 8) or ch(from, to, 0, f)
    }

    private fun ch(from: Int, to: Int, shift: Int, f: Float): Int {
        val a = (from ushr shift) and 0xFF
        val b = (to ushr shift) and 0xFF
        return ((a + (b - a) * f) + 0.5f).toInt() and 0xFF
    }

    /** Peak opacity (0..[MAX_ALPHA]) for a configured intensity. Intensity ≤ 0 → 0 (draw nothing). */
    fun alphaFor(intensity: Float): Float = clamp01(intensity) * MAX_ALPHA

    /**
     * STAGE peak opacity for [intensity] with a flare of strength [flare] (0..1): intensity × [STAGE_MAX_ALPHA] ×
     * (1 + [FLARE_GAIN] × flare), never above [STAGE_ALPHA_CAP]. Intensity ≤ 0 → 0.
     */
    fun stageAlphaFor(intensity: Float, flare: Float = 0f): Float =
        min(STAGE_ALPHA_CAP, clamp01(intensity) * STAGE_MAX_ALPHA * (1f + FLARE_GAIN * clamp01(flare)))

    /** Flare strength 1 → 0 (ease-out) over [durationMs]; 0 before it starts and after it ends. */
    fun flare(elapsedMs: Long, durationMs: Long = FLARE_MS): Float {
        if (durationMs <= 0L || elapsedMs < 0L || elapsedMs >= durationMs) return 0f
        val r = 1f - elapsedMs.toFloat() / durationMs
        return r * r
    }

    /**
     * STAGE colour from a palette colour: same hue, saturation × 1.4 (≤ [STAGE_MAX_SAT]) and value × 1.6 within
     * [[STAGE_MIN_VAL], [STAGE_MAX_VAL]]. Greys stay grey. Result is opaque.
     */
    fun stageColor(argb: Int): Int {
        val r = (argb shr 16) and 0xFF; val g = (argb shr 8) and 0xFF; val b = argb and 0xFF
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val d = (mx - mn).toFloat()
        val v = mx / 255f
        val s = if (mx == 0) 0f else d / mx
        val h = when {
            d == 0f -> 0f
            mx == r -> 60f * (((g - b) / d + 6f) % 6f)
            mx == g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }
        val s2 = min(STAGE_MAX_SAT, s * STAGE_SAT_GAIN)
        val v2 = (v * STAGE_VAL_GAIN).coerceIn(STAGE_MIN_VAL, STAGE_MAX_VAL)
        return hsv(h, s2, v2)
    }

    private fun hsv(h: Float, s: Float, v: Float): Int {
        val c = v * s
        val hp = (h % 360f) / 60f
        val x = c * (1f - kotlin.math.abs(hp % 2f - 1f))
        val m = v - c
        var r = 0f; var g = 0f; var b = 0f
        when (hp.toInt()) {
            0 -> { r = c; g = x }
            1 -> { r = x; g = c }
            2 -> { g = c; b = x }
            3 -> { g = x; b = c }
            4 -> { r = x; b = c }
            else -> { r = c; b = x }
        }
        fun ch(f: Float) = ((f + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }

    /** Opacity 0..1 → Paint alpha 0..255. */
    fun alpha255(a: Float): Int = (clamp01(a) * 255f).roundToInt()

    /**
     * Largest opacity a layer drawn over a layer of opacity [under] may have so that the stack (src-over) stays at
     * or below [total].
     */
    fun overAlpha(total: Float, under: Float): Float {
        if (under >= total) return 0f
        if (under >= 1f) return 0f
        return clamp01((total - under) / (1f - under))
    }

    /** Frame interval for a target fps (clamped to 15..24), ms. */
    fun frameIntervalMs(fps: Int): Long = (1000.0 / fps.coerceIn(MIN_FPS, MAX_FPS)).roundToLong()

    /**
     * Advances a cyclic phase (0..1) by real elapsed time × speed. Frame drops give a bigger [deltaMs], not a slower
     * animation; a negative delta (clock reset) is ignored.
     */
    fun advancePhase(phase: Float, deltaMs: Long, speed: Float, periodMs: Long): Float {
        if (deltaMs <= 0L || periodMs <= 0L) return phase
        val turns = deltaMs.toDouble() * speed / periodMs
        val next = phase + (turns - floor(turns))
        return wrap01(next.toFloat())
    }

    /** Eased cross-fade progress 0..1 (smoothstep) after [elapsedMs] of [durationMs]. */
    fun crossFade(elapsedMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L || elapsedMs >= durationMs) return 1f
        if (elapsedMs <= 0L) return 0f
        val t = elapsedMs.toFloat() / durationMs
        return t * t * (3f - 2f * t)
    }

    /** Breathing multiplier in [1 - depth, 1]: 1 at phase 0, lowest at phase 0.5. */
    fun breath(phase: Float, depth: Float): Float {
        val d = clamp01(depth)
        val c = cos(2.0 * PI * phase).toFloat()
        return 1f - d * (0.5f - 0.5f * c)
    }

    /**
     * Band depth in px for a view of [w]×[h] ([fraction] of the short side); never below [minPx] and never more than
     * a quarter of the short side.
     */
    fun bandPx(w: Int, h: Int, minPx: Float, fraction: Float = BAND_FRACTION): Float {
        val short = min(w, h).toFloat()
        if (short <= 0f) return 0f
        return min(max(short * fraction, minPx), short / 4f)
    }

    /**
     * Point at perimeter position [s] (0..1, clockwise from the top-left corner) of a [w]×[h] rectangle, written to
     * [out]: x, y, orientation in degrees (0 on top/bottom, 90 on the sides), distance to the nearest corner.
     */
    fun perimeterPoint(s: Float, w: Float, h: Float, out: FloatArray) {
        val d = wrap01(s) * 2f * (w + h)
        when {
            d < w -> set(out, d, 0f, 0f, min(d, w - d))
            d < w + h -> { val y = d - w; set(out, w, y, 90f, min(y, h - y)) }
            d < 2f * w + h -> { val x = w - (d - w - h); set(out, x, h, 0f, min(x, w - x)) }
            else -> { val y = h - (d - 2f * w - h); set(out, 0f, y, 90f, min(y, h - y)) }
        }
    }

    private fun set(out: FloatArray, x: Float, y: Float, angle: Float, corner: Float) {
        out[0] = x; out[1] = y; out[2] = angle; out[3] = max(0f, corner)
    }

    /**
     * Stretch of a travelling glow along its edge: 1 (round) at a corner, so turning the corner is seamless, rising to
     * [maxStretch] once it is [maxStretch] × [radius] away from it.
     */
    fun blobStretch(cornerDist: Float, radius: Float, maxStretch: Float): Float {
        if (radius <= 0f || maxStretch <= 1f) return 1f
        val t = clamp01(cornerDist / (maxStretch * radius))
        return 1f + (maxStretch - 1f) * t
    }
}
