package app.voidtv.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DotMatrixFontTest {
    @Test fun requiredGlyphsExist() {
        "0123456789:VOID ABCDEFGHIJKLMNOPQRSTUVWXYZ-.".forEach { assertTrue("missing '$it'", DotMatrixFont.supports(it)) }
    }

    @Test fun columnsIncludeOneColumnGaps() {
        assertEquals(5, DotMatrixFont.columns("0"))
        assertEquals(5 + 1 + 1 + 1 + 5, DotMatrixFont.columns("0:0"))
        assertEquals(0, DotMatrixFont.columns(""))
    }

    @Test fun dotsStayInsideTheGrid() {
        val text = "20:45 VOID"
        val d = DotMatrixFont.dots(text)
        val cols = DotMatrixFont.columns(text)
        for (i in d.indices step 2) {
            assertTrue(d[i] in 0 until cols)
            assertTrue(d[i + 1] in 0 until DotMatrixFont.ROWS)
        }
        assertTrue(d.isNotEmpty())
    }

    @Test fun unknownCharactersRenderBlank() {
        assertEquals(0, DotMatrixFont.dots("~").size)
    }
}
