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

    @Test fun appearanceRoundTrip() {
        val store = InMemoryStore()
        val s = VoidSettings(tileStyle = TileStyle.SOFT, tileSize = TileSize.LARGE, labels = LabelVisibility.NEVER,
            dockPosition = DockPosition.MIDDLE, accent = false, ghostDots = false, cinema = CinemaDelay.MIN_5,
            artwork = ArtworkStyle.QUIET)
        PreferenceRepository(store).setSettings(s)
        assertEquals(s, PreferenceRepository(store).settings())
    }

    @Test fun v051PreferencesAreKeptAndNewOnesDefault() {
        // A store written by v0.5.1: only the old keys exist.
        val store = InMemoryStore()
        store.put(PreferenceRepository.K_ARTWORK, "ORIGINAL")
        store.put(PreferenceRepository.K_CLOCK_FORMAT, "H24")
        store.put(PreferenceRepository.K_SHOW_DATE, "false")
        store.put(PreferenceRepository.K_FAVOURITES, "b|a")
        val r = PreferenceRepository(store)
        val s = r.settings()
        assertEquals(ArtworkStyle.ORIGINAL, s.artwork)
        assertEquals(ClockFormat.H24, s.clockFormat)
        assertFalse(s.showDate)
        assertEquals(listOf("b", "a"), r.favourites())
        val d = VoidSettings()
        assertEquals(TileStyle.TRANSPARENT, s.tileStyle); assertEquals(d.tileSize, s.tileSize)
        assertEquals(LabelVisibility.FOCUSED, s.labels); assertEquals(DockPosition.BOTTOM, s.dockPosition)
        assertTrue(s.accent); assertTrue(s.ghostDots); assertEquals(CinemaDelay.OFF, s.cinema)
    }

    @Test fun defaultAppearanceIsTheApprovedOne() {
        val d = VoidSettings()
        assertEquals(TileStyle.TRANSPARENT, d.tileStyle)
        assertEquals(TileSize.REGULAR, d.tileSize)
        assertEquals(LabelVisibility.FOCUSED, d.labels)
        assertEquals(DockPosition.BOTTOM, d.dockPosition)
        assertTrue(d.accent)
        assertTrue(d.ghostDots)
        assertEquals(CinemaDelay.OFF, d.cinema)
        assertEquals(ArtworkStyle.MONOCHROME, d.artwork)
    }

    @Test fun auraIsOffByDefaultAndRoundTrips() {
        val repo = PreferenceRepository(InMemoryStore())
        val d = repo.settings()
        assertEquals(false, d.aura)
        assertEquals(AURA_PALETTE_ALBUM, d.auraPalette)
        val s = d.copy(aura = true, auraMode = app.voidtv.launcher.core.aura.AuraMode.WAVE, auraIntensity = 90,
            auraSpeed = 150, auraPalette = "Ember", auraReducedMotion = true, auraFps = 24)
        repo.setSettings(s)
        assertEquals(s, repo.settings())
    }

    @Test fun outOfRangeAuraNumbersFallBackToDefaults() {
        val store = InMemoryStore()
        store.put(PreferenceRepository.K_AURA_INTENSITY, "250")
        store.put(PreferenceRepository.K_AURA_SPEED, "abc")
        val s = PreferenceRepository(store).settings()
        assertEquals(60, s.auraIntensity)
        assertEquals(100, s.auraSpeed)
    }

    @Test fun auraDefaultsAreTheOwnerChoiceAndStoredValuesWin() {
        val d = VoidSettings()
        assertEquals(app.voidtv.launcher.core.aura.AuraMode.WAVE, d.auraMode)
        assertEquals(15, d.auraFps)
        assertEquals(60, d.auraIntensity)
        val store = InMemoryStore()
        store.put(PreferenceRepository.K_AURA_MODE, "AURA"); store.put(PreferenceRepository.K_AURA_FPS, "20")
        val s = PreferenceRepository(store).settings()
        assertEquals(app.voidtv.launcher.core.aura.AuraMode.AURA, s.auraMode)
        assertEquals(20, s.auraFps)
    }
}
