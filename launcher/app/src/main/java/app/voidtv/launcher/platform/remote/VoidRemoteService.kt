package app.voidtv.launcher.platform.remote

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import app.voidtv.launcher.VoidApp
import app.voidtv.launcher.core.remote.ColorKey
import app.voidtv.launcher.core.remote.RemoteAction
import app.voidtv.launcher.ui.remote.RemoteKeys

/**
 * Optional global RED button (music edition only; declared in the music manifest). Active only after the owner turns it
 * on in the TV's Accessibility settings; VOID never enables it.
 *
 * Privacy / cost: requests key filtering only. No window content, no event types used, nothing logged or stored, no
 * network. [onKeyEvent] returns false at once for every key except KEYCODE_PROG_RED, so volume, power, voice, media and
 * navigation keys pass straight through. RED does whatever the in-app RED shortcut is set to; RED set to Off disables
 * the red shortcut too (in-app emergency switch), but key filtering stays active until the owner turns the service off,
 * so it is not claimed to fix the known volume hold-repeat limitation. Holding RED acts once.
 */
class VoidRemoteService : AccessibilityService() {

    override fun onKeyEvent(event: KeyEvent): Boolean = handle(this, event)

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    companion object {
        /**
         * The whole key policy (testable without binding the service). Returns false at once for every key but RED,
         * and for RED when its shortcut is Off. Otherwise acts on the first down only and consumes repeats and the up.
         */
        fun handle(context: Context, event: KeyEvent, act: (RemoteAction) -> Unit = { perform(context, it) }): Boolean {
            if (event.keyCode != KeyEvent.KEYCODE_PROG_RED) return false
            val action = (context.applicationContext as VoidApp).prefs.settings().remote.actionFor(ColorKey.RED)
            if (action == RemoteAction.OFF) return false
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) act(action)
            return true
        }

        private fun perform(context: Context, action: RemoteAction) {
            runCatching {
                if (action == RemoteAction.SPOTIFY) RemoteKeys.launchSpotify(context)
                else context.startActivity(
                    RemoteKeys.homeIntent(context, action.takeIf { it != RemoteAction.HOME }).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }

        fun component(context: Context) = ComponentName(context, VoidRemoteService::class.java)

        /** Whether the owner has turned the service on (Settings.Secure, read-only). */
        fun enabled(context: Context): Boolean {
            val list = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val me = component(context)
            return list.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
