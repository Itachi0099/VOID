package app.voidtv.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class FavoritesTest {
    private val yt = "com.google.android.youtube.tv"
    private val sp = "com.spotify.tv.android"
    private val nf = "com.netflix.ninja"
    private val pv = "com.amazon.amazonvideo.livingroom"
    private val ps = "com.android.vending"

    @Test fun defaultsOnlyWhereInstalled() {
        assertEquals(listOf(yt, nf), Favorites.displayed(null, setOf(yt, nf, "other"), emptySet()))
    }

    @Test fun defaultOrderMatchesSpec() {
        assertEquals(listOf(yt, sp, nf, pv, ps), Favorites.displayed(null, setOf(ps, pv, nf, sp, yt), emptySet()))
    }

    @Test fun emptyStoredListStaysEmpty() {
        assertEquals(emptyList<String>(), Favorites.displayed(emptyList(), setOf(yt), emptySet()))
    }

    @Test fun hiddenAndDuplicatesNotDisplayed() {
        assertEquals(listOf(sp), Favorites.displayed(listOf(yt, sp, sp), setOf(yt, sp), setOf(yt)))
    }

    @Test fun addRemove() {
        assertEquals(listOf(yt, sp), Favorites.add(listOf(yt), sp))
        assertEquals(listOf(yt), Favorites.add(listOf(yt), yt))
        assertEquals(listOf(sp), Favorites.remove(listOf(yt, sp), yt))
    }

    @Test fun moveIsClamped() {
        val l = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "a", "c", "d"), Favorites.move(l, "a", 1))
        assertEquals(listOf("a", "b", "d", "c"), Favorites.move(l, "d", -1))
        assertEquals(listOf("d", "a", "b", "c"), Favorites.move(l, "d", -10))
        assertEquals(l, Favorites.move(l, "a", -1))
        assertEquals(l, Favorites.move(l, "zzz", 1))
    }

    @Test fun mergeKeepsFavouritesThatWereNotDisplayed() {
        // "x" was uninstalled while the user reordered the visible ones; it must survive.
        assertEquals(listOf("b", "a", "x"), Favorites.merge(listOf("b", "a"), listOf("a", "x", "b")))
    }
}
