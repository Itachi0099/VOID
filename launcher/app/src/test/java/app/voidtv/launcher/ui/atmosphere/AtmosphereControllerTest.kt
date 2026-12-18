package app.voidtv.launcher.ui.atmosphere

import android.view.View
import app.voidtv.launcher.core.atmosphere.Scene
import app.voidtv.launcher.core.aura.AuraPalette
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackProvider
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.core.media.ProviderStatus
import app.voidtv.launcher.core.media.SPOTIFY_TV
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** AtmosphereController decisions with fakes (no Android framework). */
class AtmosphereControllerTest {

    private class FakeScene : AtmosphereScene, MotionAware {
        override val view: View get() = throw UnsupportedOperationException()
        var running = false
        var released = false
        val bound = ArrayList<PlaybackInfo?>()
        override var reducedMotion = false
        override val isAnimating get() = running && !released && !reducedMotion
        override fun bind(playback: PlaybackInfo?) { bound += playback }
        override fun setPalette(palette: AuraPalette, animate: Boolean) = Unit
        override fun start() { running = true }
        override fun stop() { running = false }
        override fun release() { released = true; running = false }
    }

    private class FakeProvider : PlaybackProvider {
        override var status = ProviderStatus.READY
        var listener: ((PlaybackInfo?) -> Unit)? = null
        override var onStatusChanged: ((ProviderStatus) -> Unit)? = null
        fun status(s: ProviderStatus) { status = s; onStatusChanged?.invoke(s) }
        override fun start(listener: (PlaybackInfo?) -> Unit) { this.listener = listener }
        override fun stop() { listener = null }
        fun emit(p: PlaybackInfo?) = listener?.invoke(p)
    }

    private class FakeScheduler : AtmosphereController.Scheduler {
        val pending = ArrayList<Runnable>()
        override fun post(delayMs: Long, r: Runnable) { pending += r }
        override fun cancel(r: Runnable) { pending.remove(r) }
        fun runAll() { val l = pending.toList(); pending.clear(); l.forEach { it.run() } }
    }

    private val playing = PlaybackInfo(
        PlaybackState.PLAYING, SPOTIFY_TV, title = "Synthetic Track", positionMs = 1_000, positionUpdatedAtMs = 100,
        durationMs = 200_000, canPlayPause = true,
    )
    private val flags = ArrayList<Boolean>()
    private var access = true
    private val provider = FakeProvider()
    private val scheduler = FakeScheduler()
    private val scenes = ArrayList<FakeScene>()
    private var now = 1_000L

    private fun controller(music: Boolean = true, withProvider: Boolean = true) = AtmosphereController(
        screenOn = { flags += it },
        sceneFactory = { s -> if (s == Scene.NOW_PLAYING) FakeScene().also { scenes += it } else null },
        providerFactory = { if (withProvider) provider else null },
        accessCheck = { access },
        scheduler = scheduler,
        clock = { now },
        musicEdition = music,
    )

    private fun playingController(): AtmosphereController = controller().apply {
        enter(Scene.NOW_PLAYING, explicitUserEntry = true)
        onResume()
        provider.emit(playing)
        assertTrue(keepingScreenOn)
    }

    private val flagOn get() = flags.lastOrNull() == true

    @Test fun setWhilePlayingAndAnimating() {
        playingController()
        assertTrue(flagOn)
    }

    @Test fun neverWithoutExplicitEntry() {
        val c = controller()
        c.enter(Scene.NOW_PLAYING, explicitUserEntry = false)
        c.onResume(); provider.emit(playing)
        assertFalse(c.keepingScreenOn); assertFalse(flagOn)
    }

    @Test fun clearedOnPause() {
        val c = playingController()
        provider.emit(playing.copy(state = PlaybackState.PAUSED))
        assertFalse(c.keepingScreenOn); assertFalse(flagOn)
        provider.emit(playing)
        assertTrue(flagOn)
    }

    @Test fun clearedImmediatelyOnStopOrLossThenFallbackAfterGrace() {
        val c = playingController()
        provider.emit(null)
        assertFalse(flagOn)
        val scene = scenes.single()
        // Frozen last frame during the grace period, then the fallback.
        assertEquals(PlaybackState.PAUSED, scene.bound.last()!!.state)
        assertEquals(1, scheduler.pending.size)
        scheduler.runAll()
        assertNull(scene.bound.last())
        assertFalse(c.keepingScreenOn)

        provider.emit(playing)
        assertTrue(flagOn)
        provider.emit(playing.copy(state = PlaybackState.STOPPED))
        assertFalse(flagOn)
    }

