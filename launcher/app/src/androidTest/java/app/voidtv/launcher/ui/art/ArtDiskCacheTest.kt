package app.voidtv.launcher.ui.art

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArtDiskCacheTest {
    private val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "art-test").apply { deleteRecursively() }
    private val cache = ArtDiskCache(dir)

    @Test fun maskRoundTripsAndStampInvalidates() {
        val bmp = Bitmap.createBitmap(40, 20, Bitmap.Config.ALPHA_8)
        bmp.eraseColor(0x80000000.toInt())
        cache.write("p.kg", "k", 1L, Art.Mask(bmp))
        val back = cache.read("p.kg", "k", 1L)
        assertTrue(back is Art.Mask)
        back as Art.Mask
        assertEquals(40, back.bitmap.width)
        assertEquals(0x80, back.bitmap.getPixel(5, 5) ushr 24)
        assertNull(cache.read("p.kg", "k", 2L))      // package updated
    }

    @Test fun noneAndDeletePackage() {
        cache.write("a.b", "k", 7L, Art.None)
        assertEquals(Art.None, cache.read("a.b", "k", 7L))
        cache.deletePackage("a.b")
        assertNull(cache.read("a.b", "k", 7L))
    }

    @Test fun cachesFromOtherRenderVersionsAreDeleted() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val old = File(ctx.cacheDir, "art-v1").apply { mkdirs(); File(this, "x").writeText("old") }
        val older = File(ctx.cacheDir, "art-r1").apply { mkdirs() }
        ArtworkCache(ctx, lowRam = true)
        val deadline = System.currentTimeMillis() + 3000
        while ((old.exists() || older.exists()) && System.currentTimeMillis() < deadline) Thread.sleep(50)
        assertTrue("art-v1 still present", !old.exists())
        assertTrue("art-r1 still present", !older.exists())
    }
}
