package app.voidtv.launcher.ui.atmosphere

import android.content.Context
import app.voidtv.launcher.BuildConfig
import app.voidtv.launcher.core.media.PlaybackProvider
import app.voidtv.launcher.platform.media.PlaybackHub
import app.voidtv.launcher.platform.media.NotificationAccess
import app.voidtv.launcher.ui.atmosphere.nowplaying.NowPlayingView

/**
 * Where Atmosphere meets the worker-built parts (Now Playing UI, playback provider, access check). Each is a plain
 * function so instrumented tests can substitute fakes; [reset] restores the defaults.
 */
object AtmosphereFactory {
    private val defaultNowPlaying: (Context) -> NowPlayingSurface = { NowPlayingView(it) }
    /** One shared Spotify session reader per process (see PlaybackHub); null in the standard edition. */
    private val defaultProvider: (Context) -> PlaybackProvider? = { ctx -> PlaybackHub.subscriber(ctx) }
    private val defaultAccess: (Context) -> Boolean = { ctx -> BuildConfig.MUSIC && NotificationAccess.granted(ctx) }

    @Volatile var nowPlaying: (Context) -> NowPlayingSurface = defaultNowPlaying
    /** Genuine Spotify data only; the standard edition never has a provider. */
    @Volatile var provider: (Context) -> PlaybackProvider? = defaultProvider
    /** Read-only notification access check (never grants anything). */
    @Volatile var accessGranted: (Context) -> Boolean = defaultAccess

    fun reset() {
        nowPlaying = defaultNowPlaying
        provider = defaultProvider
        accessGranted = defaultAccess
    }
}
