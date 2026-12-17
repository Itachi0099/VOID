package app.voidtv.launcher

import android.app.Activity
import android.view.KeyEvent
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.voidtv.launcher.core.Favorites
import app.voidtv.launcher.ui.home.HomeActivity
import app.voidtv.launcher.ui.tile.TileHolder
import app.voidtv.launcher.ui.tile.TileItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MenuAndReorderTest {

    private val instr = InstrumentationRegistry.getInstrumentation()
    private val app get() = instr.targetContext.applicationContext as VoidApp
    private lateinit var scenario: ActivityScenario<HomeActivity>

    @Before fun start() {
        app.prefs.reset()
        scenario = ActivityScenario.launch(HomeActivity::class.java)
        settle()
    }

    @After fun stop() {
        scenario.close()
        app.prefs.reset()
    }

    private fun settle() { instr.waitForIdleSync(); Thread.sleep(450); instr.waitForIdleSync() }
    private fun press(key: Int) { instr.sendKeyDownUpSync(key); settle() }

    private fun <T> onActivity(block: (Activity) -> T): T {
        var out: T? = null
        scenario.onActivity { out = block(it) }
        @Suppress("UNCHECKED_CAST") return out as T
    }

    private fun menuOpen(): Boolean = onActivity { it.findViewById<View>(R.id.menu_scrim)?.visibility == View.VISIBLE }

    private fun focusedPackage(): String? = onActivity { a ->
        val f = a.currentFocus ?: return@onActivity null
        val rv = f.parent as? RecyclerView ?: return@onActivity null
        ((rv.getChildViewHolder(f) as? TileHolder)?.item as? TileItem.App)?.entry?.packageName
    }

    private fun dockPackages(): List<String> = onActivity { a ->
        val d = a.findViewById<RecyclerView>(R.id.dock)
        (0 until d.childCount).mapNotNull {
            ((d.getChildViewHolder(d.getChildAt(it)) as TileHolder).item as? TileItem.App)?.entry?.packageName
        }
    }

    @Test fun menuKeyOpensMenuAndBackRestoresFocus() {
        val before = focusedPackage()
        assumeTrue("needs at least one favourite installed", before != null)
        press(KeyEvent.KEYCODE_MENU)
        assertTrue(menuOpen())
        // Focus is trapped in the menu.
        press(KeyEvent.KEYCODE_DPAD_LEFT); press(KeyEvent.KEYCODE_DPAD_RIGHT)
        repeat(6) { press(KeyEvent.KEYCODE_DPAD_DOWN) }
        assertTrue(onActivity { a -> a.currentFocus?.parent === a.findViewById(R.id.menu_items) })
        press(KeyEvent.KEYCODE_BACK)
        assertFalse(menuOpen())
        assertEquals(before, focusedPackage())
    }

    @Test fun longPressOkOpensMenu() {
        assumeTrue(focusedPackage() != null)
        val down = KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0)
        instr.sendKeySync(down)
        Thread.sleep(android.view.ViewConfiguration.getLongPressTimeout() + 300L)
        instr.sendKeySync(KeyEvent.changeAction(down, KeyEvent.ACTION_UP))
        settle()
        assertTrue(menuOpen())
        press(KeyEvent.KEYCODE_BACK)
    }

    @Test fun moveReordersDockAndPersists() {
        val initial = dockPackages()
        assumeTrue("needs two favourites installed", initial.size >= 2)
        // Focus is on the first favourite; open the menu, choose "Move" (first item).
        press(KeyEvent.KEYCODE_MENU)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertFalse(menuOpen())
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_CENTER) // finish
        val expected = listOf(initial[1], initial[0]) + initial.drop(2)
        assertEquals(expected, dockPackages())
        assertEquals(initial[0], focusedPackage()) // focus travelled with the tile
        // Persisted as a full ordered list (other defaults kept after the edited ones).
        assertEquals(expected, app.prefs.favourites()!!.filter { it in expected })
        assertEquals(Favorites.DEFAULTS.toSet(), app.prefs.favourites()!!.toSet())
    }

    @Test fun focusSurvivesActivityRecreation() {
        val count = dockPackages().size
        assumeTrue(count >= 2)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        val before = focusedPackage()
        scenario.recreate()
        settle()
        assertEquals(before, focusedPackage())
    }
}
