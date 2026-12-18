package app.voidtv.launcher.platform.remote

import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.view.KeyEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.voidtv.launcher.VoidApp
import app.voidtv.launcher.core.remote.RemoteAction
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Global red button policy (music edition). The real key path is TV-only: `input keyevent` never reaches a11y services. */
@RunWith(AndroidJUnit4::class)
class VoidRemoteServiceTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val app = ctx.applicationContext as VoidApp
    private lateinit var saved: app.voidtv.launcher.core.VoidSettings
    private val acted = ArrayList<RemoteAction>()

    @Before fun save() { saved = app.prefs.settings() }
    @After fun restore() { app.prefs.setSettings(saved) }

    private fun red(a: RemoteAction) = app.prefs.setSettings(saved.copy(remote = saved.remote.copy(red = a)))
    private fun key(code: Int, action: Int = KeyEvent.ACTION_DOWN, repeat: Int = 0, flags: Int = 0) =
        KeyEvent(0L, 0L, action, code, repeat, 0, -1, 0, flags)
    private fun handle(e: KeyEvent) = VoidRemoteService.handle(ctx, e) { acted += it }

    @Test fun otherKeysAlwaysPassThrough() {
        red(RemoteAction.HOME)
        for (code in intArrayOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_SEARCH, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_PROG_GREEN, KeyEvent.KEYCODE_PROG_YELLOW, KeyEvent.KEYCODE_PROG_BLUE)) {
            assertFalse(handle(key(code)))
            assertFalse(handle(key(code, repeat = 5, flags = KeyEvent.FLAG_LONG_PRESS)))
            assertFalse(handle(key(code, KeyEvent.ACTION_UP)))
        }
        assertTrue(acted.isEmpty())
    }

    @Test fun heldRedActsExactlyOnce() {
        red(RemoteAction.HOME)
        assertTrue(handle(key(KeyEvent.KEYCODE_PROG_RED)))
        for (r in 1..30) assertTrue(handle(key(KeyEvent.KEYCODE_PROG_RED, repeat = r, flags = if (r > 10) KeyEvent.FLAG_LONG_PRESS else 0)))
        assertTrue(handle(key(KeyEvent.KEYCODE_PROG_RED, KeyEvent.ACTION_UP)))
        assertEquals(listOf(RemoteAction.HOME), acted)
    }

    @Test fun redOffIsAnEmergencySwitch() {
        red(RemoteAction.OFF)
        assertFalse(handle(key(KeyEvent.KEYCODE_PROG_RED)))
        assertFalse(handle(key(KeyEvent.KEYCODE_PROG_RED, KeyEvent.ACTION_UP)))
        assertTrue(acted.isEmpty())
    }

    @Test fun redFollowsItsInAppAssignment() {
        red(RemoteAction.SPOTIFY); handle(key(KeyEvent.KEYCODE_PROG_RED))
        red(RemoteAction.CINEMA); handle(key(KeyEvent.KEYCODE_PROG_RED))
        assertEquals(listOf(RemoteAction.SPOTIFY, RemoteAction.CINEMA), acted)
    }

    @Test fun declaredKeyFilterOnlyNoWindowContentNotEnabledByDefault() {
        @Suppress("DEPRECATION")
        val si: ServiceInfo = ctx.packageManager.getServiceInfo(VoidRemoteService.component(ctx), PackageManager.GET_META_DATA)
        assertEquals("android.permission.BIND_ACCESSIBILITY_SERVICE", si.permission)
        val am = ctx.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        val info = am.getInstalledAccessibilityServiceList().first { it.resolveInfo.serviceInfo.name == VoidRemoteService::class.java.name }
        assertEquals(android.accessibilityservice.AccessibilityServiceInfo.CAPABILITY_CAN_REQUEST_FILTER_KEY_EVENTS, info.capabilities)
        assertTrue(info.flags and android.accessibilityservice.AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS != 0)
        assertFalse(VoidRemoteService.enabled(ctx)) // never self-enabled
    }
}
