package app.voidtv.launcher.data

import android.content.Context
import app.voidtv.launcher.core.KeyValueStore

/** Local-only persistence for VOID preferences (private app storage, excluded from backup). */
class SharedPrefsStore(context: Context) : KeyValueStore {
    private val prefs = context.getSharedPreferences("void_prefs", Context.MODE_PRIVATE)
    override fun get(key: String): String? = prefs.getString(key, null)
    override fun put(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }
    override fun clear() { prefs.edit().clear().apply() }
}
