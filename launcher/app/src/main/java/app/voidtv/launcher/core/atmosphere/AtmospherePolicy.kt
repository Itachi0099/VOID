package app.voidtv.launcher.core.atmosphere

import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.core.media.SPOTIFY_TV

/** Atmosphere scenes (v0.8.0, lead-owned contract). */
enum class Scene { NONE, CINEMA, NOW_PLAYING }

/**
 * The ONLY rule for FLAG_KEEP_SCREEN_ON (Android TV ambient-mode guidance, TV-BA/TV-BY). Pure; unit-tested.
 * True only when ALL hold: the user explicitly entered Now Playing, the window is resumed, notification access is
 * granted, genuine (non-mock) Spotify playback is PLAYING, and the visuals are actually animating (not reduced-motion
 * static imagery). Anything else → false → the flag must be cleared immediately.
 */
object AtmospherePolicy {
    fun keepScreenOn(
        scene: Scene,
        userEntered: Boolean,
        resumed: Boolean,
        accessGranted: Boolean,
        playback: PlaybackInfo?,
        visualsAnimating: Boolean,
    ): Boolean =
        scene == Scene.NOW_PLAYING && userEntered && resumed && accessGranted && visualsAnimating &&
            isGenuinePlaying(playback)

    fun isGenuinePlaying(p: PlaybackInfo?): Boolean =
        p != null && !p.isMock && p.sourcePackage == SPOTIFY_TV && p.state == PlaybackState.PLAYING

    /** Now Playing can be offered (entry visible) for a genuine Spotify session that is playing or paused. */
    fun nowPlayingAvailable(musicEdition: Boolean, accessGranted: Boolean, p: PlaybackInfo?): Boolean =
        musicEdition && accessGranted && p != null && !p.isMock && p.sourcePackage == SPOTIFY_TV &&
            (p.state == PlaybackState.PLAYING || p.state == PlaybackState.PAUSED)
}