    @Test fun recoveryWithinGraceCancelsFallback() {
        playingController()
        provider.emit(null)
        provider.emit(playing.copy(title = "Next"))
        assertTrue(scheduler.pending.isEmpty())
        assertEquals("Next", scenes.single().bound.last()!!.title)
        assertTrue(flagOn)
    }

    @Test fun clearedOnAccessRevokedAtNextUpdate() {
        val c = playingController()
        access = false
        provider.emit(playing)
        assertFalse(flagOn)
        assertFalse(c.available)
        assertNull(scenes.single().bound.last())
    }

    @Test fun clearedImmediatelyOnProviderStatusRevocationAndRestoredOnRegrant() {
        val c = playingController()
        provider.status(ProviderStatus.NEEDS_ACCESS)   // access check still says true: the signal alone must clear
        assertFalse(flagOn); assertFalse(c.available)
        assertNull(scenes.single().bound.last())
        assertTrue(scheduler.pending.isEmpty())
        provider.status(ProviderStatus.READY)
        provider.emit(playing)
        assertTrue(flagOn); assertTrue(c.available)
    }

    @Test fun statusCallbackDetachedOnDestroy() {
        val c = playingController()
        c.onDestroy()
        assertNull(provider.onStatusChanged)
    }

    @Test fun clearedOnAccessRevokedAtResume() {
        val c = playingController()
        c.onPause()
        access = false
        c.onResume()
        provider.emit(playing)
        assertFalse(c.keepingScreenOn); assertFalse(flagOn)
    }

    @Test fun clearedOnReducedMotionStaticImagery() {
        val c = playingController()
        c.setReducedMotion(true)
        assertTrue(scenes.single().reducedMotion)
        assertFalse(flagOn)
        c.setReducedMotion(false)
        assertTrue(flagOn)
    }

    @Test fun clearedOnActivityPauseStopDestroy() {
        val c = playingController()
        c.onPause()
        assertFalse(flagOn); assertFalse(scenes.single().running); assertNull(provider.listener)
        c.onStop()
        assertTrue(scenes.single().released); assertNull(c.activeScene)
        c.onResume(); provider.emit(playing)
        assertTrue(flagOn)
        assertEquals(2, scenes.size)
        c.onPause(); c.onStop(); c.onDestroy()
        assertFalse(flagOn)
    }

    @Test fun clearedOnLeave() {
        val c = playingController()
        c.leave()
        assertFalse(flagOn); assertTrue(scenes.single().released); assertEquals(Scene.NONE, c.scene)
        provider.emit(playing)
        assertFalse(flagOn)
    }

    @Test fun cinemaNeverKeepsScreenOn() {
        val c = controller()
        c.enter(Scene.CINEMA, explicitUserEntry = true)
        c.onResume(); provider.emit(playing)
        assertFalse(c.keepingScreenOn); assertFalse(flags.contains(true))
    }

    @Test fun mockOrOtherSourceNeverKeepsScreenOn() {
        val c = controller()
        c.enter(Scene.NOW_PLAYING, true); c.onResume()
        provider.emit(playing.copy(isMock = true)); assertFalse(c.keepingScreenOn)
        provider.emit(playing.copy(sourcePackage = "other.app")); assertFalse(c.keepingScreenOn)
    }

    @Test fun availabilityFollowsPolicy() {
        val seen = ArrayList<Boolean>()
        val c = controller()
        c.onAvailabilityChanged = { seen += it }
        c.enter(Scene.CINEMA, false); c.onResume()
        provider.emit(playing); provider.emit(playing.copy(state = PlaybackState.PAUSED)); provider.emit(null)
        assertEquals(listOf(true, false), seen)
    }

    @Test fun standardEditionNeverAvailable() {
        val seen = ArrayList<Boolean>()
        val c = controller(music = false, withProvider = false)
        c.onAvailabilityChanged = { seen += it }
        c.enter(Scene.CINEMA, false); c.onResume(); c.onPause(); c.onResume()
        assertTrue(seen.isEmpty()); assertFalse(c.available); assertFalse(flags.contains(true))
    }

    @Test fun trimReleasesOnlyWhenNotResumed() {
        val c = playingController()
        c.onTrimMemory(); assertFalse(scenes.single().released)
        c.onPause(); c.onTrimMemory(); assertTrue(scenes.single().released)
    }
}
