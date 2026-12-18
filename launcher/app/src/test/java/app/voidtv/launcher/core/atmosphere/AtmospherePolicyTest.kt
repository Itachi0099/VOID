package app.voidtv.launcher.core.atmosphere

import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.core.media.SPOTIFY_TV
import app.voidtv.launcher.core.media.positionAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AtmospherePolicyTest {
    private val playing = PlaybackInfo(PlaybackState.PLAYING, SPOTIFY_TV)

    private fun keep(
        scene: Scene = Scene.NOW_PLAYING, entered: Boolean = true, resumed: Boolean = true,
        access: Boolean = true, p: PlaybackInfo? = playing, anim: Boolean = true,
    ) = AtmospherePolicy.keepScreenOn(scene, entered, resumed, access, p, anim)

    @Test fun onlyWhenEverythingHolds() = assertTrue(keep())
    @Test fun notInCinemaOrNone() { assertFalse(keep(scene = Scene.CINEMA)); assertFalse(keep(scene = Scene.NONE)) }
    @Test fun notWithoutExplicitEntry() = assertFalse(keep(entered = false))
    @Test fun notWhenPausedActivity() = assertFalse(keep(resumed = false))
    @Test fun notWithoutAccess() = assertFalse(keep(access = false))
    @Test fun notWhenStatic() = assertFalse(keep(anim = false))
    @Test fun notWhenPausedStoppedOrLost() {
        assertFalse(keep(p = playing.copy(state = PlaybackState.PAUSED)))
        assertFalse(keep(p = playing.copy(state = PlaybackState.STOPPED)))
        assertFalse(keep(p = playing.copy(state = PlaybackState.UNKNOWN)))
        assertFalse(keep(p = null))
    }
    @Test fun neverForMockOrOtherApps() {
        assertFalse(keep(p = playing.copy(isMock = true)))
        assertFalse(keep(p = playing.copy(sourcePackage = "com.other")))
    }
    @Test fun availability() {
        assertTrue(AtmospherePolicy.nowPlayingAvailable(true, true, playing))
        assertTrue(AtmospherePolicy.nowPlayingAvailable(true, true, playing.copy(state = PlaybackState.PAUSED)))
        assertFalse(AtmospherePolicy.nowPlayingAvailable(false, true, playing))
        assertFalse(AtmospherePolicy.nowPlayingAvailable(true, false, playing))
        assertFalse(AtmospherePolicy.nowPlayingAvailable(true, true, playing.copy(state = PlaybackState.STOPPED)))
        assertFalse(AtmospherePolicy.nowPlayingAvailable(true, true, playing.copy(isMock = true)))
    }
    @Test fun positionInterpolation() {
        val p = playing.copy(positionMs = 10_000, positionUpdatedAtMs = 1_000, durationMs = 60_000)
        assertEquals(15_000, p.positionAt(6_000))
        assertEquals(60_000, p.positionAt(999_000))
        assertEquals(10_000, p.copy(state = PlaybackState.PAUSED).positionAt(6_000))
        assertEquals(-1, p.copy(positionMs = -1).positionAt(6_000))
        assertEquals(20_000, p.copy(speed = 2f).positionAt(6_000))
        assertEquals(10_000, p.copy(durationMs = -1, state = PlaybackState.PAUSED).positionAt(9_000))
    }
}
