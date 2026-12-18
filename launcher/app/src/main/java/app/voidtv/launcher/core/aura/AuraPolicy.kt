package app.voidtv.launcher.core.aura

import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.core.media.SPOTIFY_TV

/** When Aura may draw. Pure; the lead's HomeActivity applies it. */
object AuraPolicy {
    enum class Decision { OFF, PREVIEW, MUSIC }

    /**
     * @param resumed VOID is in front and resumed.
     * @param enabled Aura is switched on in Settings.
     * @param preview a manual preview is showing (clearly labelled in the UI).
     * @param playback latest provider snapshot (null = none or unknown).
     */
    fun decide(resumed: Boolean, enabled: Boolean, preview: Boolean, playback: PlaybackInfo?): Decision = when {
        !resumed -> Decision.OFF
        preview -> Decision.PREVIEW
        !enabled -> Decision.OFF
        isGenuineSpotifyPlaying(playback) -> Decision.MUSIC
        else -> Decision.OFF
    }

    /** Automatic music mode needs positive identification: genuine (not mock) Spotify data in PLAYING state. */
    fun isGenuineSpotifyPlaying(p: PlaybackInfo?) =
        p != null && !p.isMock && p.sourcePackage == SPOTIFY_TV && p.state == PlaybackState.PLAYING
}
