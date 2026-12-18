package app.voidtv.launcher.core.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Edge cases of the no-polling progress interpolation (synthetic values only). */
class PlaybackPositionTest {
    private fun info(
        state: PlaybackState = PlaybackState.PLAYING, pos: Long = 10_000, at: Long = 1_000, speed: Float = 1f, dur: Long = 180_000,
    ) = PlaybackInfo(state, "pkg", positionMs = pos, positionUpdatedAtMs = at, speed = speed, durationMs = dur)

    @Test fun playingAdvancesBySpeed() {
        assertEquals(15_000, info().positionAt(6_000))
        assertEquals(20_000, info(speed = 2f).positionAt(6_000))
        assertEquals(12_500, info(speed = 0.5f).positionAt(6_000))
    }

    @Test fun speedZeroDoesNotMove() = assertEquals(10_000, info(speed = 0f).positionAt(999_999))

    @Test fun pausedAndStoppedDoNotMove() {
        assertEquals(10_000, info(PlaybackState.PAUSED).positionAt(999_999))
        assertEquals(10_000, info(PlaybackState.STOPPED).positionAt(999_999))
    }

    @Test fun unknownPositionIsMinusOne() {
        assertEquals(-1, info(pos = -1).positionAt(5_000))
        assertEquals(-1, info(pos = Long.MIN_VALUE).positionAt(5_000))
    }

    @Test fun noUpdateTimestampMeansNoInterpolation() = assertEquals(10_000, info(at = 0).positionAt(500_000))

    @Test fun clockBehindSnapshotNeverGoesNegativeOrPastDuration() {
        // "now" earlier than the snapshot (clock skew / time base mix-up): must stay inside [0, duration].
        for (now in longArrayOf(0, 1, 500, 999, -5_000, Long.MIN_VALUE / 4)) {
            val p = info().positionAt(now)
            assertTrue("now=$now p=$p", p in 0..180_000)
        }
        assertEquals(100, info(pos = 100, at = 1_000_000).positionAt(0)) // never runs backwards
    }

    @Test fun clampedToDurationWhenKnown() {
        assertEquals(180_000, info().positionAt(10_000_000))
        assertEquals(180_000, info(pos = 999_999).positionAt(1_000))   // reported position beyond duration
    }

    @Test fun durationUnknownLeavesUpperBoundOpen() {
        assertEquals(1_009_000, info(dur = -1).positionAt(1_000_000))
        assertEquals(1_009_000, info(dur = 0).positionAt(1_000_000))
    }

    @Test fun rewindingClampsAtZero() {
        assertEquals(0, info(speed = -1f, pos = 2_000).positionAt(10_000))
        assertEquals(1_000, info(speed = -1f, pos = 2_000).positionAt(2_000))
    }

    @Test fun stableAcrossPlayPausePlay() {
        val playing = info(pos = 10_000, at = 1_000)
        val atPause = playing.positionAt(4_000)                      // 13_000
        val paused = playing.copy(state = PlaybackState.PAUSED, positionMs = atPause, positionUpdatedAtMs = 4_000)
        assertEquals(13_000, paused.positionAt(60_000))              // frozen while paused
        val resumed = paused.copy(state = PlaybackState.PLAYING, positionUpdatedAtMs = 60_000)
        assertEquals(13_000, resumed.positionAt(60_000))             // no jump on resume
        assertEquals(14_000, resumed.positionAt(61_000))
    }

    @Test fun neverRegressesWhileNowIncreases() {
        val i = info(speed = 1.3f)
        var last = -1L
        for (now in 1_000L..200_000L step 997) { val p = i.positionAt(now); assertTrue(p >= last); last = p }
    }
}
