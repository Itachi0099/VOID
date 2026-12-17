package app.voidtv.launcher.core

/**
 * Ordered favourites, stored as package names.
 *
 * The stored list is kept intact when an app is temporarily missing (e.g. mid-update), so a
 * favourite reappears in its old position when the app returns. Only the *displayed* list is filtered.
 */
object Favorites {

    val DEFAULTS: List<String> = listOf(
        "com.google.android.youtube.tv",
        "com.spotify.tv.android",
        "com.netflix.ninja",
        "com.amazon.amazonvideo.livingroom",
        "in.startv.hotstar",                 // JioHotstar
    )

    /**
     * Vendor utilities hidden from VOID until the user restores them (VOID preference only — the packages stay
     * installed and enabled). Applied only while the user has never edited the hidden list.
     */
    val DEFAULT_HIDDEN: Set<String> = setOf(
        "com.tcl.guard",                     // Safety Guard
        "com.tcl.suspension",                // Quick panel
        "com.tcl.browser",                   // BrowseHere
        "com.tcl.waterfall.overseas",        // TCL Channel
    )

    /** What the dock shows: stored order (or defaults on first run), installed and not hidden. */
    fun displayed(stored: List<String>?, installed: Set<String>, hidden: Set<String>): List<String> =
        (stored ?: DEFAULTS).asSequence()
            .filter { it in installed && it !in hidden }
            .distinct()
            .toList()

    fun add(list: List<String>, pkg: String): List<String> = if (pkg in list) list else list + pkg

    fun remove(list: List<String>, pkg: String): List<String> = list.filter { it != pkg }

    /** Moves [pkg] by [delta] positions, clamped to the list bounds. */
    fun move(list: List<String>, pkg: String, delta: Int): List<String> {
        val from = list.indexOf(pkg)
        if (from < 0 || delta == 0) return list
        val to = (from + delta).coerceIn(0, list.lastIndex)
        if (to == from) return list
        return list.toMutableList().apply { add(to, removeAt(from)) }
    }

    /**
     * Combines an edited *displayed* list with the previously stored list so that favourites which
     * were not displayed (uninstalled or hidden) are kept, after the edited ones.
     */
    fun merge(edited: List<String>, stored: List<String>?): List<String> {
        val previous = stored ?: DEFAULTS
        return (edited + previous.filter { it !in edited }).distinct()
    }
}
