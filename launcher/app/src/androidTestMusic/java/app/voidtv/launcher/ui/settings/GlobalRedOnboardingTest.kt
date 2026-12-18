package app.voidtv.launcher.ui.settings

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.voidtv.launcher.BuildConfig
import app.voidtv.launcher.R
import app.voidtv.launcher.VoidApp
import app.voidtv.launcher.platform.remote.VoidRemoteService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Music edition: "Red button in other apps" first shows VOID's compatibility step (what it does, what Android asks
 * for, the volume-hold limitation, how to turn it off). Accessibility settings open only from its explicit row, and
 * the service is never enabled by VOID. The system page is intercepted (blocking monitor), so nothing is changed.
 */
@RunWith(AndroidJUnit4::class)
class GlobalRedOnboardingTest {

    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private val app get() = ctx.applicationContext as VoidApp
    private lateinit var settings: Activity
    private lateinit var a11y: Instrumentation.ActivityMonitor

    @Before fun setUp() {
        assertTrue(BuildConfig.MUSIC)
        app.prefs.reset()
        val m = instr.addMonitor(SettingsActivity::class.java.name, null, false)
        ctx.startActivity(Intent(ctx, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        settings = instr.waitForMonitorWithTimeout(m, 5_000)
        instr.removeMonitor(m)
        assertNotNull(settings)
        settle()
        // Added only now: an IntentFilter monitor also matches action-less intents such as SettingsActivity's own.
        a11y = instr.addMonitor(IntentFilter(Settings.ACTION_ACCESSIBILITY_SETTINGS), null, true)
    }

    @After fun tearDown() {
        instr.removeMonitor(a11y)
        instr.runOnMainSync { settings.finish() }
        settle()
        app.prefs.reset()
    }

    private fun settle() { instr.waitForIdleSync(); Thread.sleep(300); instr.waitForIdleSync() }

    private fun list() = settings.findViewById<RecyclerView>(R.id.settings_list)
    private fun rows(): List<Row> { var out = emptyList<Row>(); instr.runOnMainSync { out = (list().adapter as RowAdapter).rows }; return out }
    private fun title(): String { var t = ""; instr.runOnMainSync { t = settings.findViewById<TextView>(R.id.settings_title).text.toString() }; return t }

    private fun click(key: String) {
        val index = rows().indexOfFirst { it.key == key }
        assertTrue("row $key on this page", index >= 0)
        instr.runOnMainSync { list().scrollToPosition(index) }
        settle()
        instr.runOnMainSync { assertTrue(list().findViewHolderForAdapterPosition(index)!!.itemView.performClick()) }
        settle()
    }

    private fun openStep() {
        click("remote")
        assertEquals(ctx.getString(R.string.s_remote), title())
        click("remote_global")
    }

    @Test fun remoteRowOpensCompatibilityStepNotSystemSettings() {
        openStep()
        assertEquals(ctx.getString(R.string.remote_global), title())
        assertEquals(0, a11y.hits)
        val r = rows()
        assertEquals(listOf("gr_what", "gr_access", "gr_limit", "gr_off", "gr_open", "gr_cancel"), r.map { it.key })
        // Information rows explain; only the two action rows do anything.
        assertTrue(r.take(4).all { it.onClick == null && !it.detail.isNullOrEmpty() })
        assertEquals(ctx.getString(R.string.global_red_limit_detail), r.first { it.key == "gr_limit" }.detail)
        assertTrue(r.first { it.key == "gr_access" }.detail!!.contains("text you type"))
        assertFalse(VoidRemoteService.enabled(ctx))
    }

    @Test fun notNowReturnsToRemoteButtonsWithoutOpeningSettings() {
        openStep()
        click("gr_cancel")
        assertEquals(ctx.getString(R.string.s_remote), title())
        assertEquals(0, a11y.hits)
        assertFalse(VoidRemoteService.enabled(ctx))
    }

    @Test fun backReturnsToRemoteButtons() {
        openStep()
        instr.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        settle()
        assertEquals(ctx.getString(R.string.s_remote), title())
        assertEquals(0, a11y.hits)
    }

    @Test fun onlyExplicitRowOpensAccessibilitySettingsAndNothingIsEnabled() {
        openStep()
        click("gr_open")
        assertEquals(1, a11y.hits)
        assertFalse(VoidRemoteService.enabled(ctx)) // VOID never turns it on
        assertNull(Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.takeIf { it.contains(ctx.packageName) })
    }
}
