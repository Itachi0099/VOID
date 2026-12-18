package app.voidtv.launcher.ui.remote

import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import app.voidtv.launcher.BuildConfig
import app.voidtv.launcher.R
import app.voidtv.launcher.VoidApp
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackProvider
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.core.media.ProviderStatus
import app.voidtv.launcher.core.media.SPOTIFY_TV
import app.voidtv.launcher.ui.atmosphere.AtmosphereFactory
import app.voidtv.launcher.ui.atmosphere.NowPlayingActivity
import app.voidtv.launcher.ui.home.HomeActivity
import app.voidtv.launcher.ui.settings.SettingsActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Music edition: YELLOW opens Now Playing only for genuine-shaped synthetic Spotify playback (injected fake provider). */
@RunWith(AndroidJUnit4::class)
class MusicRemoteShortcutsTest {

    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private val app get() = ctx.applicationContext as VoidApp
    @Volatile private var playback: PlaybackInfo? = null

    @Before fun setUp() {
        assertTrue(BuildConfig.MUSIC)
        ctx.getSharedPreferences("void_prefs", 0).edit().clear().commit()
        app.prefs.reset()
        AtmosphereFactory.accessGranted = { true }
        AtmosphereFactory.provider = {
            object : PlaybackProvider {
                override val status = ProviderStatus.READY
                override fun start(listener: (PlaybackInfo?) -> Unit) = listener(playback)
                override fun stop() = Unit
            }
        }
    }

    @After fun tearDown() {
        AtmosphereFactory.reset()
        app.prefs.reset()
    }

    private fun synthetic(state: PlaybackState) = PlaybackInfo(
        state = state, sourcePackage = SPOTIFY_TV, title = "SYNTHETIC TEST TRACK", positionMs = 1_000,
        positionUpdatedAtMs = SystemClock.elapsedRealtime(), durationMs = 180_000, isMock = false,
    )

    private fun settle(ms: Long = 400) { instr.waitForIdleSync(); Thread.sleep(ms); instr.waitForIdleSync() }

    private fun resumed(): Activity? {
        var out: Activity? = null
        instr.runOnMainSync {
            out = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull()
        }
        return out
    }

    /** Home started like the stock launcher does, finished by hand (see RemoteShortcutsTest.withHome). */
    private fun withHome(block: (Activity) -> Unit) {
        val m = instr.addMonitor(HomeActivity::class.java.name, null, false)
        ctx.startActivity(Intent(ctx, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val home = instr.waitForMonitorWithTimeout(m, 5_000)
        instr.removeMonitor(m)
        assertNotNull(home)
        settle()
        try { block(home) } finally { instr.runOnMainSync { home.finish() }; settle() }
    }

    private fun yellowOpensNowPlaying(): Activity? {
        val m = instr.addMonitor(NowPlayingActivity::class.java.name, null, false)
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_PROG_YELLOW)
        val np = instr.waitForMonitorWithTimeout(m, 2_500)
        instr.removeMonitor(m)
        settle()
        return np
    }

    @Test fun yellowOpensNowPlayingWhilePlaying() {
        playback = synthetic(PlaybackState.PLAYING)
        withHome {
            val np = yellowOpensNowPlaying()
            assertNotNull(np)
            // RED inside Now Playing returns to VOID Home.
            instr.sendKeyDownUpSync(KeyEvent.KEYCODE_PROG_RED); settle(800)
            assertTrue(np!!.isFinishing || np.isDestroyed)
            assertTrue(resumed() is HomeActivity)
        }
    }

    @Test fun yellowOpensNowPlayingWhilePaused() {
        playback = synthetic(PlaybackState.PAUSED)
        withHome {
            val np = yellowOpensNowPlaying()
            assertNotNull(np)
            instr.runOnMainSync { np!!.finish() }; settle()
        }
    }

    @Test fun yellowWithNothingPlayingStaysHome() {
        playback = null
        withHome {
            assertNull(yellowOpensNowPlaying())
            assertTrue(resumed() is HomeActivity)
        }
    }

    @Test fun yellowFromSettingsOpensNowPlayingViaHome() {
        playback = synthetic(PlaybackState.PLAYING)
        withHome { home ->
            val m = instr.addMonitor(SettingsActivity::class.java.name, null, false)
            instr.runOnMainSync { home.startActivity(Intent(home, SettingsActivity::class.java)) }
            val settings = instr.waitForMonitorWithTimeout(m, 5_000)
            instr.removeMonitor(m)
            assertNotNull(settings)
            settle()
            val np = yellowOpensNowPlaying()
            assertNotNull(np)
            assertTrue(settings.isFinishing || settings.isDestroyed)
            instr.runOnMainSync { np!!.finish() }; settle()
        }
    }

    @Test fun blueFromNowPlayingGoesHome() {
        playback = synthetic(PlaybackState.PLAYING)
        withHome {
            val np = yellowOpensNowPlaying()
            assertNotNull(np)
            instr.sendKeyDownUpSync(KeyEvent.KEYCODE_PROG_BLUE); settle(1_200)
            assertTrue(np!!.isFinishing || np.isDestroyed)
            val home = resumed()
            assertTrue(home is HomeActivity)
            var alpha = 1f
            instr.runOnMainSync { alpha = home!!.findViewById<android.view.View>(R.id.top_controls).alpha }
            assertEquals(0f, alpha, 0.01f)
        }
    }
}
