package app.voidtv.launcher

import android.content.Intent
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.voidtv.launcher.ui.aura.AuraSurfaceView
import app.voidtv.launcher.ui.home.AuraFactory
import app.voidtv.launcher.ui.home.EXTRA_AURA_PREVIEW
import app.voidtv.launcher.ui.home.HomeActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Experimental SurfaceView renderer: animates only while running with a surface; stop/hide ends the render thread. */
@RunWith(AndroidJUnit4::class)
class AuraSurfaceViewTest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext

    @Before fun select() { AuraFactory.renderer = AuraFactory.Renderer.SURFACE }
    @After fun reset() { AuraFactory.renderer = null }

    private fun settle(ms: Long = 500) { instr.waitForIdleSync(); Thread.sleep(ms); instr.waitForIdleSync() }

    private fun find(root: View): AuraSurfaceView? {
        if (root is AuraSurfaceView) return root
        if (root is ViewGroup) for (i in 0 until root.childCount) find(root.getChildAt(i))?.let { return it }
        return null
    }

    private fun surface(s: ActivityScenario<HomeActivity>): AuraSurfaceView {
        var v: AuraSurfaceView? = null
        s.onActivity { v = find(it.window.decorView) }
        assertNotNull(v)
        return v!!
    }

    private fun launchPreview(): ActivityScenario<HomeActivity> =
        ActivityScenario.launch<HomeActivity>(Intent(ctx, HomeActivity::class.java).putExtra(EXTRA_AURA_PREVIEW, "Tide"))
            .also { settle() }

    @Test fun animatesWhileRunningAndStopsCompletelyWhenPreviewEnds() {
        launchPreview().use { s ->
            val v = surface(s)
            assertTrue(v.isRunning)
            assertTrue(v.hasRenderThread)
            val f0 = v.framesDrawn
            settle(1_000)
            assertTrue("frames ${v.framesDrawn - f0}", v.framesDrawn - f0 >= 5)

            instr.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK); settle()
            assertFalse(v.isRunning)
            assertFalse(v.hasRenderThread)
            val f1 = v.framesDrawn
            settle(1_000)
            assertEquals(f1, v.framesDrawn)
        }
    }

    @Test fun startStopAreIdempotent() {
        launchPreview().use { s ->
            val v = surface(s)
            instr.runOnMainSync {
                v.start(); v.start()
                assertTrue(v.isRunning); assertTrue(v.hasRenderThread)
                v.stop(); v.stop()
                assertFalse(v.isRunning); assertFalse(v.hasRenderThread)
                v.release(); v.release()
            }
            settle(200)
            val f = v.framesDrawn
            settle(800)
            assertEquals(f, v.framesDrawn)
        }
    }
}
