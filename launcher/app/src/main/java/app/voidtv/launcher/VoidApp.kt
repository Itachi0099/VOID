package app.voidtv.launcher

import android.app.ActivityManager
import android.app.Application
import app.voidtv.launcher.core.PreferenceRepository
import app.voidtv.launcher.data.AppRepository
import app.voidtv.launcher.data.SharedPrefsStore
import app.voidtv.launcher.ui.art.ArtworkCache

/** Process-wide singletons, created lazily. No background services, no network. */
class VoidApp : Application() {

    val lowRam: Boolean by lazy { getSystemService(ActivityManager::class.java).isLowRamDevice }
    val prefs: PreferenceRepository by lazy { PreferenceRepository(SharedPrefsStore(this)) }
    val apps: AppRepository by lazy { AppRepository(this) }
    val artwork: ArtworkCache by lazy { ArtworkCache(this, lowRam) }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        artwork.onTrimMemory(level)
    }
}
