package app.voidtv.launcher.core

import app.voidtv.launcher.core.aura.AuraMode
import app.voidtv.launcher.core.remote.RemoteShortcuts

/** QUIET: the original artwork, desaturated at rest and in full colour when focused. */
enum class ArtworkStyle { MONOCHROME, QUIET, ORIGINAL }

enum class TileStyle { TRANSPARENT, SOFT, SOLID }

/** Dock tile size relative to the designed 132×80 dp tile. REGULAR fits six tiles inside the safe area. */
enum class TileSize(val scale: Float) { COMPACT(0.85f), REGULAR(1f), LARGE(1.15f) }

enum class LabelVisibility { FOCUSED, ALWAYS, NEVER }

enum class DockPosition { BOTTOM, MIDDLE }

/** Cinema mode: after this much inactivity on the home screen, fade everything except clock and date. */
enum class CinemaDelay(val minutes: Int) { OFF(0), MIN_1(1), MIN_2(2), MIN_5(5), MIN_10(10) }

enum class ClockFormat { SYSTEM, H12, H24 }

enum class MotionLevel { STANDARD, SUBTLE }

/** User-facing VOID preferences. Defaults are the designed experience. */
data class VoidSettings(
    val artwork: ArtworkStyle = ArtworkStyle.MONOCHROME,
    val clockFormat: ClockFormat = ClockFormat.SYSTEM,
    val showClock: Boolean = true,
    val showDate: Boolean = true,
    val motion: MotionLevel = MotionLevel.STANDARD,
    val reducedMotion: Boolean = false,
    val tileStyle: TileStyle = TileStyle.TRANSPARENT,
    val tileSize: TileSize = TileSize.REGULAR,
    val labels: LabelVisibility = LabelVisibility.FOCUSED,
    val dockPosition: DockPosition = DockPosition.BOTTOM,
    val accent: Boolean = true,
    val ghostDots: Boolean = true,
    val cinema: CinemaDelay = CinemaDelay.OFF,
    // v0.7.0 Aura (default off).
    val aura: Boolean = false,
    /** Owner-chosen default after the TV trial (stored explicit choices are kept). */
    val auraMode: AuraMode = AuraMode.WAVE,
    /** 0..100 → AuraConfig.intensity. */
    val auraIntensity: Int = 60,
    /** 50..200 (percent) → AuraConfig.speed. */
    val auraSpeed: Int = 100,
    /** Palette name from AuraPalettes, or [AURA_PALETTE_ALBUM] for colours from the playing album. */
    val auraPalette: String = AURA_PALETTE_ALBUM,
    val auraReducedMotion: Boolean = false,
    /** Ambient frame rate: 15, 20 or 24. */
    val auraFps: Int = 15,
    /** v0.8.1 remote colour buttons (active only while a VOID screen is in front). */
    val remote: RemoteShortcuts = RemoteShortcuts(),
)

const val AURA_PALETTE_ALBUM = "ALBUM"


/** Minimal string key-value storage, so persistence logic can be tested without Android. */
interface KeyValueStore {
    fun get(key: String): String?
    fun put(key: String, value: String?)
    fun clear()
}

class InMemoryStore : KeyValueStore {
    private val map = HashMap<String, String>()
    override fun get(key: String): String? = map[key]
    override fun put(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }
    override fun clear() = map.clear()
}

/**
 * Typed access to VOID's local preferences. No cloud, no account.
 * [revision] increases on every write so screens can cheaply detect changes on resume.
 */
class PreferenceRepository(private val store: KeyValueStore) {

    var revision: Long = 0
        private set

    fun favourites(): List<String>? = store.get(K_FAVOURITES)?.let(::decodeList)

    fun setFavourites(list: List<String>) = write(K_FAVOURITES, encodeList(list))

    fun hidden(): Set<String> {
        val stored = store.get(K_HIDDEN)?.let(::decodeList)?.toSet() ?: return Favorites.DEFAULT_HIDDEN
        val version = store.get(K_HIDDEN_DEFAULTS)?.toIntOrNull() ?: 1
        if (version >= Favorites.HIDDEN_DEFAULTS_VERSION) return stored
        // One-time migration: keep the user's list, add only the newly default-hidden packages.
        val merged = stored + Favorites.HIDDEN_ADDED_V2
        setHidden(merged)
        return merged
    }

    fun setHidden(set: Set<String>) {
        write(K_HIDDEN, encodeList(set.sorted()))
        write(K_HIDDEN_DEFAULTS, Favorites.HIDDEN_DEFAULTS_VERSION.toString())
    }

