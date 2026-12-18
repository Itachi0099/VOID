package app.voidtv.launcher.platform.media

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import app.voidtv.launcher.BuildConfig

/** Read-only check of whether the owner has enabled notification access for VOID's listener. Never grants anything. */
object NotificationAccess {
    fun component(context: Context) = ComponentName(context, VoidNotificationListener::class.java)

    /**
     * The standard edition declares no listener, so it never has access, even if a stale approval entry survives from
     * an earlier music install (the system keeps the entry until revoked; it cannot bind a missing component).
     */
    fun granted(context: Context, listener: ComponentName = component(context)): Boolean =
        if (!BuildConfig.MUSIC) false
        else if (Build.VERSION.SDK_INT >= 27) {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .isNotificationListenerAccessGranted(listener)
        } else {
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
                ?.split(':')?.any { ComponentName.unflattenFromString(it) == listener } == true
        }
}
