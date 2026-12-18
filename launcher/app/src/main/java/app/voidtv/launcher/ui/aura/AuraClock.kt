package app.voidtv.launcher.ui.aura

import android.os.SystemClock

/** Monotonic time source for Aura animation (ms). Injectable for tests; primitive return, so no boxing per frame. */
fun interface AuraClock {
    fun nowMs(): Long

    companion object {
        val SYSTEM = AuraClock { SystemClock.uptimeMillis() }
    }
}
