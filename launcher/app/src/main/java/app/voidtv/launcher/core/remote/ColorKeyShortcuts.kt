package app.voidtv.launcher.core.remote

/** What a remote colour button does while a VOID screen is in front (v0.8.1). */
enum class RemoteAction { OFF, HOME, SPOTIFY, NOW_PLAYING, CINEMA }

/** The four colour buttons (android.view.KeyEvent.KEYCODE_PROG_*; measured on the TCL RC833A remote). */
enum class ColorKey(val keyCode: Int) {
    RED(183), GREEN(184), YELLOW(185), BLUE(186);

    companion object {
        fun of(keyCode: Int): ColorKey? = when (keyCode) {
            183 -> RED
            184 -> GREEN
            185 -> YELLOW
            186 -> BLUE
            else -> null
        }
    }
}

/** Per-button assignment. Defaults: RED Home, GREEN Spotify, YELLOW Now Playing, BLUE Cinema. */
data class RemoteShortcuts(
    val red: RemoteAction = RemoteAction.HOME,
    val green: RemoteAction = RemoteAction.SPOTIFY,
    val yellow: RemoteAction = RemoteAction.NOW_PLAYING,
    val blue: RemoteAction = RemoteAction.CINEMA,
) {
    fun actionFor(key: ColorKey): RemoteAction = when (key) {
        ColorKey.RED -> red
        ColorKey.GREEN -> green
        ColorKey.YELLOW -> yellow
        ColorKey.BLUE -> blue
    }

    fun with(key: ColorKey, action: RemoteAction): RemoteShortcuts = when (key) {
        ColorKey.RED -> copy(red = action)
        ColorKey.GREEN -> copy(green = action)
        ColorKey.YELLOW -> copy(yellow = action)
        ColorKey.BLUE -> copy(blue = action)
    }
}

/** What the host screen must do for a consumed colour-key event. */
enum class RemoteEffect {
    /** Consumed with no action: auto-repeats, long press and the key-up of a press that already acted. */
    NONE,
    GO_HOME,
    LAUNCH_SPOTIFY,
    OPEN_NOW_PLAYING,
    ENTER_CINEMA,
    /** Now Playing assigned in the standard edition: short notice only. */
    NOT_IN_EDITION,
    /** Now Playing assigned but no genuine Spotify session is playing or paused: short notice only. */
    NOTHING_PLAYING,
}

/**
 * Pure decision logic for the colour buttons. Plain Kotlin; unit-tested.
 *
 * Held keys: a shortcut acts on the FIRST key-down only (repeatCount == 0, not a long press). Auto-repeats
 * (repeatCount > 0, FLAG_LONG_PRESS) and the key-up are consumed without acting, so holding a button runs its
 * shortcut exactly once. Acting on the down (not the up) keeps the response immediate on the TV remote.
 *
 * Only the four colour keys are ever consumed, and only while their shortcut is enabled. An Off button, and every
 * other key (volume, power, voice/search, media, D-pad, BACK, …) returns null = pass through untouched.
 */
object ColorKeyShortcuts {

    /**
     * @param isDown true for ACTION_DOWN, false for ACTION_UP.
     * @param nowPlayingAvailable AtmospherePolicy.nowPlayingAvailable for this screen. Screens that cannot know it
     *   (Settings) pass true and let VOID Home resolve the request again on arrival.
     * @return null = not consumed; otherwise the event is consumed and the effect applied.
     */
    fun decide(
        keyCode: Int,
        isDown: Boolean,
        repeatCount: Int,
        isLongPress: Boolean,
        shortcuts: RemoteShortcuts,
        musicEdition: Boolean,
        nowPlayingAvailable: Boolean,
    ): RemoteEffect? {
        val key = ColorKey.of(keyCode) ?: return null
        val action = shortcuts.actionFor(key)
        if (action == RemoteAction.OFF) return null
        if (!isDown || repeatCount > 0 || isLongPress) return RemoteEffect.NONE
        return resolve(action, musicEdition, nowPlayingAvailable)
    }

    /** The effect of [action] once triggered. */
    fun resolve(action: RemoteAction, musicEdition: Boolean, nowPlayingAvailable: Boolean): RemoteEffect = when (action) {
        RemoteAction.OFF -> RemoteEffect.NONE
        RemoteAction.HOME -> RemoteEffect.GO_HOME
        RemoteAction.SPOTIFY -> RemoteEffect.LAUNCH_SPOTIFY
        RemoteAction.CINEMA -> RemoteEffect.ENTER_CINEMA
        RemoteAction.NOW_PLAYING -> when {
            !musicEdition -> RemoteEffect.NOT_IN_EDITION
            !nowPlayingAvailable -> RemoteEffect.NOTHING_PLAYING
            else -> RemoteEffect.OPEN_NOW_PLAYING
        }
    }

    /** Actions offered in Settings: Now Playing only in the music edition. */
    fun choices(musicEdition: Boolean): List<RemoteAction> =
        if (musicEdition) RemoteAction.entries else RemoteAction.entries - RemoteAction.NOW_PLAYING

    /** The next offered action after [current] (cyclic). An action not offered in this edition moves on too. */
    fun next(current: RemoteAction, musicEdition: Boolean): RemoteAction {
        val offered = choices(musicEdition)
        val all = RemoteAction.entries
        for (i in 1..all.size) {
            val candidate = all[(current.ordinal + i) % all.size]
            if (candidate in offered) return candidate
        }
        return RemoteAction.OFF
    }

    /** Whether the stored [action] can act in this edition (Settings marks the rest). */
    fun supported(action: RemoteAction, musicEdition: Boolean): Boolean = action in choices(musicEdition)
}
