package app.voidtv.launcher.core

enum class ArtworkStyle { MONOCHROME, ORIGINAL }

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
)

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
        )
    }

    fun setSettings(s: VoidSettings) {
        store.put(K_ARTWORK, s.artwork.name)
        store.put(K_CLOCK_FORMAT, s.clockFormat.name)
        store.put(K_SHOW_CLOCK, s.showClock.toString())
        store.put(K_SHOW_DATE, s.showDate.toString())
        store.put(K_MOTION, s.motion.name)
        store.put(K_REDUCED_MOTION, s.reducedMotion.toString())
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

        // Package names cannot contain '|' so it is a safe separator. Empty string = empty list.
        fun encodeList(list: List<String>): String = list.joinToString("|")
        fun decodeList(s: String): List<String> = if (s.isEmpty()) emptyList() else s.split('|')

        private inline fun <reified E : Enum<E>> enumOr(value: String?, default: E): E =
            value?.let { v -> enumValues<E>().firstOrNull { it.name == v } } ?: default

        private fun boolOr(value: String?, default: Boolean): Boolean = when (value) {
            "true" -> true
            "false" -> false
            else -> default
        }
    }
}
