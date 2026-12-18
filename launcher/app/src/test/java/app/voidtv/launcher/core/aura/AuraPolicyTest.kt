package app.voidtv.launcher.core.aura

import app.voidtv.launcher.core.aura.AuraPolicy.Decision
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.core.media.SPOTIFY_TV
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AuraPolicyTest {
    private val spotifyPlaying = PlaybackInfo(PlaybackState.PLAYING, SPOTIFY_TV)

    @Test fun neverDrawsWhenNotResumed() {
        assertEquals(Decision.OFF, AuraPolicy.decide(resumed = false, enabled = true, preview = true, playback = spotifyPlaying))
    }

    @Test fun offByDefaultWithoutMusic() {
        assertEquals(Decision.OFF, AuraPolicy.decide(true, enabled = true, preview = false, playback = null))
        assertEquals(Decision.OFF, AuraPolicy.decide(true, enabled = false, preview = false, playback = spotifyPlaying))
    }

    @Test fun musicNeedsGenuineSpotifyPlaying() {
        assertEquals(Decision.MUSIC, AuraPolicy.decide(true, true, false, spotifyPlaying))
        listOf(
            spotifyPlaying.copy(isMock = true),
            spotifyPlaying.copy(state = PlaybackState.PAUSED),
            spotifyPlaying.copy(state = PlaybackState.UNKNOWN),
            spotifyPlaying.copy(sourcePackage = "com.google.android.youtube.tv"),
        ).forEach {
            assertFalse(AuraPolicy.isGenuineSpotifyPlaying(it))
            assertEquals(Decision.OFF, AuraPolicy.decide(true, true, false, it))
        }
    }

    @Test fun previewWorksEvenWhenAuraIsOff() {
        assertEquals(Decision.PREVIEW, AuraPolicy.decide(true, enabled = false, preview = true, playback = null))
    }
}
