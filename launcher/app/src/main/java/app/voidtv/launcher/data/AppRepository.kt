package app.voidtv.launcher.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import app.voidtv.launcher.core.AppCatalog
import app.voidtv.launcher.core.AppEntry
import java.util.concurrent.Executors

/**
 * Discovers launchable TV apps (MAIN + LEANBACK_LAUNCHER) and notices installs/updates/removals.
 * No polling: package broadcasts are delivered only while a listener is registered.
 */
class AppRepository(private val context: Context) {

    private val pm: PackageManager = context.packageManager
    private val listeners = LinkedHashSet<(String?) -> Unit>()
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "void-apps").apply { priority = Thread.MIN_PRIORITY }
    }
    /** Last known app list for instant cold starts; refreshed in the background. Labels only, no icons. */
    private val disk = context.getSharedPreferences("void_catalog", Context.MODE_PRIVATE)

    // Main-thread state.
    private var cached: List<AppEntry>? = null
    private var fresh = false      // loaded from PackageManager during this process
    private var loading = false

    /**
     * Non-blocking: the current list (memory, else disk cache), or null before the first load completes.
     * Schedules a background refresh once per process; listeners get null when the list changes.
     */
    fun snapshot(): List<AppEntry>? {
        if (cached == null) cached = readDisk()
        if (!fresh) refreshAsync()
        return cached
    }

    /** Blocking fallback for screens opened after Home (list is normally already cached). */
    fun apps(): List<AppEntry> = cached ?: load().also { cached = it; fresh = true; writeDisk(it) }

    fun installedPackages(): Set<String> = apps().mapTo(HashSet()) { it.packageName }

    fun find(packageName: String): AppEntry? = apps().firstOrNull { it.packageName == packageName }

    fun refreshAsync() {
        if (loading) return
        loading = true
        worker.execute {
            val result = load()
            main.post {
                loading = false
                fresh = true
                if (result != cached) {
                    cached = result
                    writeDisk(result)
                    listeners.toList().forEach { it(null) }
                }
            }
        }
    }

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

    private fun readDisk(): List<AppEntry>? {
        val s = disk.getString(K_LIST, null) ?: return null
        return s.split('\n').mapNotNull { line ->
            val f = line.split('\t')
            if (f.size == 3) AppEntry(f[0], f[1], f[2]) else null
        }.takeIf { it.isNotEmpty() }
    }

    private fun writeDisk(list: List<AppEntry>) {
        fun clean(x: String) = x.replace('\t', ' ').replace('\n', ' ')
        disk.edit().putString(K_LIST, list.joinToString("\n") {
            "${clean(it.packageName)}\t${clean(it.activityName)}\t${clean(it.label)}"
        }).apply()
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
            fresh = false
            refreshAsync()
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

    private companion object {
        const val TAG = "VOID"
        const val K_LIST = "list.v1"
    }
}
