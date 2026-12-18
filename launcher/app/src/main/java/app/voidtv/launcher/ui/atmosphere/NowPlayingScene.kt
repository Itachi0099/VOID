package app.voidtv.launcher.ui.atmosphere

import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import app.voidtv.launcher.core.aura.AuraPalette
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.core.media.Transport
import app.voidtv.launcher.core.media.positionAt

/**
 * Optional surface capability: receives the interpolated position from [NowPlayingScene]'s tick. A surface that does not
 * implement it interpolates (or not) by itself from the [PlaybackInfo] it was bound with.
 */
interface NowPlayingProgress {
    /** -1 = unknown. Called on the main thread at most at [NowPlayingScene.FRAME_MS] intervals, only while playing. */
    fun onProgress(positionMs: Long, durationMs: Long)
}

/**
 * The Now Playing scene: wraps a [NowPlayingSurface] (the immersive UI) and feeds it. Progress is interpolated from
 * [positionAt] with a vsync-aligned tick that runs ONLY while started, shown and PLAYING (no metadata polling; the
 * provider is event-driven). Transport requests are forwarded only when the session advertises that action.
 */
class NowPlayingScene(
    private val surface: NowPlayingSurface,
    private val transport: () -> Transport?,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) : AtmosphereScene, MotionAware {

    override val view: View get() = surface.view
    override val isAnimating: Boolean get() = running && !released && surface.isAnimating

    override var reducedMotion: Boolean
        get() = surface.reducedMotion
        set(value) { surface.reducedMotion = value; restartTick() }

    private var playback: PlaybackInfo? = null
    private var running = false
    private var released = false
    private var ticking = false

    private val tick = object : Runnable {
        override fun run() {
            ticking = false
            if (!shouldTick()) return
            pushProgress()
            ticking = true
            view.postOnAnimationDelayed(this, if (surface.reducedMotion) SLOW_FRAME_MS else FRAME_MS)
        }
    }

    init {
        surface.onTransport = ::route
    }

    override fun bind(playback: PlaybackInfo?) {
        if (released) return
        this.playback = playback
        surface.bind(playback)
        pushProgress()
        restartTick()
    }

    override fun setPalette(palette: AuraPalette, animate: Boolean) {
        if (!released) surface.setPalette(palette, animate)
    }

    override fun start() {
        if (released || running) return
        running = true
        surface.start()
        restartTick()
    }

    override fun stop() {
        if (!running) return
        running = false
        stopTick()
        surface.stop()
    }

    override fun release() {
        if (released) return
        stop()
        released = true
        surface.onTransport = null
        surface.release()
        playback = null
    }

    override fun onKey(event: KeyEvent): Boolean {
        if (released || isSystemKey(event.keyCode)) return false
        return surface.handleKey(event)
    }

    private fun route(action: TransportAction) {
        val p = playback ?: return
        val t = transport() ?: return
        when (action) {
            TransportAction.PLAY_PAUSE -> if (p.canPlayPause) t.playPause()
            TransportAction.PREVIOUS -> if (p.canPrevious) t.previous()
            TransportAction.NEXT -> if (p.canNext) t.next()
        }
    }

    private fun shouldTick(): Boolean {
        val p = playback ?: return false
        return running && !released && surface is NowPlayingProgress && p.state == PlaybackState.PLAYING &&
            p.positionMs >= 0 && p.durationMs > 0 && view.isShown
    }

    private fun pushProgress() {
        val sink = surface as? NowPlayingProgress ?: return
        val p = playback
        // Without a duration the framework's position is not trustworthy (PLAYBACK_POSITION_UNKNOWN is rewritten): unknown.
        if (p == null || p.durationMs <= 0) sink.onProgress(-1, -1)
        else sink.onProgress(p.positionAt(clock()), p.durationMs)
    }

    private fun restartTick() {
        stopTick()
        if (shouldTick()) { ticking = true; view.postOnAnimation(tick) }
    }

    private fun stopTick() {
        if (ticking) { view.removeCallbacks(tick); ticking = false }
    }

    companion object {
        /** 15 FPS ambient cadence. */
        const val FRAME_MS = 66L
        /** Reduced motion: the elapsed time still advances once a second; nothing else moves. */
        const val SLOW_FRAME_MS = 1_000L

        private val SYSTEM_KEYS = intArrayOf(
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_MUTE,
            KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_STOP, KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_RECORD,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
        )

        /** BACK, HOME, volume and media-session keys: never handed to the surface. */
        fun isSystemKey(code: Int): Boolean = code in SYSTEM_KEYS
    }
}
