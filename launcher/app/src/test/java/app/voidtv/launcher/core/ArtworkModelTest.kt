package app.voidtv.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkModelTest {

    @Test fun keyCarriesRenderVersionSizeAndStyle() {
        val k = ArtKey.of("p", "p.A", ArtworkStyle.MONOCHROME, 154, 85)
        assertTrue(k.endsWith("|r${ArtKey.RENDER_VERSION}"))
        assertNotEquals(k, ArtKey.of("p", "p.A", ArtworkStyle.ORIGINAL, 154, 85))
        assertNotEquals(k, ArtKey.of("p", "p.A", ArtworkStyle.MONOCHROME, 131, 72))
    }

    @Test fun quietSharesOriginalRendering() {
        assertEquals(ArtKey.of("p", "a", ArtworkStyle.ORIGINAL, 1, 1), ArtKey.of("p", "a", ArtworkStyle.QUIET, 1, 1))
    }

    @Test fun staleCacheDirsAreOtherVersionsOnly() {
        val stale = ArtKey.staleDirs(listOf("art-v1", ArtKey.dirName, "image_cache", "art-r1"))
        assertEquals(listOf("art-v1", "art-r1"), stale)
    }

    @Test fun overridesDefaultToNone() {
        assertEquals(ArtOverrides.NONE, ArtOverrides.of("com.example"))
        assertTrue(ArtOverrides.of("com.android.vending").facets)
    }

    @Test fun lightMarksGrowHeavyMarksShrinkWithinClamp() {
        assertEquals(1f, OpticalSize.weight(OpticalSize.TARGET_COVERAGE), 1e-4f)
        assertTrue(OpticalSize.weight(0.2f) > 1f)
        assertTrue(OpticalSize.weight(0.9f) < 1f)
        assertEquals(OpticalSize.MAX_WEIGHT, OpticalSize.weight(0.01f), 1e-4f)
        assertEquals(OpticalSize.MIN_WEIGHT, OpticalSize.weight(1f), 1e-4f)
    }

    @Test fun scaleNeverExceedsTheBox() {
        val w = 154; val h = 85
        for ((bw, bh) in listOf(10f to 10f, 200f to 20f, 20f to 200f, 50f to 50f)) {
            val k = OpticalSize.scale(bw, bh, 0.3f, w, h, extra = 1.3f)
            assertTrue(bw * k <= w * OpticalSize.MAX_WIDTH + 1e-3f)
            assertTrue(bh * k <= h * OpticalSize.MAX_HEIGHT + 1e-3f)
        }
    }

    @Test fun squareSymbolsAreLargerThanInV051() {
        // v0.5.1 used sqrt(area) = 0.50·h for every mark.
        val k = OpticalSize.scale(40f, 40f, OpticalSize.TARGET_COVERAGE, 154, 85)
        assertTrue(40f * k > 0.5f * 85)
    }

    @Test fun cinemaWakesOnNavigationOnly() {
        listOf(19, 20, 21, 22, 23, 66, 4, 82).forEach { assertTrue(CinemaPolicy.wakes(it)) }
        // VOLUME_UP/DOWN, MUTE, HOME, POWER, MEDIA_PLAY_PAUSE, TV_INPUT, SETTINGS are never consumed.
        listOf(24, 25, 164, 3, 26, 85, 178, 176).forEach { assertFalse(CinemaPolicy.wakes(it)) }
        assertEquals(120_000L, CinemaPolicy.delayMs(CinemaDelay.MIN_2))
        assertEquals(0L, CinemaPolicy.delayMs(CinemaDelay.OFF))
    }
}