    fun settings(): VoidSettings {
        val d = VoidSettings()
        return VoidSettings(
            artwork = enumOr(store.get(K_ARTWORK), d.artwork),
            clockFormat = enumOr(store.get(K_CLOCK_FORMAT), d.clockFormat),
            showClock = boolOr(store.get(K_SHOW_CLOCK), d.showClock),
            showDate = boolOr(store.get(K_SHOW_DATE), d.showDate),
            motion = enumOr(store.get(K_MOTION), d.motion),
            reducedMotion = boolOr(store.get(K_REDUCED_MOTION), d.reducedMotion),
            tileStyle = enumOr(store.get(K_TILE_STYLE), d.tileStyle),
            tileSize = enumOr(store.get(K_TILE_SIZE), d.tileSize),
            labels = enumOr(store.get(K_LABELS), d.labels),
            dockPosition = enumOr(store.get(K_DOCK_POSITION), d.dockPosition),
            accent = boolOr(store.get(K_ACCENT), d.accent),
            ghostDots = boolOr(store.get(K_GHOST_DOTS), d.ghostDots),
            cinema = enumOr(store.get(K_CINEMA), d.cinema),
            aura = boolOr(store.get(K_AURA), d.aura),
            auraMode = enumOr(store.get(K_AURA_MODE), d.auraMode),
            auraIntensity = intIn(store.get(K_AURA_INTENSITY), 0..100, d.auraIntensity),
            auraSpeed = intIn(store.get(K_AURA_SPEED), 50..200, d.auraSpeed),
            auraPalette = store.get(K_AURA_PALETTE)?.takeIf { it.isNotBlank() } ?: d.auraPalette,
            auraReducedMotion = boolOr(store.get(K_AURA_REDUCED_MOTION), d.auraReducedMotion),
            auraFps = intIn(store.get(K_AURA_FPS), 15..24, d.auraFps),
            remote = RemoteShortcuts(
                red = enumOr(store.get(K_REMOTE_RED), d.remote.red),
                green = enumOr(store.get(K_REMOTE_GREEN), d.remote.green),
                yellow = enumOr(store.get(K_REMOTE_YELLOW), d.remote.yellow),
                blue = enumOr(store.get(K_REMOTE_BLUE), d.remote.blue),
            ),
        )
    }

    fun setSettings(s: VoidSettings) {
        store.put(K_ARTWORK, s.artwork.name)
        store.put(K_CLOCK_FORMAT, s.clockFormat.name)
        store.put(K_SHOW_CLOCK, s.showClock.toString())
        store.put(K_SHOW_DATE, s.showDate.toString())
        store.put(K_MOTION, s.motion.name)
        store.put(K_REDUCED_MOTION, s.reducedMotion.toString())
        store.put(K_TILE_STYLE, s.tileStyle.name)
        store.put(K_TILE_SIZE, s.tileSize.name)
        store.put(K_LABELS, s.labels.name)
        store.put(K_DOCK_POSITION, s.dockPosition.name)
        store.put(K_ACCENT, s.accent.toString())
        store.put(K_GHOST_DOTS, s.ghostDots.toString())
        store.put(K_CINEMA, s.cinema.name)
        store.put(K_AURA, s.aura.toString())
        store.put(K_AURA_MODE, s.auraMode.name)
        store.put(K_AURA_INTENSITY, s.auraIntensity.toString())
        store.put(K_AURA_SPEED, s.auraSpeed.toString())
        store.put(K_AURA_PALETTE, s.auraPalette)
        store.put(K_AURA_REDUCED_MOTION, s.auraReducedMotion.toString())
        store.put(K_AURA_FPS, s.auraFps.toString())
        store.put(K_REMOTE_RED, s.remote.red.name)
        store.put(K_REMOTE_GREEN, s.remote.green.name)
        store.put(K_REMOTE_YELLOW, s.remote.yellow.name)
        store.put(K_REMOTE_BLUE, s.remote.blue.name)
        revision++
    }

    /** Resets every VOID preference. Affects VOID only, never other apps or system settings. */
    fun reset() {
        store.clear()
        revision++
    }

    private fun write(key: String, value: String) {
        store.put(key, value)
        revision++
    }

    companion object {
        const val K_FAVOURITES = "favourites.v1"
        const val K_HIDDEN = "hidden.v1"
        const val K_HIDDEN_DEFAULTS = "hidden.defaults"
        const val K_ARTWORK = "artwork.v1"
        const val K_CLOCK_FORMAT = "clock_format.v1"
        const val K_SHOW_CLOCK = "show_clock.v1"
        const val K_SHOW_DATE = "show_date.v1"
        const val K_MOTION = "motion.v1"
        const val K_REDUCED_MOTION = "reduced_motion.v1"
        // v0.6.0 appearance (new keys only: earlier preferences are read unchanged).
        const val K_TILE_STYLE = "tile_style.v1"
        const val K_TILE_SIZE = "tile_size.v1"
        const val K_LABELS = "labels.v1"
        const val K_DOCK_POSITION = "dock_position.v1"
        const val K_ACCENT = "accent.v1"
        const val K_GHOST_DOTS = "ghost_dots.v1"
        const val K_CINEMA = "cinema.v1"
        // v0.7.0 Aura.
        const val K_AURA = "aura.v1"
        const val K_AURA_MODE = "aura_mode.v1"
        const val K_AURA_INTENSITY = "aura_intensity.v1"
        const val K_AURA_SPEED = "aura_speed.v1"
        const val K_AURA_PALETTE = "aura_palette.v1"
        const val K_AURA_REDUCED_MOTION = "aura_reduced_motion.v1"
        const val K_AURA_FPS = "aura_fps.v1"
        // v0.8.1 remote colour buttons.
        const val K_REMOTE_RED = "remote_red.v1"
        const val K_REMOTE_GREEN = "remote_green.v1"
        const val K_REMOTE_YELLOW = "remote_yellow.v1"
        const val K_REMOTE_BLUE = "remote_blue.v1"

        // Package names cannot contain '|' so it is a safe separator. Empty string = empty list.
        fun encodeList(list: List<String>): String = list.joinToString("|")
        fun decodeList(s: String): List<String> = if (s.isEmpty()) emptyList() else s.split('|')

        private inline fun <reified E : Enum<E>> enumOr(value: String?, default: E): E =
            value?.let { v -> enumValues<E>().firstOrNull { it.name == v } } ?: default

        private fun intIn(value: String?, range: IntRange, default: Int): Int =
            value?.toIntOrNull()?.takeIf { it in range } ?: default

        private fun boolOr(value: String?, default: Boolean): Boolean = when (value) {
            "true" -> true
            "false" -> false
            else -> default
        }
    }
}
