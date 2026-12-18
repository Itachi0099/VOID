package app.voidtv.launcher.ui.remote

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import app.voidtv.launcher.R
import app.voidtv.launcher.VoidApp
import app.voidtv.launcher.core.remote.RemoteAction
import app.voidtv.launcher.core.remote.RemoteShortcuts
import app.voidtv.launcher.ui.home.HomeActivity
import app.voidtv.launcher.ui.settings.SettingsActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** v0.8.1 remote colour buttons on the real UI (both editions). Key events are injected; no TV involved. */
@RunWith(AndroidJUnit4::class)
class RemoteShortcutsTest {

    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private val app get() = ctx.applicationContext as VoidApp

    @Before fun setUp() {
        ctx.getSharedPreferences("void_prefs", 0).edit().clear().commit()
        app.prefs.reset()
    }

    @After fun tearDown() = app.prefs.reset()

    private fun settle(ms: Long = 400) { instr.waitForIdleSync(); Thread.sleep(ms); instr.waitForIdleSync() }

    private fun setRemote(r: RemoteShortcuts) = app.prefs.setSettings(app.prefs.settings().copy(remote = r))

    private fun resumed(): Activity? {
        var out: Activity? = null
        instr.runOnMainSync {
            out = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull()
        }
        return out
    }

    private fun alpha(a: Activity, id: Int): Float {
        var v = 0f
        instr.runOnMainSync { v = a.findViewById<View>(id).alpha }
        return v
    }

    private fun key(action: Int, code: Int, repeat: Int = 0, flags: Int = 0): KeyEvent {
        val t = SystemClock.uptimeMillis()
        return KeyEvent(t, t, action, code, repeat, 0, -1, 0, flags)
    }

    /**
     * Home started like the stock launcher does, finished by hand afterwards. (ActivityScenario cannot close a
     * singleTask activity that was brought back with onNewIntent from another screen: it times out.)
     */
    private fun withHome(block: (Activity) -> Unit) {
        val m = instr.addMonitor(HomeActivity::class.java.name, null, false)
        ctx.startActivity(Intent(ctx, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val home = instr.waitForMonitorWithTimeout(m, 5_000)
        instr.removeMonitor(m)
        assertNotNull(home)
        settle()
        try { block(home) } finally { instr.runOnMainSync { home.finish() }; settle() }
    }

    /** Opens VOID Settings from Home, as the Settings button does (same task). */
    private fun openSettings(home: Activity): Activity {
        val m = instr.addMonitor(SettingsActivity::class.java.name, null, false)
        instr.runOnMainSync { home.startActivity(Intent(home, SettingsActivity::class.java)) }
        val s = instr.waitForMonitorWithTimeout(m, 5_000)
        instr.removeMonitor(m)
        assertNotNull(s)
        settle()
        return s
    }

    @Test fun blueOnHomeEntersCinemaAndRedWakes(): Unit = ActivityScenario.launch(HomeActivity::class.java).use { s ->
        settle()
        var home: Activity? = null
        s.onActivity { home = it }
        assertEquals(1f, alpha(home!!, R.id.top_controls), 0.01f)
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_PROG_BLUE); settle(1_000)
        assertEquals(0f, alpha(home!!, R.id.top_controls), 0.01f)
        assertEquals(0f, alpha(home!!, R.id.dock), 0.01f)
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_PROG_RED); settle(600)
        assertEquals(1f, alpha(home!!, R.id.top_controls), 0.01f)
        assertFalse(home!!.isFinishing)
    }

