package app.voidtv.launcher.platform.media

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Exists only so the owner can grant notification access, which is what lets MediaSessionManager reveal other apps'
 * media sessions. It deliberately ignores every notification and keeps no data.
 */
class VoidNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) = Unit
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = Unit

    /** The system calls this when the owner revokes access: lets the media provider react at once (no polling). */
    override fun onListenerDisconnected() = NotificationAccessSignal.raise()
    override fun onListenerConnected() = NotificationAccessSignal.raise()
}
