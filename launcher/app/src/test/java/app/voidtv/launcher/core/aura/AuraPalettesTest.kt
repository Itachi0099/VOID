package app.voidtv.launcher.core.aura

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AuraPalettesTest {
    @Test fun builtInsAreValidOpaqueAndUniquelyNamed() {
        assertTrue(AuraPalettes.ALL.size >= 5)
        assertEquals(AuraPalettes.ALL.size, AuraPalettes.ALL.map { it.name.lowercase() }.toSet().size)
        for (p in AuraPalettes.ALL) {
            assertTrue(p.name, p.name.isNotBlank())
            assertTrue(p.name, p.colors.size in 2..4)
            for (c in p.colors) assertEquals(p.name, 0xFF, c ushr 24)
        }
    }

    @Test fun fallbackIsMonochromeAndFirst() {
        val f = AuraPalettes.FALLBACK
        assertSame(f, AuraPalettes.ALL.first())
        for (c in f.colors) {
            val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
            assertTrue(r == g && g == b)
        }
        assertSame(f, AuraPalettes.orFallback(null))
        assertSame(AuraPalettes.TIDE, AuraPalettes.orFallback(AuraPalettes.TIDE))
    }

    @Test fun lookupIsCaseInsensitiveAndDeterministic() {
        assertSame(AuraPalettes.EMBER, AuraPalettes.byName("ember"))
        assertSame(AuraPalettes.DUSK, AuraPalettes.byName(" DUSK "))
        assertNull(AuraPalettes.byName("nope"))
        for (p in AuraPalettes.ALL) assertSame(p, AuraPalettes.byName(p.name))
        assertSame(AuraPalettes.ALL[1], AuraPalettes.at(1))
        assertSame(AuraPalettes.ALL[1], AuraPalettes.at(1 + AuraPalettes.ALL.size))
        assertSame(AuraPalettes.ALL.last(), AuraPalettes.at(-1))
    }

    @Test fun edgeColorsCoverAllFourEdgesOpaque() {
        val two = AuraPalette(intArrayOf(0x00112233, 0x80445566.toInt()))
        assertArrayEquals(
            intArrayOf(0xFF112233.toInt(), 0xFF445566.toInt(), 0xFF112233.toInt(), 0xFF445566.toInt()),
            AuraPalettes.edgeColors(two),
        )
        val four = AuraPalettes.DUSK
        val out = IntArray(4)
        assertSame(out, AuraPalettes.edgeColors(four, out))
        assertArrayEquals(four.colors, out)
    }
}
