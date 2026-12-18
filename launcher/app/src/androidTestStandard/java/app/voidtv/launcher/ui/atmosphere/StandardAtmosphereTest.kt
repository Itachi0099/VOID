package app.voidtv.launcher.ui.atmosphere

import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.voidtv.launcher.BuildConfig
import app.voidtv.launcher.R
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackProvider
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.core.media.ProviderStatus
import app.voidtv.launcher.core.media.SPOTIFY_TV
import app.voidtv.launcher.ui.home.HomeActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Standard edition: no Now Playing activity, and the Home entry never appears — even if playback were injected. */
@RunWith(AndroidJUnit4::class)
class StandardAtmosphereTest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext

    @After fun tearDown() = AtmosphereFactory.reset()

    @Test fun noNowPlayingActivityInManifest() {
        assertFalse(BuildConfig.MUSIC)
        @Suppress("DEPRECATION")
        val acts = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_ACTIVITIES).activities.orEmpty()
        assertTrue(acts.none { it.name == NowPlayingActivity::class.java.name })
    }

    @Test fun homeEntryNeverShownAndScreenOnNeverSet() {
        var started = 0
        AtmosphereFactory.accessGranted = { true }
        AtmosphereFactory.provider = {
            object : PlaybackProvider {
                override val status = ProviderStatus.READY
                override fun start(listener: (PlaybackInfo?) -> Unit) {
                    started++
                    listener(PlaybackInfo(PlaybackState.PLAYING, SPOTIFY_TV, title = "SYNTHETIC", positionUpdatedAtMs = SystemClock.elapsedRealtime()))
                }
                override fun stop() = Unit
            }
        }
        ActivityScenario.launch(HomeActivity::class.java).use { s ->
            instr.waitForIdleSync(); Thread.sleep(400); instr.waitForIdleSync()
            s.onActivity {
                assertEquals(View.GONE, it.findViewById<View>(R.id.btn_now_playing).visibility)
                assertEquals(0, it.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        assertEquals(0, started)
    }
}
