package app.voidtv.launcher.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import app.voidtv.launcher.core.AppCatalog
import app.voidtv.launcher.core.AppEntry

/**
 * Discovers launchable TV apps (MAIN + LEANBACK_LAUNCHER) and notices installs/updates/removals.
 * No polling: package broadcasts are delivered only while a listener is registered.
 */
class AppRepository(private val context: Context) {

    private val pm: PackageManager = context.packageManager
    private var cached: List<AppEntry>? = null
    private val listeners = LinkedHashSet<(String?) -> Unit>()

    fun apps(): List<AppEntry> = cached ?: load().also { cached = it }

    fun installedPackages(): Set<String> = apps().mapTo(HashSet()) { it.packageName }

    fun find(packageName: String): AppEntry? = apps().firstOrNull { it.packageName == packageName }

    private fun load(): List<AppEntry> {
        val t0 = SystemClock.elapsedRealtime()
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val raw = pm.queryIntentActivities(query, 0).map { ri ->
            val ai = ri.activityInfo
            AppEntry(ai.packageName, ai.name, ri.loadLabel(pm).toString())
        }
        val result = AppCatalog.build(raw, context.packageName)
        Log.d(TAG, "discovered ${result.size} apps in ${SystemClock.elapsedRealtime() - t0} ms")
        return result
    }

    /** Listener receives the changed package name (or null for a full refresh). */
    fun addListener(l: (String?) -> Unit) {
        if (listeners.isEmpty()) register()
        listeners.add(l)
    }

    fun removeListener(l: (String?) -> Unit) {
        listeners.remove(l)
        if (listeners.isEmpty()) unregister()
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            cached = null
            val pkg = intent.data?.schemeSpecificPart
            listeners.toList().forEach { it(pkg) }
        }
    }
    private var registered = false

    private fun register() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        // Package broadcasts are protected system broadcasts; NOT_EXPORTED still receives them.
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else context.registerReceiver(receiver, filter)
        registered = true
    }

    private fun unregister() {
        if (registered) context.unregisterReceiver(receiver)
        registered = false
    }

    private companion object { const val TAG = "VOID" }
}
