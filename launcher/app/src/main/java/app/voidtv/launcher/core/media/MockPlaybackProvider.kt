package app.voidtv.launcher.core.media

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import app.voidtv.launcher.core.aura.AuraPalette

/**
 * Deterministic fake playback for development/preview. Every [PlaybackInfo] has isMock = true and sourcePackage "mock".
 * Advances to the next track on a timer only while started; stop() cancels everything.
 * [post]/[cancel]/[clock] are injectable so JVM tests need no Looper.
 */
class MockPlaybackProvider(
    private val trackMs: Long = 30_000L,
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
    private val post: (Runnable, Long) -> Unit = { r, d -> mainHandler.postDelayed(r, d) },
    private val cancel: (Runnable) -> Unit = { r -> mainHandler.removeCallbacks(r) },
) : PlaybackProvider {

    override val status: ProviderStatus = ProviderStatus.READY

    private var listener: ((PlaybackInfo?) -> Unit)? = null
    private var index = 0
    private val advance = Runnable { advanceTrack() }

    override fun start(listener: (PlaybackInfo?) -> Unit) {
        stop()
        this.listener = listener
        emit()
        post(advance, trackMs)
    }

    override fun stop() {
        cancel(advance)
        listener = null
    }

    private fun advanceTrack() {
        val l = listener ?: return
        index = (index + 1) % TRACKS.size
        emit(l)
        post(advance, trackMs)
    }

    private fun emit(l: ((PlaybackInfo?) -> Unit)? = listener) {
        val t = TRACKS[index]
        l?.invoke(
            PlaybackInfo(
                state = PlaybackState.PLAYING, sourcePackage = MOCK_PACKAGE,
                title = t.title, artist = t.artist, album = t.album, palette = t.palette,
                positionMs = 0, positionUpdatedAtMs = clock(), speed = 1f, durationMs = trackMs, isMock = true,
            )
        )
    }

    private class Track(val title: String, val artist: String, val album: String, val palette: AuraPalette)

    companion object {
        const val MOCK_PACKAGE = "mock"
        private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
        private val TRACKS = listOf(
            Track("Mock Track One", "Mock Artist", "Mock Album A", AuraPalette(intArrayOf(0xFF3B5A7A.toInt(), 0xFF6A4C93.toInt(), 0xFF10151C.toInt()), "mock-blue")),
            Track("Mock Track Two", "Mock Artist", "Mock Album B", AuraPalette(intArrayOf(0xFF7A3B3B.toInt(), 0xFF9A6A2E.toInt(), 0xFF1C1010.toInt()), "mock-ember")),
            Track("Mock Track Three", "Mock Artist", "Mock Album C", AuraPalette(intArrayOf(0xFF2F6B4F.toInt(), 0xFF3F7F8F.toInt(), 0xFF0E1A14.toInt()), "mock-green")),
        )
    }
}
