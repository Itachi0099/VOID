package app.voidtv.launcher.ui.atmosphere

import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.Window
import android.view.WindowManager
import app.voidtv.launcher.core.atmosphere.AtmospherePolicy
import app.voidtv.launcher.core.atmosphere.Scene
import app.voidtv.launcher.core.aura.AuraPalette
import app.voidtv.launcher.core.aura.AuraPalettes
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackProvider
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.core.media.ProviderStatus
import app.voidtv.launcher.core.media.Transport
import app.voidtv.launcher.core.media.positionAt

/** Scenes that can show static imagery honour this (input to [AtmosphereScene.isAnimating]). */
interface MotionAware {
    var reducedMotion: Boolean
}

/**
 * Atmosphere (v0.8.0). Owns scene selection, the playback subscription for its host, and — exclusively — the window's
 * FLAG_KEEP_SCREEN_ON. Every input change recomputes [AtmospherePolicy.keepScreenOn] and applies it at once through
 * [screenOn]; [onPause]/[onStop]/[onDestroy]/[leave] always clear it. No wake locks, no polling, no timers except the
 * one-shot playback-loss grace.
 *
 * Main thread only. Everything platform-facing is injected so the decisions are unit-testable.
 */
class AtmosphereController(
    /** The only write path for the keep-screen-on flag. Use [windowFlag] in activities. */
    private val screenOn: (Boolean) -> Unit,
    private val sceneFactory: (Scene) -> AtmosphereScene?,
    /** Null = no playback (standard edition, Home without music). Created on first resume, kept until destroy. */
    private val providerFactory: () -> PlaybackProvider?,
    private val accessCheck: () -> Boolean,
    private val scheduler: Scheduler,
    private val clock: () -> Long,
    private val musicEdition: Boolean,
) {
    interface Scheduler {
        fun post(delayMs: Long, r: Runnable)
        fun cancel(r: Runnable)
    }

    /** Home's "Now Playing" entry. Called with the new value only when it changes. */
    var onAvailabilityChanged: ((Boolean) -> Unit)? = null
    var onSceneAttached: ((AtmosphereScene) -> Unit)? = null
    var onSceneDetached: ((AtmosphereScene) -> Unit)? = null

    var scene: Scene = Scene.NONE
        private set
    var activeScene: AtmosphereScene? = null
        private set
    private var userEntered = false

    private var resumed = false
    private var accessGranted = false
    private var provider: PlaybackProvider? = null
    private var providerCreated = false
    /** Latest raw snapshot (null when access is off). Drives the policy: loss clears the flag immediately. */
    var playback: PlaybackInfo? = null
        private set
    /** What the scene currently shows; held (frozen) for [LOSS_GRACE_MS] across a loss, then null (fallback). */
    private var shown: PlaybackInfo? = null
    private var shownPalette: AuraPalette? = null
    private var lossPending = false
    private val lossRunnable = Runnable { lossPending = false; show(null); recompute() }

    var reducedMotion = false
        private set
    var available = false
        private set
    /** Last value written through [screenOn]. */
    var keepingScreenOn = false
        private set

    // ---------------------------------------------------------------------------------------------- scene selection

    fun enter(s: Scene, explicitUserEntry: Boolean) {
        if (s != scene) releaseScene()
        scene = s
        userEntered = explicitUserEntry && s == Scene.NOW_PLAYING
        if (resumed) ensureScene()?.let { it.start() }
        recompute()
    }

    /** Leaving the scene (BACK / finish): flag cleared immediately, resources dropped. */
    fun leave() {
        scene = Scene.NONE
        userEntered = false
        releaseScene()
        apply(false, force = true)
    }

    fun setReducedMotion(value: Boolean) {
        if (value == reducedMotion) return
        reducedMotion = value
        (activeScene as? MotionAware)?.reducedMotion = value
        recompute()
    }

    fun dispatchKey(event: KeyEvent): Boolean = activeScene?.onKey(event) == true

    fun transport(): Transport? = provider?.transport()

    // ---------------------------------------------------------------------------------------------- lifecycle

    fun onResume() {
        resumed = true
        accessGranted = accessCheck()
        if (!providerCreated) {
            providerCreated = true
            provider = providerFactory()?.also { it.onStatusChanged = ::onProviderStatus }
        }
        ensureScene()
        provider?.start(::onPlayback) ?: onPlayback(null)
        activeScene?.start()
        recompute()
    }

    fun onPause() {
        resumed = false
        provider?.stop()
        cancelLoss()
        activeScene?.stop()
        apply(false, force = true)
    }

    fun onStop() {
        releaseScene()
        apply(false, force = true)
    }

    fun onDestroy() {
        resumed = false
        provider?.let { it.stop(); it.onStatusChanged = null }
        provider = null; providerCreated = false
        cancelLoss()
        releaseScene()
        playback = null; shown = null
        apply(false, force = true)
    }

    /** Memory pressure: drop the scene while not visible (recreated on the next resume). */
    fun onTrimMemory() {
        if (!resumed) releaseScene()
    }

    // ---------------------------------------------------------------------------------------------- playback

    /** Revocation (NEEDS_ACCESS / UNSUPPORTED) clears the flag and shows the fallback at once; READY re-checks access. */
    private fun onProviderStatus(status: ProviderStatus) {
        if (status == ProviderStatus.READY) {
            accessGranted = accessCheck()
            recompute()
        } else {
            onPlayback(null, revoked = true)
        }
    }

    private fun onPlayback(p: PlaybackInfo?) = onPlayback(p, revoked = false)

    private fun onPlayback(p: PlaybackInfo?, revoked: Boolean) {
        // Re-check access on every provider update: a revocation turns the next update into a loss.
        accessGranted = !revoked && accessCheck()
        playback = if (accessGranted) p else null
        val nowAvailable = AtmospherePolicy.nowPlayingAvailable(musicEdition, accessGranted, playback)
        if (nowAvailable != available) { available = nowAvailable; onAvailabilityChanged?.invoke(nowAvailable) }

        val cur = playback
        if (cur != null && (cur.state == PlaybackState.PLAYING || cur.state == PlaybackState.PAUSED)) {
            cancelLoss()
            show(cur)
        } else {
            val last = shown
            if (last != null && accessGranted) {
                // Track changes / Connect handovers can blink through null/STOPPED: freeze, then fall back.
                if (!lossPending) {
                    show(last.copy(state = PlaybackState.PAUSED, positionMs = last.positionAt(clock()), positionUpdatedAtMs = clock()))
                    lossPending = true
                    scheduler.post(LOSS_GRACE_MS, lossRunnable)
                }
            } else {
                cancelLoss()
                show(null)
            }
        }
        recompute()
    }

    private fun show(p: PlaybackInfo?) {
        shown = p
        val s = activeScene ?: return
        s.bind(p)
        val pal = p?.palette ?: AuraPalettes.FALLBACK
        if (pal !== shownPalette) { s.setPalette(pal, shownPalette != null); shownPalette = pal }
    }

    private fun cancelLoss() {
        if (lossPending) { lossPending = false; scheduler.cancel(lossRunnable) }
    }

    // ---------------------------------------------------------------------------------------------- internals

    private fun ensureScene(): AtmosphereScene? {
        activeScene?.let { return it }
        if (scene == Scene.NONE) return null
        val s = sceneFactory(scene) ?: return null
        activeScene = s
        (s as? MotionAware)?.reducedMotion = reducedMotion
        onSceneAttached?.invoke(s)
        shownPalette = null
        show(shown)
        return s
    }

    private fun releaseScene() {
        val s = activeScene ?: return
        activeScene = null
        shownPalette = null
        s.stop()
        s.release()
        onSceneDetached?.invoke(s)
    }

    private fun recompute() {
        apply(
            AtmospherePolicy.keepScreenOn(
                scene, userEntered, resumed, accessGranted, playback, activeScene?.isAnimating == true,
            ),
        )
    }

    private fun apply(on: Boolean, force: Boolean = false) {
        if (on == keepingScreenOn && !force) return
        keepingScreenOn = on
        screenOn(on)
    }

    companion object {
        /** How long a lost / stopped session keeps its last frame (frozen) before the "Nothing playing" fallback. */
        const val LOSS_GRACE_MS = 4_000L

        /** The single FLAG_KEEP_SCREEN_ON writer, bound to an activity window. */
        fun windowFlag(window: Window): (Boolean) -> Unit = { on ->
            if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}

/** Main-looper [AtmosphereController.Scheduler]. */
class HandlerScheduler(private val handler: Handler = Handler(Looper.getMainLooper())) : AtmosphereController.Scheduler {
    override fun post(delayMs: Long, r: Runnable) { handler.postDelayed(r, delayMs) }
    override fun cancel(r: Runnable) = handler.removeCallbacks(r)
}
