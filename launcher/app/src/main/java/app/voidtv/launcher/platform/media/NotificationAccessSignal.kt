package app.voidtv.launcher.platform.media

import android.os.Handler
import android.os.Looper

/**
 * Tiny in-process fan-out of "the notification listener connection changed" (main thread). VoidNotificationListener
 * raises it from onListenerConnected/onListenerDisconnected; the provider re-checks access on it. Holds no data.
 */
internal object NotificationAccessSignal {
    private val main = Handler(Looper.getMainLooper())
    private val listeners = LinkedHashSet<() -> Unit>()   // main thread only

    fun register(l: () -> Unit) { listeners.add(l) }
    fun unregister(l: () -> Unit) { listeners.remove(l) }

    /** Safe from any thread. */
    fun raise() { main.post { listeners.toList().forEach { it() } } }
}
