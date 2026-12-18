package app.voidtv.launcher.core.remote

import app.voidtv.launcher.core.InMemoryStore
import app.voidtv.launcher.core.PreferenceRepository
import app.voidtv.launcher.core.VoidSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorKeyShortcutsTest {

    private val defaults = RemoteShortcuts()

    private fun press(
        keyCode: Int,
        isDown: Boolean = true,
        repeat: Int = 0,
        longPress: Boolean = false,
        shortcuts: RemoteShortcuts = defaults,
        music: Boolean = true,
        available: Boolean = true,
    ) = ColorKeyShortcuts.decide(keyCode, isDown, repeat, longPress, shortcuts, music, available)

    @Test fun keyCodesMatchAndroidProgKeys() {
        assertEquals(ColorKey.RED, ColorKey.of(183))
        assertEquals(ColorKey.GREEN, ColorKey.of(184))
        assertEquals(ColorKey.YELLOW, ColorKey.of(185))
        assertEquals(ColorKey.BLUE, ColorKey.of(186))
        assertNull(ColorKey.of(182))
        assertNull(ColorKey.of(187))
    }

    @Test fun defaultsMapAllFourKeys() {
        assertEquals(RemoteEffect.GO_HOME, press(183))
        assertEquals(RemoteEffect.LAUNCH_SPOTIFY, press(184))
        assertEquals(RemoteEffect.OPEN_NOW_PLAYING, press(185))
        assertEquals(RemoteEffect.ENTER_CINEMA, press(186))
    }

    @Test fun heldKeyActsOnceOnFirstDownOnly() {
        for (code in 183..186) {
            assertTrue(press(code) != RemoteEffect.NONE)
            assertEquals(RemoteEffect.NONE, press(code, repeat = 1))
            assertEquals(RemoteEffect.NONE, press(code, repeat = 30))
            assertEquals(RemoteEffect.NONE, press(code, repeat = 1, longPress = true))
            assertEquals(RemoteEffect.NONE, press(code, longPress = true))
            assertEquals(RemoteEffect.NONE, press(code, isDown = false)) // the up is consumed but never acts
        }
    }

    @Test fun offIsNeverConsumed() {
        val off = RemoteShortcuts(RemoteAction.OFF, RemoteAction.OFF, RemoteAction.OFF, RemoteAction.OFF)
        for (code in 183..186) {
            assertNull(press(code, shortcuts = off))
            assertNull(press(code, isDown = false, shortcuts = off))
            assertNull(press(code, repeat = 3, shortcuts = off))
        }
        // Only the disabled button passes through.
        val redOff = defaults.with(ColorKey.RED, RemoteAction.OFF)
        assertNull(press(183, shortcuts = redOff))
        assertEquals(RemoteEffect.ENTER_CINEMA, press(186, shortcuts = redOff))
    }

    @Test fun nonColourKeysAreNeverConsumed() {
        // Volume up/down/mute, power, search/voice, assist, media play/pause/next/prev/stop/ff/rw, D-pad, OK, BACK,
        // HOME, MENU, channel, TV input, guide, captions, numbers.
        val others = intArrayOf(
            24, 25, 164, 26, 84, 219, 231, 85, 87, 88, 86, 90, 89, 126, 127, 19, 20, 21, 22, 23, 66, 4, 3, 82,
            166, 167, 178, 172, 175, 7, 8, 16,
        )
        for (code in others) for (down in listOf(true, false)) for (rep in listOf(0, 5)) {
            assertNull("key $code", press(code, isDown = down, repeat = rep))
        }
    }

    @Test fun nowPlayingNeedsMusicEditionAndPlayback() {
        assertEquals(RemoteEffect.NOT_IN_EDITION, press(185, music = false, available = true))
        assertEquals(RemoteEffect.NOT_IN_EDITION, press(185, music = false, available = false))
        assertEquals(RemoteEffect.NOTHING_PLAYING, press(185, music = true, available = false))
        assertEquals(RemoteEffect.OPEN_NOW_PLAYING, press(185, music = true, available = true))
        // Unavailable Now Playing is still consumed (short notice), repeats stay silent.
        assertEquals(RemoteEffect.NONE, press(185, music = true, available = false, repeat = 2))
    }

    @Test fun otherActionsIgnoreEditionAndAvailability() {
        for (music in listOf(true, false)) for (avail in listOf(true, false)) {
            assertEquals(RemoteEffect.GO_HOME, press(183, music = music, available = avail))
            assertEquals(RemoteEffect.LAUNCH_SPOTIFY, press(184, music = music, available = avail))
            assertEquals(RemoteEffect.ENTER_CINEMA, press(186, music = music, available = avail))
        }
    }

    @Test fun anyButtonCanTakeAnyAction() {
        val s = RemoteShortcuts(RemoteAction.CINEMA, RemoteAction.HOME, RemoteAction.SPOTIFY, RemoteAction.NOW_PLAYING)
        assertEquals(RemoteEffect.ENTER_CINEMA, press(183, shortcuts = s))
        assertEquals(RemoteEffect.GO_HOME, press(184, shortcuts = s))
        assertEquals(RemoteEffect.LAUNCH_SPOTIFY, press(185, shortcuts = s))
        assertEquals(RemoteEffect.OPEN_NOW_PLAYING, press(186, shortcuts = s))
    }

    @Test fun choicesDependOnEdition() {
        assertEquals(RemoteAction.entries, ColorKeyShortcuts.choices(true))
        assertFalse(RemoteAction.NOW_PLAYING in ColorKeyShortcuts.choices(false))
        assertFalse(ColorKeyShortcuts.supported(RemoteAction.NOW_PLAYING, false))
        assertTrue(ColorKeyShortcuts.supported(RemoteAction.NOW_PLAYING, true))
    }

    @Test fun nextCyclesThroughOfferedActions() {
        fun cycle(music: Boolean): List<RemoteAction> {
            val out = ArrayList<RemoteAction>()
            var a = RemoteAction.OFF
            repeat(RemoteAction.entries.size) { a = ColorKeyShortcuts.next(a, music); out += a }
            return out
        }
        assertEquals(
            listOf(RemoteAction.HOME, RemoteAction.SPOTIFY, RemoteAction.NOW_PLAYING, RemoteAction.CINEMA, RemoteAction.OFF),
            cycle(true),
        )
        assertEquals(RemoteAction.CINEMA, ColorKeyShortcuts.next(RemoteAction.SPOTIFY, false))
        // A stored Now Playing in the standard edition moves on to the next offered action.
        assertEquals(RemoteAction.CINEMA, ColorKeyShortcuts.next(RemoteAction.NOW_PLAYING, false))
        assertEquals(RemoteAction.OFF, ColorKeyShortcuts.next(RemoteAction.CINEMA, false))
    }

    @Test fun preferencesDefaultAndRoundTrip() {
        val store = InMemoryStore()
        val repo = PreferenceRepository(store)
        assertEquals(RemoteShortcuts(), repo.settings().remote)
        val custom = RemoteShortcuts(RemoteAction.OFF, RemoteAction.CINEMA, RemoteAction.OFF, RemoteAction.HOME)
        repo.setSettings(VoidSettings(remote = custom))
        assertEquals(custom, PreferenceRepository(store).settings().remote)
    }

    @Test fun unknownStoredValueFallsBackToDefault() {
        val store = InMemoryStore()
        store.put(PreferenceRepository.K_REMOTE_RED, "LAUNCH_ROCKET")
        store.put(PreferenceRepository.K_REMOTE_BLUE, "OFF")
        val r = PreferenceRepository(store).settings().remote
        assertEquals(RemoteAction.HOME, r.red)
        assertEquals(RemoteAction.OFF, r.blue)
    }
}
