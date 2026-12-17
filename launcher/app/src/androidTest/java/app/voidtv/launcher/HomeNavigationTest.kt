package app.voidtv.launcher

import android.app.Activity
import android.view.KeyEvent
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
 * D-pad navigation on the real UI (emulator). Works with whatever apps the device has: the dock always
 * contains at least the "All apps" tile.
 */
@RunWith(AndroidJUnit4::class)
class HomeNavigationTest {

    private val instr = InstrumentationRegistry.getInstrumentation()
    private lateinit var scenario: ActivityScenario<HomeActivity>

    @Before fun start() {
        instr.targetContext.getSharedPreferences("void_prefs", 0).edit().clear().commit()
        scenario = ActivityScenario.launch(HomeActivity::class.java)
        settle()
    }

    @After fun stop() = scenario.close()

    private fun settle() { instr.waitForIdleSync(); Thread.sleep(400); instr.waitForIdleSync() }

    private fun press(key: Int) { instr.sendKeyDownUpSync(key); settle() }

    private fun <T> onActivity(block: (Activity) -> T): T {
        var out: T? = null
        scenario.onActivity { out = block(it) }
        @Suppress("UNCHECKED_CAST") return out as T
    }

    private fun focused(): View? = onActivity { it.currentFocus }
    private fun dock(): RecyclerView = onActivity { it.findViewById(R.id.dock) }
    private fun dockIndexOfFocus(): Int = onActivity {
        val f = it.currentFocus ?: return@onActivity -1
        val d = it.findViewById<RecyclerView>(R.id.dock)
        if (f.parent === d) d.getChildAdapterPosition(f) else -1
    }
    private fun drawerVisible(): Boolean = onActivity {
        it.findViewById<View>(R.id.drawer_root)?.visibility == View.VISIBLE
    }

    @Test fun startsOnFirstDockTile() {
        assertNotNull(focused())
        assertEquals(0, dockIndexOfFocus())
    }

    @Test fun leftAndRightStayInsideDock() {
        val count = onActivity { dock().adapter!!.itemCount }
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(0, dockIndexOfFocus())
        repeat(count + 2) { press(KeyEvent.KEYCODE_DPAD_RIGHT) }
        assertEquals(count - 1, dockIndexOfFocus())
    }

    @Test fun upGoesToTopControlsAndDownReturnsToSameTile() {
        val count = onActivity { dock().adapter!!.itemCount }
        if (count > 1) press(KeyEvent.KEYCODE_DPAD_RIGHT)
        val before = dockIndexOfFocus()
        press(KeyEvent.KEYCODE_DPAD_UP)
        val id = focused()?.id
        assertTrue(id == R.id.btn_settings || id == R.id.btn_input)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(before, dockIndexOfFocus())
    }

    @Test fun downOpensDrawerAndBackRestoresDockFocus() {
        val count = onActivity { dock().adapter!!.itemCount }
        if (count > 1) press(KeyEvent.KEYCODE_DPAD_RIGHT)
        val before = dockIndexOfFocus()
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(drawerVisible())
        assertEquals(R.id.tile_root, focused()?.id)
        press(KeyEvent.KEYCODE_BACK)
        Thread.sleep(300)
        assertFalse(drawerVisible())
        assertEquals(before, dockIndexOfFocus())
    }

    @Test fun focusIsAlwaysVisible() {
        // After a sequence of moves something inside VOID still holds focus.
        listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_UP).forEach {
            press(it)
            assertNotNull("focus lost after key $it", focused())
        }
    }
}
