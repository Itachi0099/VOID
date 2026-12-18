package app.voidtv.launcher.ui.design

import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import android.view.animation.Interpolator
import app.voidtv.launcher.core.MotionLevel
import app.voidtv.launcher.core.VoidSettings

/** VOID design tokens (mirrors res/values/colors.xml and docs/ARCHITECTURE.md (Design system)). */
object VoidColors {
    const val BACKGROUND = 0xFF080808.toInt()
    const val SURFACE = 0xFF111111.toInt()
    const val TILE = 0xFF1B1B1D.toInt()
    const val TILE_FOCUSED = 0xFFF5F5F5.toInt()
    const val TEXT = 0xFFF5F5F5.toInt()
    const val TEXT_SECONDARY = 0xFF969696.toInt()
    const val ON_FOCUSED = 0xFF080808.toInt()
    const val ACCENT = 0xFFFF3B30.toInt()
    /** 8% white: transparent tile hairline. */
    const val TILE_OUTLINE = 0x14FFFFFF
    /** 4% white: soft tile fill. */
    const val TILE_SOFT = 0x0AFFFFFF
    /** 8% white: unlit ("ghost") clock dots. */
    const val DOT_GHOST = 0x14FFFFFF
    /** 78% white: monochrome symbols at rest. */
    const val SYMBOL_REST = 0xC7FFFFFF.toInt()
    /** Fully transparent version of [TILE_FOCUSED], so the focus plate fades in without a colour shift. */
    const val TILE_CLEAR = 0x00F5F5F5

    /** Linear ARGB blend without allocation (ArgbEvaluator boxes). */
    fun blend(from: Int, to: Int, f: Float): Int {
        if (f <= 0f) return from
        if (f >= 1f) return to
        fun ch(shift: Int): Int {
            val a = (from ushr shift) and 0xFF
            val b = (to ushr shift) and 0xFF
            return ((a + (b - a) * f) + 0.5f).toInt() and 0xFF
        }
        return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
}

/**
 * Motion policy. Animations use transform/alpha/colour only (no layout passes) and can always be
 * interrupted. Reduced motion — from VOID's setting or the system animator scale — makes them instant.
 */
class Motion private constructor(
    val enabled: Boolean,
    val focusScale: Float,
    val focusMs: Long,
    val colorMs: Long,
    val drawerMs: Long,
    val menuInMs: Long,
    val menuOutMs: Long,
) {
    val interpolator: Interpolator = EASE_OUT

    companion object {
        private val EASE_OUT = DecelerateInterpolator(1.6f)

        fun from(settings: VoidSettings): Motion {
            val systemAllows = ValueAnimator.areAnimatorsEnabled()
            val enabled = systemAllows && !settings.reducedMotion
            return when (settings.motion) {
                MotionLevel.STANDARD -> Motion(enabled, 1.06f, 140, 120, 200, 150, 120)
                MotionLevel.SUBTLE -> Motion(enabled, 1.04f, 120, 100, 180, 130, 110)
            }
        }
    }
}