    @Test fun blueOffDoesNothing(): Unit = ActivityScenario.launch(HomeActivity::class.java).use { s ->
        setRemote(RemoteShortcuts(blue = RemoteAction.OFF))
        settle()
        var home: Activity? = null
        s.onActivity { home = it }
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_PROG_BLUE); settle(1_000)
        assertEquals(1f, alpha(home!!, R.id.top_controls), 0.01f)
    }

    @Test fun redOnHomeClosesDrawer(): Unit = ActivityScenario.launch(HomeActivity::class.java).use { s ->
        settle()
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN); settle(800) // dock → drawer
        s.onActivity { assertEquals(View.VISIBLE, it.findViewById<View>(R.id.drawer_root)?.visibility) }
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_PROG_RED); settle(800)
        s.onActivity {
            assertTrue(it.findViewById<View>(R.id.drawer_root)?.visibility != View.VISIBLE)
            assertFalse(it.isFinishing)
        }
    }

    @Test fun redFromSettingsReturnsHome() = withHome { home ->
        val settings = openSettings(home)
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_PROG_RED); settle(800)
        assertTrue(settings.isFinishing || settings.isDestroyed)
        assertTrue(resumed() is HomeActivity)
    }

    @Test fun blueFromSettingsReturnsHomeInCinema() = withHome { home ->
        val settings = openSettings(home)
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_PROG_BLUE); settle(1_200)
        assertTrue(settings.isFinishing || settings.isDestroyed)
        assertTrue(resumed() === home)
        assertEquals(0f, alpha(home, R.id.top_controls), 0.01f)
    }

    @Test fun heldKeyActsExactlyOnce() = withHome { home ->
        val settings = openSettings(home)
        val m = instr.addMonitor(HomeActivity::class.java.name, null, false)
        val code = KeyEvent.KEYCODE_PROG_RED
        val consumed = ArrayList<Boolean>()
        // Delivered straight to Settings so every event of the hold reaches the same screen.
        instr.runOnMainSync {
            consumed += settings.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, code))
            for (r in 1..20) {
                val flags = if (r == 1) KeyEvent.FLAG_LONG_PRESS else 0
                consumed += settings.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, code, repeat = r, flags = flags))
            }
            consumed += settings.dispatchKeyEvent(key(KeyEvent.ACTION_UP, code))
        }
        settle(800)
        assertEquals(1, m.hits)
        instr.removeMonitor(m)
        assertTrue(consumed.all { it })
    }

    @Test fun otherKeysAndOffButtonsAreNeverConsumed(): Unit = ActivityScenario.launch(HomeActivity::class.java).use { s ->
        settle()
        var a: Activity? = null
        s.onActivity { a = it }
        val target = object : RemoteTarget {
            override val nowPlayingAvailable = true
            override fun goHome() = throw AssertionError("not expected")
            override fun enterCinema() = throw AssertionError("not expected")
            override fun openNowPlaying() = throw AssertionError("not expected")
        }
        val codes = intArrayOf(
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_SEARCH, KeyEvent.KEYCODE_VOICE_ASSIST, KeyEvent.KEYCODE_ASSIST,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_TV_INPUT, KeyEvent.KEYCODE_GUIDE,
        )
        instr.runOnMainSync {
            for (c in codes) for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
                assertFalse("key $c", RemoteKeys.dispatch(a!!, key(action, c), target))
            }
        }
        setRemote(RemoteShortcuts(RemoteAction.OFF, RemoteAction.OFF, RemoteAction.OFF, RemoteAction.OFF))
        instr.runOnMainSync {
            for (c in KeyEvent.KEYCODE_PROG_RED..KeyEvent.KEYCODE_PROG_BLUE) {
                assertFalse(RemoteKeys.dispatch(a!!, key(KeyEvent.ACTION_DOWN, c), target))
                assertFalse(RemoteKeys.dispatch(a!!, key(KeyEvent.ACTION_UP, c), target))
            }
        }
    }

    @Test fun greenWithoutSpotifyIsHandledGracefully(): Unit = ActivityScenario.launch(HomeActivity::class.java).use { s ->
        settle()
        val spotifyInstalled = ctx.packageManager.getLeanbackLaunchIntentForPackage("com.spotify.tv.android") != null
        if (spotifyInstalled) return@use // emulator image has no Spotify; nothing to check otherwise
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_PROG_GREEN); settle(600)
        s.onActivity { assertFalse(it.isFinishing) }
        assertTrue(resumed() is HomeActivity)
    }

    @Test fun settingsRemotePageCyclesActions(): Unit = ActivityScenario.launch(SettingsActivity::class.java).use { sc ->
        settle()
        var settings: Activity? = null
        sc.onActivity { settings = it }
        // Main page → "Remote buttons" row (found by walking down the list).
        var guard = 0
        while (guard++ < 30) {
            var title: String? = null
            instr.runOnMainSync {
                title = settings?.currentFocus?.findViewById<android.widget.TextView>(R.id.row_title)?.text?.toString()
            }
            if (title == ctx.getString(R.string.s_remote)) break
            instr.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN); settle(150)
        }
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER); settle()
        // First row = Red button (VOID Home) → OK cycles to Spotify.
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER); settle()
        assertEquals(RemoteAction.SPOTIFY, app.prefs.settings().remote.red)
        assertEquals(RemoteShortcuts().blue, app.prefs.settings().remote.blue)
    }
}
