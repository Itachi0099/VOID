package app.voidtv.launcher.ui.tile

import android.animation.ValueAnimator
import app.voidtv.launcher.ui.design.Motion

/**
 * Drives a 0..1 focus fraction. Interrupting retargets from the current value (no queued animations,
 * no snapping), which keeps held D-pad keys responsive. One animator per view, reused.
 */
class FocusAnimator(private val onFraction: (Float) -> Unit) {

    var fraction = 0f
        private set
    private var from = 0f
    private var to = 0f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        addUpdateListener {
            fraction = from + (to - from) * it.animatedFraction
            onFraction(fraction)
        }
    }

    fun animateTo(target: Float, motion: Motion) {
        animator.cancel()
        if (!motion.enabled || fraction == target) {
            snapTo(target)
            return
        }
        from = fraction
        to = target
        val distance = kotlin.math.abs(to - from)
        animator.duration = (motion.focusMs * distance).toLong().coerceAtLeast(16)
        animator.interpolator = motion.interpolator
        animator.start()
    }

    fun snapTo(target: Float) {
        animator.cancel()
        fraction = target
        onFraction(target)
    }
}
