package app.voidtv.launcher.ui.atmosphere

import android.view.KeyEvent
import android.view.View
import app.voidtv.launcher.core.aura.AuraPalette
import app.voidtv.launcher.core.media.PlaybackInfo

/** Transport buttons the Now Playing UI can raise (only shown when advertised by the session). */
enum class TransportAction { PLAY_PAUSE, PREVIOUS, NEXT }

/**
 * Contract between the Atmosphere architecture (NowPlayingScene) and the immersive Now Playing UI (v0.8.0, lead-owned).
 * The UI is a plain View: no lifecycle, no providers, no window flags. Everything arrives through these calls.
 */
interface NowPlayingSurface {
    val view: View
    /** True only while non-static visuals are running (false when stopped or in static reduced motion). */
    val isAnimating: Boolean
    var reducedMotion: Boolean
    var onTransport: ((TransportAction) -> Unit)?
    /** Null / missing fields → graceful fallbacks. A changed track cross-fades. */
    fun bind(playback: PlaybackInfo?)
    fun setPalette(palette: AuraPalette, animate: Boolean)
    /** Show controls; they auto-hide after ~4 s without input. */
    fun revealControls()
    /** First navigation key reveals controls (consumed); then D-pad moves between buttons, CENTER activates.
     *  Never consumes BACK, volume or media keys. */
    fun handleKey(event: KeyEvent): Boolean
    fun start()
    fun stop()
    fun release()
}
