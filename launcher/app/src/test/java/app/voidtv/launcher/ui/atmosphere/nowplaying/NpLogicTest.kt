package app.voidtv.launcher.ui.atmosphere.nowplaying

import android.view.KeyEvent
import app.voidtv.launcher.ui.atmosphere.TransportAction
import app.voidtv.launcher.ui.atmosphere.nowplaying.NpControlsModel.Outcome
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NpLogicTest {

    private val passThrough = intArrayOf(
        KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_STOP,
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_HOME,
    )

    private fun model(prev: Boolean = true, pp: Boolean = true, next: Boolean = true) =
        NpControlsModel().apply { setAvailable(prev, pp, next) }

    @Test fun backVolumeAndMediaKeysAreNeverConsumedHiddenOrVisible() {
        val m = model()
        for (code in passThrough) {
            assertEquals(Outcome.IGNORED, m.onKey(code, true, 0))
            assertEquals(Outcome.IGNORED, m.onKey(code, false, 0))
        }
        assertFalse(m.visible)
        m.reveal()
        for (code in passThrough) {
            assertEquals(Outcome.IGNORED, m.onKey(code, true, 0))
            assertEquals(Outcome.IGNORED, m.onKey(code, false, 0))
        }
    }

    @Test fun firstNavigationKeyRevealsAndIsConsumedWithItsKeyUp() {
        val m = model()
        assertEquals(Outcome.REVEAL, m.onKey(KeyEvent.KEYCODE_DPAD_CENTER, true, 0))
        assertTrue(m.visible)
        assertEquals(Outcome.CONSUMED, m.onKey(KeyEvent.KEYCODE_DPAD_CENTER, true, 1))   // auto-repeat: no activation
        assertEquals(Outcome.CONSUMED, m.onKey(KeyEvent.KEYCODE_DPAD_CENTER, false, 0))
        assertEquals(TransportAction.PLAY_PAUSE, m.focus)
        assertEquals(Outcome.ACTIVATE, m.onKey(KeyEvent.KEYCODE_DPAD_CENTER, true, 0))
    }

    @Test fun leftRightMoveAmongAdvertisedButtonsOnly() {
        val m = model()
        m.onKey(KeyEvent.KEYCODE_DPAD_RIGHT, true, 0); m.onKey(KeyEvent.KEYCODE_DPAD_RIGHT, false, 0)
        assertEquals(TransportAction.PLAY_PAUSE, m.focus)   // the revealing key does not move focus
        assertEquals(Outcome.MOVE, m.onKey(KeyEvent.KEYCODE_DPAD_RIGHT, true, 0))
        assertEquals(TransportAction.NEXT, m.focus)
        assertEquals(Outcome.CONSUMED, m.onKey(KeyEvent.KEYCODE_DPAD_RIGHT, true, 0))   // clamped at the end
        assertEquals(Outcome.MOVE, m.onKey(KeyEvent.KEYCODE_DPAD_LEFT, true, 0))
        assertEquals(Outcome.MOVE, m.onKey(KeyEvent.KEYCODE_DPAD_LEFT, true, 0))
        assertEquals(TransportAction.PREVIOUS, m.focus)

        val onlyPlay = model(prev = false, pp = true, next = false)
        assertEquals(listOf(TransportAction.PLAY_PAUSE), onlyPlay.available)
        onlyPlay.reveal()
        assertEquals(Outcome.CONSUMED, onlyPlay.onKey(KeyEvent.KEYCODE_DPAD_LEFT, true, 0))
        assertEquals(TransportAction.PLAY_PAUSE, onlyPlay.focus)
    }

    @Test fun noAdvertisedActionsNeverActivates() {
        val m = model(false, false, false)
        assertTrue(m.available.isEmpty())
        assertNull(m.focus)
        assertEquals(Outcome.REVEAL, m.onKey(KeyEvent.KEYCODE_DPAD_UP, true, 0))
        assertEquals(Outcome.CONSUMED, m.onKey(KeyEvent.KEYCODE_ENTER, true, 0))
    }

    @Test fun focusFallsBackWhenItsActionDisappears() {
        val m = model()
        m.reveal()
        m.onKey(KeyEvent.KEYCODE_DPAD_RIGHT, true, 0)
        assertEquals(TransportAction.NEXT, m.focus)
        m.setAvailable(previous = true, playPause = true, next = false)
        assertEquals(TransportAction.PLAY_PAUSE, m.focus)
        m.setAvailable(previous = true, playPause = false, next = false)
        assertEquals(TransportAction.PREVIOUS, m.focus)
    }

    @Test fun hideResetsAndUnrelatedKeysPassThrough() {
        val m = model()
        m.onKey(KeyEvent.KEYCODE_DPAD_DOWN, true, 0)
        assertTrue(m.hide())
        assertFalse(m.hide())
        assertEquals(Outcome.IGNORED, m.onKey(KeyEvent.KEYCODE_DPAD_DOWN, false, 0))   // stale key-up after hide
        assertEquals(Outcome.IGNORED, m.onKey(KeyEvent.KEYCODE_A, true, 0))
        assertEquals(Outcome.IGNORED, m.onKey(KeyEvent.KEYCODE_MENU, true, 0))
    }

    @Test fun timeFormatting() {
        val out = CharArray(12)
        fun f(ms: Long, neg: Boolean = false) = String(out, 0, NpMath.formatTime(ms, neg, out))
        assertEquals("0:00", f(0))
        assertEquals("0:00", f(-5))
        assertEquals("0:59", f(59_999))
        assertEquals("1:23", f(83_000))
        assertEquals("-2:11", f(131_000, true))
        assertEquals("12:05", f(725_000))
        assertEquals("1:02:03", f(3_723_000))
        assertEquals("10:00:00", f(36_000_000))
    }

    @Test fun artworkIsFittedWithoutDistortionOrExcessiveUpscale() {
        val out = FloatArray(4)
        NpMath.fitArt(300, 300, 432f, NpMath.MAX_UPSCALE, out)
        assertArrayEquals(floatArrayOf(0f, 0f, 432f, 432f), out, 0.01f)       // 1.44×: fills the frame
        NpMath.fitArt(200, 200, 432f, NpMath.MAX_UPSCALE, out)
        assertArrayEquals(floatArrayOf(66f, 66f, 366f, 366f), out, 0.01f)     // capped at 1.5× (300 px), centred
        NpMath.fitArt(640, 360, 432f, NpMath.MAX_UPSCALE, out)
        assertEquals(432f, out[2] - out[0], 0.01f)
        assertEquals(243f, out[3] - out[1], 0.01f)                             // 16:9 preserved, letterboxed
        NpMath.fitArt(0, 300, 432f, NpMath.MAX_UPSCALE, out)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 0f), out, 0f)
    }

    @Test fun trackIdentity() {
        assertTrue(NpMath.sameTrack("a", "b", null, "a", "b", null))
        assertFalse(NpMath.sameTrack("a", "b", null, "a", "b", "c"))
        assertFalse(NpMath.sameTrack("a", "b", "c", "x", "b", "c"))
    }
}
