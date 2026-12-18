package app.voidtv.launcher.ui.atmosphere.nowplaying

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.voidtv.launcher.core.aura.AuraConfig
import app.voidtv.launcher.core.aura.AuraMode
import app.voidtv.launcher.core.aura.AuraPalettes
import app.voidtv.launcher.core.aura.AuraProfile
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.ui.atmosphere.TransportAction
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** NowPlayingView driven on the main thread with synthetic playback (no providers, no Spotify data). */
@RunWith(AndroidJUnit4::class)
class NowPlayingViewTest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val created = ArrayList<NowPlayingView>()
    private val bitmaps = ArrayList<Bitmap>()

    private fun onMain(block: () -> Unit) = instr.runOnMainSync(block)

    private fun view(layout: Boolean = false): NowPlayingView {
        lateinit var v: NowPlayingView
        onMain {
            v = NowPlayingView(instr.targetContext)
            if (layout) {
                v.measure(exact(1280), exact(720))
                v.layout(0, 0, 1280, 720)
            }
        }
        created += v
        return v
    }

    @After fun tearDown() {
        onMain { created.forEach { it.release() } }
        bitmaps.forEach { it.recycle() }
    }

    private fun exact(px: Int) = View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY)

    private fun art(): Bitmap = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).also { it.eraseColor(0xFF884422.toInt()); bitmaps += it }

    private fun info(
        title: String? = "Synthetic Track", artist: String? = "Test Artist", album: String? = "Generated Album",
        artwork: Bitmap? = null, state: PlaybackState = PlaybackState.PLAYING,
        position: Long = 83_000, duration: Long = 214_000,
        prev: Boolean = true, pp: Boolean = true, next: Boolean = true,
    ) = PlaybackInfo(
        state = state, sourcePackage = "synthetic.test", title = title, artist = artist, album = album, artwork = artwork,
        positionMs = position, positionUpdatedAtMs = SystemClock.elapsedRealtime(), durationMs = duration, isMock = true,
        canPlayPause = pp, canPrevious = prev, canNext = next,
    )

    private fun key(code: Int, action: Int = KeyEvent.ACTION_DOWN, repeat: Int = 0) =
        KeyEvent(0, 0, action, code, repeat)

    @Test fun nowPlayingAlwaysUsesTheStageAuraAndTrackChangesAreSafe() {
        val v = view(layout = true)
        assertEquals(AuraProfile.STAGE, v.auraProfile)
        onMain { v.setAuraConfig(AuraConfig(mode = AuraMode.WAVE, intensity = 0.9f)) }   // a Home-profile config
        assertEquals(AuraProfile.STAGE, v.auraProfile)
        onMain {
            v.start()
            v.bind(info(title = "A"))
            v.bind(info(title = "B"))   // track change → one-off flare
            v.bind(null)
            v.stop()
            v.bind(info(title = "C"))   // stopped: no flare, no crash
        }
        assertTrue(v.auraVisible || !v.isAnimating)
    }

    @Test fun nullPlaybackShowsNothingPlaying() {
        val v = view()
        onMain { v.bind(null) }
        assertEquals("Nothing playing", v.titleText.toString())
        assertNull(v.artistText); assertNull(v.albumText)
        assertEquals(NpProgressView.Mode.NONE, v.progressMode)
        assertTrue(v.visibleActions.isEmpty())
        assertFalse(v.hasArtwork)
        assertFalse(v.mockLabelVisible)
    }

    @Test fun missingFieldsAreHiddenGracefully() {
        val v = view()
        onMain { v.bind(info(title = null, artist = " ", album = null, artwork = null, position = -1, duration = -1)) }
        assertNull(v.titleText); assertNull(v.artistText); assertNull(v.albumText)
        assertEquals(NpProgressView.Mode.NONE, v.progressMode)
        assertFalse(v.hasArtwork)
        assertTrue(v.mockLabelVisible)   // synthetic data is always labelled

        onMain { v.bind(info(album = null, position = 61_000, duration = -1)) }
        assertEquals("Synthetic Track", v.titleText.toString())
        assertEquals("Test Artist", v.artistText.toString())
        assertNull(v.albumText)
        assertEquals(NpProgressView.Mode.ELAPSED_ONLY, v.progressMode)
        assertEquals("1:01", v.progressElapsed)
        assertEquals("", v.progressRemaining)

        onMain { v.bind(info(state = PlaybackState.PAUSED, position = 83_000, duration = 214_000)) }
        assertEquals(NpProgressView.Mode.FULL, v.progressMode)
        assertEquals("1:23", v.progressElapsed)
        assertEquals("-2:11", v.progressRemaining)
    }

    @Test fun onlyAdvertisedTransportButtonsAreShown() {
        val v = view(layout = true)
        onMain { v.bind(info(prev = false, pp = true, next = false)) }
        assertEquals(listOf(TransportAction.PLAY_PAUSE), v.visibleActions)
        onMain { v.bind(info(prev = true, pp = false, next = true)) }
        assertEquals(listOf(TransportAction.PREVIOUS, TransportAction.NEXT), v.visibleActions)
        onMain { v.bind(info(prev = false, pp = false, next = false)) }
        assertTrue(v.visibleActions.isEmpty())
    }

    @Test fun keysRevealMoveActivateAndNeverConsumeBackVolumeOrMedia() {
        val v = view(layout = true)
        val fired = ArrayList<TransportAction>()
        onMain { v.bind(info()); v.onTransport = { fired += it } }
        val passThrough = intArrayOf(
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        )
        onMain {
            for (c in passThrough) assertFalse(v.handleKey(key(c)))
            assertFalse(v.controlsVisible)
            assertTrue(v.handleKey(key(KeyEvent.KEYCODE_DPAD_CENTER)))            // reveal, no activation
            assertTrue(v.handleKey(key(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP)))
            assertTrue(v.controlsVisible)
            assertTrue(fired.isEmpty())
            for (c in passThrough) {
                assertFalse(v.handleKey(key(c)))
                assertFalse(v.handleKey(key(c, KeyEvent.ACTION_UP)))
            }
            assertTrue(v.handleKey(key(KeyEvent.KEYCODE_DPAD_RIGHT)))
            assertEquals(TransportAction.NEXT, v.focusedAction)
            assertTrue(v.handleKey(key(KeyEvent.KEYCODE_DPAD_CENTER)))
            assertEquals(listOf(TransportAction.NEXT), fired)
        }
    }

    @Test fun controlsAutoHideAfterTheDelayAndInputRestartsIt() {
        val v = view(layout = true)
        onMain { v.hideDelayMs = 400; v.bind(info()); v.revealControls() }
        assertTrue(v.controlsVisible)
        SystemClock.sleep(250)
        onMain { assertTrue(v.handleKey(key(KeyEvent.KEYCODE_DPAD_LEFT))) }   // restarts the 400 ms timer
        SystemClock.sleep(250)
        instr.waitForIdleSync()
        assertTrue(v.controlsVisible)
        SystemClock.sleep(300)
        instr.waitForIdleSync()
        assertFalse(v.controlsVisible)
        assertEquals(NowPlayingView.HIDE_MS, 4_000L)
    }

    @Test fun startStopAndReducedMotion() {
        val v = view(layout = true)
        onMain {
            v.bind(info())
            assertFalse(v.isAnimating)
            v.start()
            assertTrue(v.isAnimating)
            assertTrue(v.auraVisible)
            // Canvas Aura: progress rides on Aura frames, so no separate 4 Hz ticker (one combined frame stream).
            assertTrue(v.progressOnAuraFrames)
            assertFalse(v.tickerPending)
            v.reducedMotion = true
            assertFalse(v.progressOnAuraFrames)
            assertFalse(v.isAnimating)
            assertFalse(v.auraVisible)
            assertTrue(v.tickerPending)   // 1 Hz progress only
            v.reducedMotion = false
            assertTrue(v.isAnimating)
            assertTrue(v.progressOnAuraFrames)
            v.stop()
            assertFalse(v.progressOnAuraFrames)
            assertFalse(v.isAnimating)
            assertFalse(v.tickerPending)   // no frames while stopped
        }
    }

    @Test fun pausedIsStillAndProgressFollowsAuraFramesOnlyWhilePlaying() {
        val v = view(layout = true)
        onMain {
            v.bind(info())
            v.start()
            assertTrue(v.progressOnAuraFrames)
            v.bind(info(state = PlaybackState.PAUSED))
            assertFalse(v.isAnimating)
            assertFalse(v.progressOnAuraFrames)
            assertTrue(v.tickerPending)       // 1 Hz static ticker; invalidates only on a visible change
            v.bind(info())
            assertTrue(v.isAnimating)
            assertTrue(v.progressOnAuraFrames)
            assertFalse(v.tickerPending)
            v.release()
            assertFalse(v.progressOnAuraFrames)
            assertFalse(v.tickerPending)
        }
    }

    @Test fun artworkIsBoundedToCurrentPlusPreviousAndReleaseIsIdempotent() {
        val v = view(layout = true)
        val a = art(); val b = art()
        onMain {
            v.setPalette(AuraPalettes.EMBER, false)
            v.bind(info(artwork = a))
            v.bind(info(title = "Other Track", artwork = b))
            assertTrue(v.heldArtwork <= 2)
            assertTrue(v.ownedBitmaps <= 2)
        }
        SystemClock.sleep(1_000)   // cross-fades (≤ 700 ms) finish
        instr.waitForIdleSync()
        onMain {
            assertEquals(1, v.heldArtwork)
            assertEquals(1, v.ownedBitmaps)
            v.start()
            v.release(); v.release()
            assertTrue(v.isReleased)
            assertFalse(v.isAnimating)
            assertEquals(0, v.heldArtwork)
            assertEquals(0, v.ownedBitmaps)
            // Calls after release are ignored, never crash.
            v.bind(info(artwork = a)); v.start(); v.revealControls()
            assertFalse(v.isAnimating)
            assertFalse(v.handleKey(key(KeyEvent.KEYCODE_DPAD_CENTER)))
            assertEquals(0, v.heldArtwork)
        }
        assertFalse(a.isRecycled)   // provider-owned bitmaps are never recycled by the view
    }

    @Test fun drawsAllStatesWithoutCrashing() {
        val v = view(layout = true)
        val bmp = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888).also { bitmaps += it }
        val states = listOf(null, info(artwork = art()), info(artwork = null), info(state = PlaybackState.PAUSED), info(title = null, artist = null, album = null))
        for (s in states) onMain {
            v.bind(s)
            v.measure(exact(1280), exact(720)); v.layout(0, 0, 1280, 720)
            v.draw(Canvas(bmp))
        }
    }
}
