package app.voidtv.launcher.core.media

import android.graphics.Bitmap
import app.voidtv.launcher.core.aura.AuraPalette

/** Shared playback contract (v0.7.0). Owned by the lead. */
enum class PlaybackState { PLAYING, PAUSED, STOPPED, UNKNOWN }

enum class ProviderStatus {
    /** Delivering genuine data. */
    READY,
    /** Supported, but needs an owner-granted access (e.g. notification access) that is not granted / not declared. */
    NEEDS_ACCESS,
    /** Not possible on this device/build. */
    UNSUPPORTED,
}

/**
 * One playback snapshot. Position is not polled: current = positionMs + speed × (now − positionUpdatedAtMs).
 * [isMock] is true for development data; the UI must label it and must never present it as genuine Spotify data.
 */
data class PlaybackInfo(
    val state: PlaybackState,
    val sourcePackage: String,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val artwork: Bitmap? = null,
    val palette: AuraPalette? = null,
    val positionMs: Long = -1,
    val positionUpdatedAtMs: Long = 0,
    val speed: Float = 1f,
    val durationMs: Long = -1,
    val isMock: Boolean = false,
    /** Transport actions the session advertises (PlaybackState.getActions). Never assume an action that is absent. */
    val canPlayPause: Boolean = false,
    val canPrevious: Boolean = false,
    val canNext: Boolean = false,
    val canSeek: Boolean = false,
)

/** Remote-control of the active session (v0.8.0, lead-owned). Only call actions advertised in [PlaybackInfo]. */
interface Transport {
    fun playPause()
    fun previous()
    fun next()
}

/**
 * Event-driven, never polls. [start] registers callbacks (call from onResume), [stop] unregisters (onPause).
 * The listener is invoked on the main thread with null when nothing is playing / no session.
 */
interface PlaybackProvider {
    val status: ProviderStatus
    fun start(listener: (PlaybackInfo?) -> Unit)
    fun stop()
    /** Transport for the current session, or null (mock, no session, no access). Main thread. */
    fun transport(): Transport? = null
    /** Called on the main thread when [status] changes (e.g. notification access revoked or re-granted). */
    var onStatusChanged: ((ProviderStatus) -> Unit)?
        get() = null
        set(@Suppress("UNUSED_PARAMETER") value) {}
}

/** Elapsed position now, interpolated from the last snapshot (no polling). -1 when unknown. Clamped to duration. */
fun PlaybackInfo.positionAt(nowElapsedMs: Long): Long {
    if (positionMs < 0) return -1
    val moving = state == PlaybackState.PLAYING
    val p = if (moving && positionUpdatedAtMs > 0) positionMs + (speed * (nowElapsedMs - positionUpdatedAtMs).coerceAtLeast(0)).toLong() else positionMs
    val clamped = p.coerceAtLeast(0)
    return if (durationMs > 0) clamped.coerceAtMost(durationMs) else clamped
}

const val SPOTIFY_TV = "com.spotify.tv.android"
