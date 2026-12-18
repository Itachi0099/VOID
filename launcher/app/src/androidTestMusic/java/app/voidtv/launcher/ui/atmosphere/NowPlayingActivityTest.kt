package app.voidtv.launcher.ui.atmosphere

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.voidtv.launcher.BuildConfig
import app.voidtv.launcher.R
import app.voidtv.launcher.VoidApp
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackProvider
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.core.media.ProviderStatus
import app.voidtv.launcher.core.media.SPOTIFY_TV
import app.voidtv.launcher.core.media.Transport
import app.voidtv.launcher.ui.home.HomeActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Music edition: Now Playing lifecycle and the keep-screen-on flag, with an injected fake provider delivering
 * genuine-shaped (SPOTIFY_TV, isMock=false) synthetic playback. Test-only data; no real session is involved.
 */
@RunWith(AndroidJUnit4::class)
class NowPlayingActivityTest {

    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext

    /**
     * Synthetic session shared by every controller (Home and Now Playing each get their own provider instance, like the
     * real factory). Each instance re-delivers the current value on start, as the real provider does.
     */
    private class FakeSession : Transport {
        var current: PlaybackInfo? = null
        val started = LinkedHashSet<Instance>()
        var playPauses = 0
        override fun playPause() { playPauses++ }
        override fun previous() = Unit
        override fun next() = Unit
        val listening: Boolean get() = started.isNotEmpty()

        inner class Instance : PlaybackProvider {
            override val status = ProviderStatus.READY
            var listener: ((PlaybackInfo?) -> Unit)? = null
            override fun start(listener: (PlaybackInfo?) -> Unit) { this.listener = listener; started += this; listener(current) }
            override fun stop() { listener = null; started -= this }
            override fun transport(): Transport = this@FakeSession
        }
    }

    private val fake = FakeSession()
    @Volatile private var access = true

    private fun synthetic(state: PlaybackState = PlaybackState.PLAYING, canPlayPause: Boolean = true) = PlaybackInfo(
        state = state, sourcePackage = SPOTIFY_TV, title = "SYNTHETIC TEST TRACK", artist = "Synthetic Artist",
        album = "Synthetic Album", positionMs = 5_000, positionUpdatedAtMs = SystemClock.elapsedRealtime(),
        durationMs = 180_000, isMock = false, canPlayPause = canPlayPause, canNext = true,
    )

    @Before fun setUp() {
        assertTrue(BuildConfig.MUSIC)
        ctx.getSharedPreferences("void_prefs", 0).edit().clear().commit()
        (ctx.applicationContext as VoidApp).prefs.reset()
        AtmosphereFactory.provider = { fake.Instance() }
        AtmosphereFactory.accessGranted = { access }
        fake.current = synthetic()
    }

    @After fun tearDown() {
        AtmosphereFactory.reset()
        (ctx.applicationContext as VoidApp).prefs.reset()
    }

    private fun settle() { instr.waitForIdleSync(); Thread.sleep(300); instr.waitForIdleSync() }

    private fun launch(): ActivityScenario<NowPlayingActivity> =
        ActivityScenario.launch<NowPlayingActivity>(NowPlayingActivity.intent(ctx)).also { settle() }

    private fun keepsOn(a: Activity): Boolean {
        var on = false
        instr.runOnMainSync { on = a.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0 }
        return on
    }

    private fun activity(s: ActivityScenario<NowPlayingActivity>): NowPlayingActivity {
        var a: NowPlayingActivity? = null
        s.onActivity { a = it }
        return a!!
    }

    private fun emit(p: PlaybackInfo?) {
        fake.current = p
        instr.runOnMainSync { fake.started.toList().forEach { it.listener?.invoke(p) } }
        settle()
    }

