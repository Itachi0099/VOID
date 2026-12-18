package app.voidtv.launcher.ui.atmosphere

import android.view.KeyEvent
import android.view.View
import app.voidtv.launcher.core.aura.AuraPalette
import app.voidtv.launcher.core.media.PlaybackInfo

/**
 * One full-screen Atmosphere presentation (v0.8.0, lead-owned contract). Created lazily, released when inactive.
 * - [start]/[stop]: begin/end animation (stop on pause/background; no frames while stopped).
 * - [release]: drop bitmaps, views and threads; the scene may not be reused afterwards.
 * - [isAnimating]: true only while non-static visuals are actually running (input to AtmospherePolicy).
 * - [onKey]: return true only for keys the scene consumes. Never consume volume or media keys.
 */
interface AtmosphereScene {
    val view: View
    val isAnimating: Boolean
    fun bind(playback: PlaybackInfo?)
    fun setPalette(palette: AuraPalette, animate: Boolean)
    fun start()
    fun stop()
    fun release()
    fun onKey(event: KeyEvent): Boolean = false
}
