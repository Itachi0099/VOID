package app.voidtv.launcher.ui.home

import app.voidtv.launcher.ui.home.AuraFactory.Renderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuraRendererSelectionTest {
    @Test fun parsesKnownKeysLeniently() {
        assertEquals(Renderer.CANVAS, Renderer.parse("canvas"))
        assertEquals(Renderer.SURFACE, Renderer.parse("Surface\n"))
        assertEquals(Renderer.SURFACE_HALF, Renderer.parse(" surface-half "))
    }

    @Test fun unknownOrMissingIsNull() {
        assertNull(Renderer.parse(null))
        assertNull(Renderer.parse(""))
        assertNull(Renderer.parse("vulkan"))
    }
}
