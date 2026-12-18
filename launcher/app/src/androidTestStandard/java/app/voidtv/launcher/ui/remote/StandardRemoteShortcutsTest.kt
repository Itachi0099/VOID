package app.voidtv.launcher.ui.remote

import android.app.Activity
import android.os.SystemClock
import android.view.KeyEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.voidtv.launcher.BuildConfig
import app.voidtv.launcher.VoidApp
import app.voidtv.launcher.ui.home.HomeActivity
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Standard edition: YELLOW (default Now Playing) is consumed with a short notice and never opens anything. */
@RunWith(AndroidJUnit4::class)
class StandardRemoteShortcutsTest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val app get() = instr.targetContext.applicationContext as VoidApp

    @After fun tearDown() = app.prefs.reset()

    @Test fun yellowIsNotInThisEdition(): Unit = ActivityScenario.launch(HomeActivity::class.java).use { s ->
        assertFalse(BuildConfig.MUSIC)
        app.prefs.reset()
        instr.waitForIdleSync(); Thread.sleep(400); instr.waitForIdleSync()
        var a: Activity? = null
        s.onActivity { a = it }
        var called = false
        val target = object : RemoteTarget {
            override val nowPlayingAvailable = true
            override fun goHome() { called = true }
            override fun enterCinema() { called = true }
            override fun openNowPlaying() { called = true }
        }
        val t = SystemClock.uptimeMillis()
        instr.runOnMainSync {
            assertTrue(RemoteKeys.dispatch(a!!, KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_YELLOW, 0), target))
            assertTrue(RemoteKeys.dispatch(a!!, KeyEvent(t, t, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PROG_YELLOW, 0), target))
        }
        assertFalse(called)
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_PROG_YELLOW)
        instr.waitForIdleSync(); Thread.sleep(400)
        s.onActivity { assertFalse(it.isFinishing) }
    }
}
