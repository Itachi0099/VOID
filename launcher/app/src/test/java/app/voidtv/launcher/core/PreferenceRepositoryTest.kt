package app.voidtv.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferenceRepositoryTest {

    @Test fun defaultsWhenEmpty() {
        val r = PreferenceRepository(InMemoryStore())
        assertNull(r.favourites())
        assertEquals(Favorites.DEFAULT_HIDDEN, r.hidden())
        assertEquals(VoidSettings(), r.settings())
    }

    @Test fun favouritesRoundTripPreservesOrderAndEmpty() {
        val store = InMemoryStore()
        PreferenceRepository(store).setFavourites(listOf("c", "a", "b"))
        assertEquals(listOf("c", "a", "b"), PreferenceRepository(store).favourites())
        PreferenceRepository(store).setFavourites(emptyList())
        assertEquals(emptyList<String>(), PreferenceRepository(store).favourites())
    }

    @Test fun hiddenRoundTrip() {
        val store = InMemoryStore()
        PreferenceRepository(store).setHidden(setOf("z", "a"))
        assertEquals(setOf("a", "z"), PreferenceRepository(store).hidden())
    }

    @Test fun settingsRoundTrip() {
        val store = InMemoryStore()
        val s = VoidSettings(ArtworkStyle.ORIGINAL, ClockFormat.H12, showClock = false, showDate = false,
            motion = MotionLevel.SUBTLE, reducedMotion = true)
        PreferenceRepository(store).setSettings(s)
        assertEquals(s, PreferenceRepository(store).settings())
    }

    @Test fun corruptValuesFallBackToDefaults() {
        val store = InMemoryStore().apply {
            put(PreferenceRepository.K_ARTWORK, "PURPLE")
            put(PreferenceRepository.K_SHOW_CLOCK, "maybe")
        }
        assertEquals(VoidSettings(), PreferenceRepository(store).settings())
    }

    @Test fun revisionIncreasesAndResetClears() {
        val r = PreferenceRepository(InMemoryStore())
        val r0 = r.revision
        r.setFavourites(listOf("a"))
        r.setHidden(setOf("b"))
        assertTrue(r.revision > r0)
        val r1 = r.revision
        r.reset()
        assertTrue(r.revision > r1)
        assertNull(r.favourites())
        assertEquals(Favorites.DEFAULT_HIDDEN, r.hidden())
    }

    @Test fun restoringEveryDefaultHiddenAppIsRemembered() {
        val r = PreferenceRepository(InMemoryStore())
        r.setHidden(emptySet())
        assertEquals(emptySet<String>(), r.hidden())
    }

    @Test fun upgradeAddsOnlyNewDefaultsAndKeepsUserChoices() {
        val store = InMemoryStore()
        // A v0.3.0 user who restored BrowseHere and hid Netflix.
        store.put(PreferenceRepository.K_HIDDEN, "com.netflix.ninja|com.tcl.guard")
        val repo = PreferenceRepository(store)
        val h = repo.hidden()
        assertTrue("com.netflix.ninja" in h)
        assertTrue("com.google.android.play.games" in h)
        assertFalse("com.tcl.browser" in h)
        // Migration runs once: a later restore sticks.
        repo.setHidden(h - "com.google.android.play.games")
        assertFalse("com.google.android.play.games" in PreferenceRepository(store).hidden())
    }
}
