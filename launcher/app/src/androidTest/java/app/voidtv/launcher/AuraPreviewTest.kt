package app.voidtv.launcher

import android.content.Intent
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.voidtv.launcher.ui.aura.AuraView
import app.voidtv.launcher.ui.home.EXTRA_AURA_PREVIEW
import app.voidtv.launcher.ui.home.HomeActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The labelled Aura preview: starts only on request, ends with BACK, never restarts after recreation. */
@RunWith(AndroidJUnit4::class)
class AuraPreviewTest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext

    private fun settle() { instr.waitForIdleSync(); Thread.sleep(500); instr.waitForIdleSync() }

    private fun <T : View> find(root: View, type: Class<T>, match: (T) -> Boolean = { true }): T? {
        if (type.isInstance(root) && match(type.cast(root)!!)) return type.cast(root)
        if (root is ViewGroup) for (i in 0 until root.childCount) find(root.getChildAt(i), type, match)?.let { return it }
        return null
    }

    private fun state(s: ActivityScenario<HomeActivity>): Pair<Boolean, Boolean> {
        var r = false to false
        s.onActivity { a ->
            val root = a.window.decorView
            val label = find(root, TextView::class.java) { it.text == ctx.getString(R.string.aura_preview_label) }
            val aura = find(root, AuraView::class.java)
            r = (label?.visibility == View.VISIBLE) to (aura?.isRunning == true && aura.visibility == View.VISIBLE)
        }
        return r
    }

    private fun launch(preview: String?, flags: Int = 0): ActivityScenario<HomeActivity> {
        val i = Intent(ctx, HomeActivity::class.java).addFlags(flags)
        if (preview != null) i.putExtra(EXTRA_AURA_PREVIEW, preview)
        return ActivityScenario.launch<HomeActivity>(i).also { settle() }
    }

    @Test fun noPreviewWithoutRequest() {
        launch(null).use { assertEquals(false to false, state(it)) }
    }

    @Test fun previewIsLabelledAndBackEndsItWithoutLeaving() {
        launch("Tide").use { s ->
            assertEquals(true to true, state(s))
            instr.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK); settle()
            assertEquals(false to false, state(s))
            var finishing = true
            s.onActivity { finishing = it.isFinishing }
            assertFalse(finishing)
        }
    }

    @Test fun recreationDoesNotRestartThePreview() {
        launch("Ember").use { s ->
            assertTrue(state(s).first)
            s.recreate(); settle()
            assertEquals(false to false, state(s))
        }
    }

    /** Relaunch from recents carries the original intent (with the extra): it must not start a preview. */
    @Test fun launchFromHistoryDoesNotStartAPreview() {
        launch("Tide", Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY).use { assertEquals(false to false, state(it)) }
    }
}
