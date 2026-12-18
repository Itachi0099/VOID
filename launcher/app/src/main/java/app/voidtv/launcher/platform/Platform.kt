package app.voidtv.launcher.platform

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import app.voidtv.launcher.R
import app.voidtv.launcher.core.AppEntry

/** Every intent VOID sends to other apps lives here. VOID never changes system state itself. */
object Platform {

    /**
     * Apps that own live TV / external inputs. Verified on the TCL 43S5K (2026-12-17): the standard
     * TvContract passthrough URI resolves only to TCL's browser, so VOID opens the TV app instead.
     */
    private val TV_INPUT_APPS = listOf(
        "com.mediatek.wwtv.tvcenter",   // MediaTek/TCL TV app (inputs, live TV)
        "com.google.android.tv",        // Google Live Channels
        "com.android.tv",               // AOSP Live TV
    )

    fun launchApp(context: Context, entry: AppEntry): Boolean = start(
        context,
        Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
            .setComponent(ComponentName(entry.packageName, entry.activityName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
    )

    fun openSystemSettings(context: Context): Boolean =
        start(context, Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun openAppInfo(context: Context, packageName: String): Boolean = start(
        context,
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    /** Intent that opens the TV's input/source app, or null if this device has none (button is hidden). */
    fun inputsIntent(context: Context): Intent? {
        val pm = context.packageManager
        for (pkg in TV_INPUT_APPS) {
            val i = pm.getLeanbackLaunchIntentForPackage(pkg) ?: continue
            return i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return null
    }

    fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        Log.w("VOID", "cannot start ${intent.component ?: intent.`package` ?: intent.action}", e)
        Toast.makeText(context, R.string.error_cannot_open, Toast.LENGTH_SHORT).show()
        false
    } catch (e: SecurityException) {
        Log.w("VOID", "not allowed to start ${intent.component ?: intent.`package` ?: intent.action}", e)
        Toast.makeText(context, R.string.error_cannot_open, Toast.LENGTH_SHORT).show()
        false
    }
}
