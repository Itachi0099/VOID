package app.voidtv.launcher.platform.media

import android.content.ComponentName
import android.content.Context
import app.voidtv.launcher.BuildConfig
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackProvider
import app.voidtv.launcher.core.media.ProviderStatus
import app.voidtv.launcher.core.media.Transport

/**
 * Fans ONE source provider out to several consumers (Home's Aura and Atmosphere, Now Playing), so the MediaSession is
 * attached and artwork decoded once. The source runs while at least one subscriber is started; the last snapshot is
 * replayed to a subscriber that starts later. Main thread only. Nothing is stored beyond the in-memory last snapshot.
 */
class PlaybackHub(private val source: PlaybackProvider) {
    private val subs = LinkedHashMap<Sub, (PlaybackInfo?) -> Unit>()
    private var running = false
    private var last: PlaybackInfo? = null

    fun subscriber(): PlaybackProvider = Sub()

    private fun dispatch(p: PlaybackInfo?) {
        last = p
        for (l in subs.values.toList()) l(p)
    }

    private fun statusChanged(s: ProviderStatus) {
        for (sub in subs.keys.toList()) sub.onStatusChanged?.invoke(s)
    }

    private inner class Sub : PlaybackProvider {
        override val status: ProviderStatus get() = source.status
        override var onStatusChanged: ((ProviderStatus) -> Unit)? = null

        override fun start(listener: (PlaybackInfo?) -> Unit) {
            subs[this] = listener
            if (!running) {
                running = true
                source.onStatusChanged = ::statusChanged
                source.start(::dispatch)
            } else {
                listener(last)
            }
        }

        override fun stop() {
            if (subs.remove(this) == null) return
            if (subs.isEmpty() && running) {
                running = false
                source.stop()
                source.onStatusChanged = null
                last = null
            }
        }

        override fun transport(): Transport? = if (subs.containsKey(this)) source.transport() else null
    }

    companion object {
        @Volatile private var shared: PlaybackHub? = null

        /** Process-wide subscriber to genuine Spotify playback; null in the standard edition. */
        fun subscriber(context: Context): PlaybackProvider? {
            if (!BuildConfig.MUSIC) return null
            val hub = shared ?: synchronized(this) {
                shared ?: PlaybackHub(
                    MediaSessionPlaybackProvider(
                        context.applicationContext,
                        ComponentName(context.applicationContext, VoidNotificationListener::class.java),
                    )
                ).also { shared = it }
            }
            return hub.subscriber()
        }
    }
}
