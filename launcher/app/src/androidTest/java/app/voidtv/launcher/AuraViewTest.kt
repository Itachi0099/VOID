package app.voidtv.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.voidtv.launcher.core.aura.AuraConfig
import app.voidtv.launcher.core.aura.AuraMode
import app.voidtv.launcher.core.aura.AuraPalettes
import app.voidtv.launcher.core.aura.AuraProfile
import app.voidtv.launcher.ui.aura.AuraClock
import app.voidtv.launcher.ui.aura.AuraView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Lifecycle of the Aura renderer, driven off-window on the main thread with a fake clock. */
@RunWith(AndroidJUnit4::class)
class AuraViewTest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private var now = 1_000L

    private fun onMain(block: () -> Unit) = instr.runOnMainSync(block)

    private fun view(): AuraView {
        lateinit var v: AuraView
        onMain {
            v = AuraView(instr.targetContext)
            v.clock = AuraClock { now }
            v.measure(exact(960), exact(540))
            v.layout(0, 0, 960, 540)
        }
        return v
    }

    private fun exact(px: Int) = android.view.View.MeasureSpec.makeMeasureSpec(px, android.view.View.MeasureSpec.EXACTLY)

    /** Draws into a bitmap; returns the max alpha at the edge and at the centre. */
    private fun render(v: AuraView): Pair<Int, Int> {
        val bmp = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
        onMain { v.draw(Canvas(bmp)) }
        val edge = maxOf(bmp.getPixel(480, 0) ushr 24, bmp.getPixel(0, 270) ushr 24)
        val centre = bmp.getPixel(480, 270) ushr 24
        bmp.recycle()
        return edge to centre
    }

    @Test fun startStopAreIdempotentAndStopLeavesNoFrameScheduled() {
        val v = view()
        onMain {
            v.start(); v.start()
            assertTrue(v.isRunning)
            v.stop(); v.stop()
            assertFalse(v.isRunning)
        }
        val before = v.frameRequests
        render(v)   // a system redraw while stopped must not schedule animation
        assertFalse(v.hasPendingFrame)
        assertEquals(before, v.frameRequests)
    }

    @Test fun drawsOnlyAtTheEdgesAndBelowTheCap() {
        for (mode in AuraMode.entries) {
            val v = view()
            onMain {
                v.setConfig(AuraConfig(mode = mode, intensity = 1f, reducedMotion = true))
                v.setPalette(AuraPalettes.FALLBACK, animate = false)
                v.start()
            }
            val (edge, centre) = render(v)
            assertTrue("$mode edge=$edge", edge > 0)
            assertTrue("$mode edge=$edge", edge <= 116)   // MAX_ALPHA 0.45 → 115, +1 rounding
            assertEquals("$mode centre", 0, centre)
            onMain { v.release() }
        }
    }

    @Test fun zeroIntensityDrawsNothingAndSchedulesNothing() {
        val v = view()
        onMain { v.setConfig(AuraConfig(intensity = 0f)); v.start() }
        assertEquals(0, render(v).first)
        assertFalse(v.hasPendingFrame)
        onMain { v.stop() }
    }

    @Test fun reducedMotionDrawsOneStaticFrameWithoutScheduling() {
        val v = view()
        onMain { v.setConfig(AuraConfig(reducedMotion = true)); v.start() }
        render(v)
        assertFalse(v.hasPendingFrame)
        assertEquals(0, v.frameRequests)
        onMain { v.stop() }
    }

    @Test fun releaseIsSafeTwiceAndStartAfterReleaseRedraws() {
        val v = view()
        onMain { v.setConfig(AuraConfig(intensity = 1f, reducedMotion = true)); v.start(); v.release(); v.release() }
        assertFalse(v.isRunning)
        assertEquals(0, render(v).first)
        onMain { v.start() }
        assertTrue(render(v).first > 0)
        onMain { v.release() }
    }

    @Test fun paletteCrossFadeCompletesWithClock() {
        val v = view()
        onMain {
            v.setConfig(AuraConfig(intensity = 1f))
            v.setPalette(AuraPalettes.FALLBACK, animate = false)
            v.start()
            v.setPalette(AuraPalettes.EMBER)
        }
        render(v)
        now += 1_000L
        val (edge, centre) = render(v)
        assertTrue(edge in 1..116)
        assertEquals(0, centre)
        onMain { v.stop() }
    }

    /** Max alpha over the whole frame (every pixel, corners included). */
    private fun maxAlpha(v: AuraView): Pair<Int, Int> {
        val bmp = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
        onMain { v.draw(Canvas(bmp)) }
        val px = IntArray(960 * 540); bmp.getPixels(px, 0, 960, 0, 0, 960, 540)
        var mx = 0
        for (p in px) mx = maxOf(mx, p ushr 24)
        val depth = bmp.getPixel(480, 75) ushr 24   // inside STAGE's 17% band, outside Home's 10% band
        bmp.recycle()
        return mx to depth
    }

    @Test fun stageIsBoundedEverywhereIncludingCornersAndFlare() {
        for (mode in AuraMode.entries) for (pal in AuraPalettes.ALL) {
            val v = view()
            onMain {
                v.setConfig(AuraConfig(mode = mode, intensity = 1f, profile = AuraProfile.STAGE))
                v.setPalette(pal, animate = false)
                v.start()
                v.flare()
            }
            val (mx, _) = maxAlpha(v)
            assertTrue("$mode ${pal.name} max=$mx", mx in 1..205)   // STAGE_ALPHA_CAP 0.8 → 204, +1 rounding
            assertEquals("$mode centre", 0, render(v).second)
            onMain { v.release() }
        }
    }

    @Test fun stageIsDeeperAndBrighterThanHome() {
        val home = view(); val stage = view()
        onMain {
            home.setConfig(AuraConfig(intensity = 0.6f, reducedMotion = true)); home.start()
            stage.setConfig(AuraConfig(intensity = 0.6f, reducedMotion = true, profile = AuraProfile.STAGE)); stage.start()
        }
        val (hMax, hDepth) = maxAlpha(home)
        val (sMax, sDepth) = maxAlpha(stage)
        assertEquals(0, hDepth)
        assertTrue("stage depth=$sDepth", sDepth > 0)
        assertTrue("home=$hMax stage=$sMax", sMax > hMax)
        onMain { home.release(); stage.release() }
    }

    @Test fun flareDecaysAndIsIgnoredWhenStoppedOrHome() {
        val v = view()
        onMain {
            v.setConfig(AuraConfig(mode = AuraMode.WAVE, intensity = 0.6f, profile = AuraProfile.STAGE))
            v.setPalette(AuraPalettes.TIDE, animate = false)
            v.start()
        }
        val calm = maxAlpha(v).first
        onMain { v.flare() }
        val lit = maxAlpha(v).first
        assertTrue("calm=$calm lit=$lit", lit > calm)
        now += 2_000L
        assertTrue(maxAlpha(v).first < lit)
        onMain { v.stop() }
        val requests = v.frameRequests
        onMain { v.flare() }   // stopped: no frame
        assertFalse(v.hasPendingFrame)
        assertEquals(requests, v.frameRequests)
        onMain { v.release() }

        val h = view()   // HOME ignores flare
        onMain { h.setConfig(AuraConfig(intensity = 0.6f, reducedMotion = true)); h.start() }
        val before = maxAlpha(h).first
        onMain { h.flare() }
        assertEquals(before, maxAlpha(h).first)
        onMain { h.release() }
    }

    @Test fun stageReleaseDrawsNothingAndProfileSwitchBackRestoresHome() {
        val v = view()
        onMain { v.setConfig(AuraConfig(intensity = 1f, reducedMotion = true, profile = AuraProfile.STAGE)); v.start(); v.release() }
        assertEquals(0, maxAlpha(v).first)
        val ref = view()
        onMain {
            v.setConfig(AuraConfig(intensity = 1f, reducedMotion = true)); v.start()
            ref.setConfig(AuraConfig(intensity = 1f, reducedMotion = true)); ref.start()
        }
        assertEquals(maxAlpha(ref), maxAlpha(v))   // back on HOME: Home's band and alpha again
        onMain { v.release(); ref.release() }
    }
}