    @Test fun manifestDeclaresNotExportedActivity() {
        @Suppress("DEPRECATION")
        val acts = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_ACTIVITIES).activities.orEmpty()
        val np: ActivityInfo? = acts.firstOrNull { it.name == NowPlayingActivity::class.java.name }
        assertNotNull(np)
        assertFalse(np!!.exported)
    }

    @Test fun setWhilePlayingClearedOnPausedPlayback() = launch().use { s ->
        val a = activity(s)
        assertTrue(keepsOn(a))
        emit(synthetic(PlaybackState.PAUSED))
        assertFalse(keepsOn(a))
        emit(synthetic())
        assertTrue(keepsOn(a))
    }

    @Test fun clearedOnStopAndNullPlayback() = launch().use { s ->
        val a = activity(s)
        emit(synthetic(PlaybackState.STOPPED))
        assertFalse(keepsOn(a))
        emit(synthetic())
        assertTrue(keepsOn(a))
        emit(null)
        assertFalse(keepsOn(a))
        // Fallback after the grace period, still not finished abruptly.
        Thread.sleep(AtmosphereController.LOSS_GRACE_MS + 500); settle()
        assertFalse(a.isFinishing)
        assertFalse(keepsOn(a))
    }

    @Test fun clearedOnAccessRevoked() = launch().use { s ->
        val a = activity(s)
        assertTrue(keepsOn(a))
        access = false
        emit(synthetic())  // provider status change: access is re-checked
        assertFalse(keepsOn(a))
        // ... and on resume.
        s.moveToState(Lifecycle.State.STARTED); s.moveToState(Lifecycle.State.RESUMED); settle()
        assertFalse(keepsOn(a))
        access = true
        s.moveToState(Lifecycle.State.STARTED); s.moveToState(Lifecycle.State.RESUMED); settle()
        assertTrue(keepsOn(a))
    }

    @Test fun clearedInReducedMotion() = launch().use { s ->
        val a = activity(s)
        instr.runOnMainSync { a.atmosphere.setReducedMotion(true) }
        assertFalse(keepsOn(a))
        instr.runOnMainSync { a.atmosphere.setReducedMotion(false) }
        assertTrue(keepsOn(a))
        // From VOID's setting, applied on resume.
        val app = ctx.applicationContext as VoidApp
        app.prefs.setSettings(app.prefs.settings().copy(reducedMotion = true))
        s.moveToState(Lifecycle.State.STARTED); s.moveToState(Lifecycle.State.RESUMED); settle()
        assertFalse(keepsOn(a))
    }

    @Test fun clearedOnActivityPauseAndRestoredOnResume() = launch().use { s ->
        val a = activity(s)
        s.moveToState(Lifecycle.State.STARTED)  // onPause
        settle()
        assertFalse(keepsOn(a))
        assertFalse(fake.listening)              // provider stopped
        s.moveToState(Lifecycle.State.CREATED)  // onStop: scene released
        settle()
        assertFalse(keepsOn(a))
        s.moveToState(Lifecycle.State.RESUMED)
        settle()
        assertTrue(keepsOn(a))
    }

    @Test fun clearedWhenAnotherActivityCoversIt() = launch().use { s ->
        val a = activity(s)
        assertTrue(keepsOn(a))
        val monitor = instr.addMonitor(HomeActivity::class.java.name, null, false)
        ctx.startActivity(Intent(ctx, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val home = instr.waitForMonitorWithTimeout(monitor, 5_000)
        settle()
        assertFalse(keepsOn(a))
        home?.finish()
        instr.removeMonitor(monitor)
    }

    @Test fun backFinishesAndClears() = launch().use { s ->
        val a = activity(s)
        assertTrue(keepsOn(a))
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        settle()
        assertFalse(keepsOn(a))
        assertTrue(a.isFinishing || a.isDestroyed)
    }

    @Test fun recreationClearsOldWindowAndReappliesOnlyWhenEligible() = launch().use { s ->
        val old = activity(s)
        s.recreate(); settle()
        val fresh = activity(s)
        assertTrue(old !== fresh)
        assertFalse(keepsOn(old))
        assertTrue(keepsOn(fresh))
        emit(synthetic(PlaybackState.PAUSED))
        assertFalse(keepsOn(fresh))
    }

    @Test fun volumeAndMediaKeysAreNotConsumed() = launch().use { s ->
        val a = activity(s)
        val codes = intArrayOf(
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE,
        )
        instr.runOnMainSync {
            for (c in codes) {
                assertFalse(a.atmosphere.dispatchKey(KeyEvent(KeyEvent.ACTION_DOWN, c)))
                assertFalse(a.atmosphere.dispatchKey(KeyEvent(KeyEvent.ACTION_UP, c)))
            }
        }
        assertEquals(0, fake.playPauses)
    }

    @Test fun transportOnlyForAdvertisedActions() = launch().use { s ->
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER); settle()  // first key only reveals the controls
        assertEquals(0, fake.playPauses)
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER); settle()  // activates the focused play/pause
        assertEquals(1, fake.playPauses)
        emit(synthetic(canPlayPause = false))
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER); settle()
        assertEquals(1, fake.playPauses)
        assertTrue(keepsOn(activity(s)))
    }

    @Test fun homeEntryAppearsForGenuinePlaybackAndOpensNowPlaying() {
        ActivityScenario.launch(HomeActivity::class.java).use { home ->
            settle()
            var entry: View? = null
            home.onActivity { entry = it.findViewById(R.id.btn_now_playing) }
            assertEquals(View.VISIBLE, entry!!.visibility)
            var homeAct: Activity? = null
            home.onActivity { homeAct = it }
            assertFalse(keepsOn(homeAct!!))

            val monitor: Instrumentation.ActivityMonitor = instr.addMonitor(NowPlayingActivity::class.java.name, null, false)
            instr.runOnMainSync { entry!!.performClick() }
            val np = instr.waitForMonitorWithTimeout(monitor, 5_000)
            instr.removeMonitor(monitor)
            assertNotNull(np)
            settle()
            assertTrue(keepsOn(np))
            instr.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK); settle()
            assertFalse(keepsOn(np))
            assertTrue(np.isFinishing || np.isDestroyed)

            // Paused still offers the entry; loss hides it.
            emit(synthetic(PlaybackState.PAUSED))
            assertEquals(View.VISIBLE, entry!!.visibility)
            emit(null)
            assertEquals(View.GONE, entry!!.visibility)
        }
    }

    @Test fun homeEntryHiddenWithoutAccess() {
        access = false
        ActivityScenario.launch(HomeActivity::class.java).use { home ->
            settle()
            home.onActivity { assertEquals(View.GONE, it.findViewById<View>(R.id.btn_now_playing).visibility) }
        }
    }

    @Test fun nowPlayingWithoutExplicitEntryNeverKeepsScreenOn() {
        val i = Intent(ctx, NowPlayingActivity::class.java)
        ActivityScenario.launch<NowPlayingActivity>(i).use { s ->
            settle()
            assertFalse(keepsOn(activity(s)))
        }
    }
}
