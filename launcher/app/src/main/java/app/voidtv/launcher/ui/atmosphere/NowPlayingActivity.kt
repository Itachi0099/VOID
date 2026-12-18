package app.voidtv.launcher.ui.atmosphere

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import app.voidtv.launcher.BuildConfig
import app.voidtv.launcher.R
import app.voidtv.launcher.VoidApp
import app.voidtv.launcher.core.atmosphere.Scene
import app.voidtv.launcher.core.aura.AuraConfig
import app.voidtv.launcher.ui.atmosphere.nowplaying.NowPlayingView
import app.voidtv.launcher.core.remote.RemoteAction
import app.voidtv.launcher.ui.remote.RemoteKeys
import app.voidtv.launcher.ui.remote.RemoteTarget

/**
 * Full-screen Now Playing (music edition only; declared in src/music/AndroidManifest.xml, not exported). Entered only
 * explicitly from VOID Home. BACK finishes (returns to Home). Volume and media keys are never consumed, so they keep
 * reaching the system and Spotify's session. The screen-on flag is owned by [AtmosphereController].
 */
class NowPlayingActivity : Activity() {

    internal lateinit var atmosphere: AtmosphereController
        private set
    private lateinit var container: FrameLayout

    /** Colour buttons: YELLOW is a no-op here; Home and Cinema leave via VOID Home. */
    private val remoteTarget = object : RemoteTarget {
        override val nowPlayingAvailable: Boolean get() = true
        override fun goHome() { startActivity(RemoteKeys.homeIntent(this@NowPlayingActivity)); finish() }
        override fun enterCinema() { startActivity(RemoteKeys.homeIntent(this@NowPlayingActivity, RemoteAction.CINEMA)); finish() }
        override fun openNowPlaying() = Unit
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        container = FrameLayout(this).apply { setBackgroundColor(getColor(R.color.void_bg)) }
        setContentView(container)
        val ctx: Context = this
        atmosphere = AtmosphereController(
            screenOn = AtmosphereController.windowFlag(window),
            sceneFactory = { s ->
                if (s == Scene.NOW_PLAYING) NowPlayingScene(AtmosphereFactory.nowPlaying(ctx), { atmosphere.transport() }) else null
            },
            providerFactory = { AtmosphereFactory.provider(ctx) },
            accessCheck = { AtmosphereFactory.accessGranted(ctx) },
            scheduler = HandlerScheduler(),
            clock = SystemClock::elapsedRealtime,
            musicEdition = BuildConfig.MUSIC,
        )
        atmosphere.onSceneAttached = { s ->
            applyAuraConfig(s.view)
            container.addView(s.view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        atmosphere.onSceneDetached = { s -> container.removeView(s.view) }
        atmosphere.enter(Scene.NOW_PLAYING, explicitUserEntry = intent?.getBooleanExtra(EXTRA_USER_ENTERED, false) == true)
    }

    override fun onResume() {
        super.onResume()
        val s = (application as VoidApp).prefs.settings()
        atmosphere.setReducedMotion(s.reducedMotion || s.auraReducedMotion || !ValueAnimator.areAnimatorsEnabled())
        atmosphere.activeScene?.let { applyAuraConfig(it.view) }
        atmosphere.onResume()
    }

    /** The immersive view hosts its own Aura edge light; it follows VOID's Aura appearance settings. */
    private fun applyAuraConfig(v: View) {
        val nv = v as? NowPlayingView ?: return
        val s = (application as VoidApp).prefs.settings()
        nv.setAuraConfig(
            AuraConfig(
                mode = s.auraMode,
                intensity = (s.auraIntensity / 100f).coerceIn(0f, 1f),
                speed = (s.auraSpeed / 100f).coerceIn(0.5f, 2f),
                fps = s.auraFps.coerceIn(15, 24),
                reducedMotion = false, // applied by the scene through NowPlayingSurface.reducedMotion
            ),
        )
    }

    override fun onPause() {
        atmosphere.onPause()
        super.onPause()
    }

    override fun onStop() {
        atmosphere.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        atmosphere.onDestroy()
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        atmosphere.onTrimMemory()
    }

    override fun finish() {
        atmosphere.leave()
        super.finish()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) finish()
            return true
        }
        if (RemoteKeys.dispatch(this, event, remoteTarget)) return true
        if (atmosphere.dispatchKey(event)) return true
        return super.dispatchKeyEvent(event)
    }

    companion object {
        /** Set by VOID Home's Now Playing entry: the explicit user entry required by AtmospherePolicy. */
        const val EXTRA_USER_ENTERED = "void.nowplaying.user"

        fun intent(context: Context): Intent =
            Intent(context, NowPlayingActivity::class.java).putExtra(EXTRA_USER_ENTERED, true)
    }
}
