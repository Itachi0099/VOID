package app.voidtv.launcher.platform.media

import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState as AndroidPlaybackState
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.voidtv.launcher.BuildConfig
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.core.media.ProviderStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Music edition, EMULATOR ONLY. Needs notification access granted to VoidNotificationListener from the host shell first:
 *   adb -s emulator-5556 shell cmd notification allow_listener \
 *     app.voidtv.launcher/app.voidtv.launcher.platform.media.VoidNotificationListener
 * The test owns its MediaSession (created with the app's context, so its package is app.voidtv.launcher) and checks the
 * real MediaSessionManager path delivers genuine (isMock=false) PLAYING/PAUSED and the title. Skipped if access is off.
 */
@RunWith(AndroidJUnit4::class)
class MediaSessionPlaybackProviderTest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private lateinit var session: MediaSession
    private lateinit var provider: MediaSessionPlaybackProvider
    private val events = LinkedBlockingQueue<Any>()

    private object Null

    @Before
    fun setUp() {
        assertTrue(BuildConfig.MUSIC)
        assumeTrue("notification access not granted on this device", NotificationAccess.granted(ctx))
        instr.runOnMainSync {
            session = MediaSession(ctx, "void-test")
            session.setMetadata(meta("Test Track"))
            session.setPlaybackState(state(AndroidPlaybackState.STATE_PLAYING))
            session.isActive = true
            provider = MediaSessionPlaybackProvider(ctx, NotificationAccess.component(ctx), targetPackage = ctx.packageName)
        }
    }

    @After
    fun tearDown() {
        if (!::session.isInitialized) return
        instr.runOnMainSync { provider.stop(); session.release() }
    }

    private fun meta(title: String) = MediaMetadata.Builder()
        .putString(MediaMetadata.METADATA_KEY_TITLE, title)
        .putString(MediaMetadata.METADATA_KEY_ARTIST, "Test Artist")
        .putLong(MediaMetadata.METADATA_KEY_DURATION, 180_000)
        .build()

    private fun state(s: Int) = AndroidPlaybackState.Builder()
        .setActions(AndroidPlaybackState.ACTION_PLAY_PAUSE)
        .setState(s, 1_000, 1f)
        .build()

    /** Waits for the first non-null snapshot matching [pred]. */
    private fun await(pred: (PlaybackInfo) -> Boolean): PlaybackInfo {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (true) {
            val left = deadline - System.nanoTime()
            check(left > 0) { "timed out waiting for playback event" }
            val e = events.poll(left, TimeUnit.NANOSECONDS) ?: continue
            if (e is PlaybackInfo && pred(e)) return e
        }
    }

    @Test
    fun deliversGenuinePlayingPausedAndTitle() {
        instr.runOnMainSync {
            provider.start { info -> events.add(info ?: Null) }
            assertEquals(ProviderStatus.READY, provider.status)
        }

        val playing = await { it.state == PlaybackState.PLAYING }
        assertEquals("Test Track", playing.title)
        assertEquals("Test Artist", playing.artist)
        assertEquals(ctx.packageName, playing.sourcePackage)
        assertEquals(180_000L, playing.durationMs)
        assertFalse(playing.isMock)

        instr.runOnMainSync { session.setPlaybackState(state(AndroidPlaybackState.STATE_PAUSED)) }
        val paused = await { it.state == PlaybackState.PAUSED }
        assertFalse(paused.isMock)

        instr.runOnMainSync {
            session.setMetadata(meta("Second Track"))
            session.setPlaybackState(state(AndroidPlaybackState.STATE_PLAYING))
        }
        val next = await { it.state == PlaybackState.PLAYING && it.title == "Second Track" }
        assertFalse(next.isMock)

        // stop() unregisters: further session changes produce no events.
        instr.runOnMainSync { provider.stop() }
        events.clear()
        instr.runOnMainSync { session.setPlaybackState(state(AndroidPlaybackState.STATE_PAUSED)) }
        assertEquals(null, events.poll(1, TimeUnit.SECONDS))
    }

    @Test
    fun ignoresOtherPackages() {
        val other = MediaSessionPlaybackProvider(ctx, NotificationAccess.component(ctx), targetPackage = "invalid.void.no_such_package")
        instr.runOnMainSync { other.start { info -> events.add(info ?: Null) } }
        assertEquals(Null, events.poll(5, TimeUnit.SECONDS))
        instr.runOnMainSync { other.stop() }
    }
}
