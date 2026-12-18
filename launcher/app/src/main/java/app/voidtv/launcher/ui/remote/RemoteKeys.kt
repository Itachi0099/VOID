package app.voidtv.launcher.ui.remote

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import android.widget.Toast
import app.voidtv.launcher.BuildConfig
import app.voidtv.launcher.R
import app.voidtv.launcher.VoidApp
import app.voidtv.launcher.core.media.SPOTIFY_TV
import app.voidtv.launcher.core.remote.ColorKey
import app.voidtv.launcher.core.remote.ColorKeyShortcuts
import app.voidtv.launcher.core.remote.RemoteAction
import app.voidtv.launcher.core.remote.RemoteEffect
import app.voidtv.launcher.platform.Platform
import app.voidtv.launcher.ui.home.HomeActivity

/** The screen-specific half of a colour-button shortcut. Spotify and the notices are handled by [RemoteKeys]. */
interface RemoteTarget {
    /** AtmospherePolicy.nowPlayingAvailable for this screen; screens that cannot know it return true (Home re-checks). */
    val nowPlayingAvailable: Boolean
    fun goHome()
    fun enterCinema()
    fun openNowPlaying()
}

/**
 * Thin dispatcher for the remote colour buttons (v0.8.1), shared by every VOID activity so they all behave the same.
 * Call [dispatch] at the start of Activity.dispatchKeyEvent. Needs no permission or accessibility service: works only while a VOID window has focus.
 * Decisions live in [ColorKeyShortcuts]; nothing transient is stored (process death / recreation safe).
 */
object RemoteKeys {
    /** HomeActivity extra: a [RemoteAction] name requested from another VOID screen, resolved by Home on resume. */
    const val EXTRA_REMOTE_ACTION = "void.remote.action"

    /** @return true only for a colour key whose shortcut is enabled. Every other key returns false untouched. */
    fun dispatch(activity: Activity, event: KeyEvent, target: RemoteTarget): Boolean {
        if (ColorKey.of(event.keyCode) == null) return false // fast path: never read preferences for other keys
        val isDown = when (event.action) {
            KeyEvent.ACTION_DOWN -> true
            KeyEvent.ACTION_UP -> false
            else -> return false
        }
        val shortcuts = (activity.application as VoidApp).prefs.settings().remote
        val effect = ColorKeyShortcuts.decide(
            keyCode = event.keyCode,
            isDown = isDown,
            repeatCount = event.repeatCount,
            isLongPress = event.isLongPress,
            shortcuts = shortcuts,
            musicEdition = BuildConfig.MUSIC,
            nowPlayingAvailable = target.nowPlayingAvailable,
        ) ?: return false
        apply(activity, effect, target)
        return true
    }

    fun apply(activity: Activity, effect: RemoteEffect, target: RemoteTarget) {
        when (effect) {
            RemoteEffect.NONE -> Unit
            RemoteEffect.GO_HOME -> target.goHome()
            RemoteEffect.LAUNCH_SPOTIFY -> launchSpotify(activity)
            RemoteEffect.OPEN_NOW_PLAYING -> target.openNowPlaying()
            RemoteEffect.ENTER_CINEMA -> target.enterCinema()
            RemoteEffect.NOT_IN_EDITION -> toast(activity, R.string.remote_toast_not_in_edition)
            RemoteEffect.NOTHING_PLAYING -> toast(activity, R.string.remote_toast_nothing_playing)
        }
    }

    /** Opens Spotify through its TV launch intent; a short notice (no crash) when it is not installed. */
    fun launchSpotify(context: Context): Boolean {
        val pm = context.packageManager
        val intent = pm.getLeanbackLaunchIntentForPackage(SPOTIFY_TV)
        if (intent == null) {
            toast(context, R.string.remote_toast_no_spotify)
            return false
        }
        return Platform.start(
            context,
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
        )
    }

    /** VOID Home, clearing any VOID screens above it; [action] (if any) is carried out by Home once resumed. */
    fun homeIntent(context: Context, action: RemoteAction? = null): Intent =
        Intent(context, HomeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .apply { if (action != null) putExtra(EXTRA_REMOTE_ACTION, action.name) }

    /** Reads (and removes) a Home request carried by [intent]. */
    fun takeRequest(intent: Intent?): RemoteAction? {
        val name = intent?.getStringExtra(EXTRA_REMOTE_ACTION) ?: return null
        intent.removeExtra(EXTRA_REMOTE_ACTION)
        return RemoteAction.entries.firstOrNull { it.name == name }
    }

    /** Target for VOID screens other than Home: Home, Cinema and Now Playing are resolved by VOID Home. */
    fun viaHome(activity: Activity): RemoteTarget = object : RemoteTarget {
        override val nowPlayingAvailable: Boolean get() = true // unknown here: Home re-checks on arrival
        override fun goHome() = activity.startActivity(homeIntent(activity))
        override fun enterCinema() = activity.startActivity(homeIntent(activity, RemoteAction.CINEMA))
        override fun openNowPlaying() = activity.startActivity(homeIntent(activity, RemoteAction.NOW_PLAYING))
    }

    private fun toast(context: Context, res: Int) = Toast.makeText(context, res, Toast.LENGTH_SHORT).show()
}
