package app.voidtv.launcher.platform.media

import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState as AndroidPlaybackState
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.voidtv.launcher.BuildConfig
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.core.media.ProviderStatus
import app.voidtv.launcher.core.media.positionAt
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedReader
import java.io.InputStreamReader
import java.lang.ref.WeakReference
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Music edition, EMULATOR ONLY regression harness for the media layer behind Now Playing. All media is synthetic and
 * labelled ("SYNTH ..."); nothing real is read. Needs notification access granted to VoidNotificationListener first
 * (see MediaSessionPlaybackProviderTest); skipped otherwise. The revocation test runs `cmd notification disallow_listener`
 * through UiAutomation (shell identity) and restores access in @After. NEVER run this against a physical TV.
 */
@RunWith(AndroidJUnit4::class)
class MediaSessionRegressionTest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private val listener get() = NotificationAccess.component(ctx)
    private val sessions = mutableListOf<MediaSession>()
    private val providers = mutableListOf<MediaSessionPlaybackProvider>()
    private val events = LinkedBlockingQueue<Any>()
    private object Null

    @Before fun setUp() {
        assertTrue(BuildConfig.MUSIC)
        assumeTrue("notification access not granted on this device", NotificationAccess.granted(ctx))
    }

    @After fun tearDown() {
        instr.runOnMainSync {
            providers.forEach { it.stop() }
            sessions.forEach { try { it.release() } catch (_: Exception) {} }
        }
        if (!NotificationAccess.granted(ctx)) shell("cmd notification allow_listener ${listener.flattenToString()}")
    }

    // ---- helpers -------------------------------------------------------------------------------------------------

    private fun shell(cmd: String): String {
        val pfd = instr.uiAutomation.executeShellCommand(cmd)
        return BufferedReader(InputStreamReader(android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd))).readText()
    }

    private fun art(color: Int, size: Int = 300): Bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { it.eraseColor(color) }

    private fun meta(title: String?, artwork: Bitmap? = null, duration: Long? = 180_000, artist: String? = "SYNTH Artist") =
        MediaMetadata.Builder().apply {
            title?.let { putString(MediaMetadata.METADATA_KEY_TITLE, it) }
            artist?.let { putString(MediaMetadata.METADATA_KEY_ARTIST, it) }
            putString(MediaMetadata.METADATA_KEY_ALBUM, "SYNTH Album")
            duration?.let { putLong(MediaMetadata.METADATA_KEY_DURATION, it) }
            artwork?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) }
        }.build()

    private fun pstate(s: Int, pos: Long = 1_000, speed: Float = 1f, actions: Long = AndroidPlaybackState.ACTION_PLAY_PAUSE) =
        AndroidPlaybackState.Builder().setActions(actions).setState(s, pos, speed).build()

    private fun newSession(name: String, m: MediaMetadata?, s: AndroidPlaybackState?): MediaSession {
        lateinit var ms: MediaSession
        instr.runOnMainSync {
            ms = MediaSession(ctx, name)
            m?.let { ms.setMetadata(it) }
            s?.let { ms.setPlaybackState(it) }
            ms.isActive = true
        }
        sessions += ms
        return ms
    }

    private fun newProvider(): MediaSessionPlaybackProvider {
        lateinit var p: MediaSessionPlaybackProvider
        instr.runOnMainSync { p = MediaSessionPlaybackProvider(ctx, listener, targetPackage = ctx.packageName) }
        providers += p
        return p
    }

    private fun start(p: MediaSessionPlaybackProvider) { instr.runOnMainSync { p.start { events.add(it ?: Null) } } }

    private fun await(sec: Long = 10, pred: (PlaybackInfo) -> Boolean): PlaybackInfo {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(sec)
        while (true) {
            val left = deadline - System.nanoTime()
            check(left > 0) { "timed out waiting for playback event" }
            val e = events.poll(left, TimeUnit.NANOSECONDS) ?: continue
            if (e is PlaybackInfo && pred(e)) return e
        }
    }

    private fun awaitNull(sec: Long = 10) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(sec)
        while (true) {
            val left = deadline - System.nanoTime()
            check(left > 0) { "timed out waiting for null (no playback)" }
            if (events.poll(left, TimeUnit.NANOSECONDS) === Null) return
        }
    }

    // ---- tests ---------------------------------------------------------------------------------------------------

    @Test fun trackTransitionChangesArtworkAndPalette() {
        val s = newSession("void-reg-1", meta("SYNTH Red", art(Color.rgb(200, 30, 30))), pstate(AndroidPlaybackState.STATE_PLAYING))
        start(newProvider())
        val red = await { it.title == "SYNTH Red" && it.artwork != null && it.palette != null }
        assertEquals(300, red.artwork!!.width)               // 300x300 Spotify art is not degraded or upscaled
        assertEquals(300, red.artwork!!.height)
        assertEquals("art", red.palette!!.name)
        instr.runOnMainSync { s.setMetadata(meta("SYNTH Blue", art(Color.rgb(30, 40, 210)))) }
        val blue = await { it.title == "SYNTH Blue" && it.artwork != null && it.palette != null && it.palette !== red.palette }
        assertNotEquals(red.palette!!.colors[0], blue.palette!!.colors[0])
        assertFalse(blue.isMock)
    }

    @Test fun artworkLargerThanCapIsDownscaledToCap() {
        newSession("void-reg-2", meta("SYNTH Big", art(Color.rgb(20, 160, 90), 640)), pstate(AndroidPlaybackState.STATE_PLAYING))
        start(newProvider())
        val i = await { it.title == "SYNTH Big" && it.artwork != null }
        assertEquals(MediaSessionPlaybackProvider.MAX_ART_PX, maxOf(i.artwork!!.width, i.artwork!!.height))
    }

    @Test fun missingMetadataFallsBackWithoutCrash() {
        // no title, no artist, no art, no duration, unknown position
        val bare = MediaMetadata.Builder().build()
        val noPos = AndroidPlaybackState.Builder().setActions(AndroidPlaybackState.ACTION_PLAY_PAUSE)
            .setState(AndroidPlaybackState.STATE_PLAYING, AndroidPlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build()
        newSession("void-reg-3", bare, noPos)
        start(newProvider())
        val i = await { it.state == PlaybackState.PLAYING }
        assertNull(i.title); assertNull(i.artist); assertNull(i.artwork); assertNull(i.palette)
        assertEquals(-1L, i.durationMs)
        // The framework rewrites PLAYBACK_POSITION_UNKNOWN to a small elapsed value (measured, API 34 emulator), so the
        // UI cannot rely on -1 here; it must only never show a position beyond a known duration or a negative one.
        assertTrue(i.positionAt(SystemClock.elapsedRealtime()) >= -1)
    }

    @Test fun missingStateAndMetadataEntirelyIsUnknownNotCrash() {
        newSession("void-reg-3b", null, null)
        start(newProvider())
        val i = await { true }
        assertEquals(PlaybackState.UNKNOWN, i.state)
        assertFalse(i.canPlayPause || i.canNext || i.canPrevious || i.canSeek)
    }

    @Test fun stateNoneFromPlaybackTransferMapsToStoppedThenRecovers() {
        val s = newSession("void-reg-4", meta("SYNTH Transfer"), pstate(AndroidPlaybackState.STATE_PLAYING))
        start(newProvider())
        await { it.state == PlaybackState.PLAYING }
        instr.runOnMainSync { s.setPlaybackState(pstate(AndroidPlaybackState.STATE_NONE, 0, 0f)) }
        await { it.state == PlaybackState.STOPPED }
        instr.runOnMainSync { s.setPlaybackState(pstate(AndroidPlaybackState.STATE_PLAYING)) }
        await { it.state == PlaybackState.PLAYING }
    }

    @Test fun sessionDestroyedThenRecreatedIsReportedBoth() {
        val s = newSession("void-reg-5", meta("SYNTH First"), pstate(AndroidPlaybackState.STATE_PLAYING))
        start(newProvider())
        await { it.title == "SYNTH First" }
        instr.runOnMainSync { s.release() }
        awaitNull()
        newSession("void-reg-5b", meta("SYNTH Second"), pstate(AndroidPlaybackState.STATE_PAUSED))
        val i = await { it.title == "SYNTH Second" }
        assertEquals(PlaybackState.PAUSED, i.state)
    }

    @Test fun inactiveSessionDropsToNull() {
        val s = newSession("void-reg-5c", meta("SYNTH Idle"), pstate(AndroidPlaybackState.STATE_PLAYING))
        start(newProvider())
        await { it.title == "SYNTH Idle" }
        instr.runOnMainSync { s.isActive = false }
        awaitNull()
    }

    @Test fun accessRevocationReportsNeedsAccessAndNullAndStatusCallback() {
        newSession("void-reg-6", meta("SYNTH Revoke"), pstate(AndroidPlaybackState.STATE_PLAYING))
        val p = newProvider()
        val statuses = LinkedBlockingQueue<ProviderStatus>()
        instr.runOnMainSync { p.onStatusChanged = { statuses.add(it) } }
        start(p)
        await { it.title == "SYNTH Revoke" }
        assertEquals(ProviderStatus.READY, statuses.poll(5, TimeUnit.SECONDS))
        shell("cmd notification disallow_listener ${listener.flattenToString()}")
        try {
            awaitNull(15)
            assertEquals(ProviderStatus.NEEDS_ACCESS, statuses.poll(5, TimeUnit.SECONDS))
            assertEquals(ProviderStatus.NEEDS_ACCESS, p.status)
            assertEquals(0, p.retainedArtworkBytes)
        } finally {
            shell("cmd notification allow_listener ${listener.flattenToString()}")
        }
        // Re-grant while "open": provider resumes by itself and delivers the live session again.
        await(15) { it.title == "SYNTH Revoke" }
        assertEquals(ProviderStatus.READY, p.status)
    }

    @Test fun advertisedActionsAreExactlyReflected() {
        val all = AndroidPlaybackState.ACTION_PLAY or AndroidPlaybackState.ACTION_PAUSE or AndroidPlaybackState.ACTION_SKIP_TO_NEXT or
            AndroidPlaybackState.ACTION_SKIP_TO_PREVIOUS or AndroidPlaybackState.ACTION_SEEK_TO
        val s = newSession("void-reg-7", meta("SYNTH Actions"), pstate(AndroidPlaybackState.STATE_PLAYING, actions = all))
        start(newProvider())
        var i = await { it.title == "SYNTH Actions" }
        assertTrue(i.canPlayPause && i.canNext && i.canPrevious && i.canSeek)
        instr.runOnMainSync { s.setPlaybackState(pstate(AndroidPlaybackState.STATE_PLAYING, actions = AndroidPlaybackState.ACTION_PLAY)) }
        i = await { !it.canNext && !it.canSeek }                      // PLAY alone is not enough for play/pause toggling
        assertFalse(i.canPlayPause); assertFalse(i.canPrevious)
        instr.runOnMainSync { s.setPlaybackState(pstate(AndroidPlaybackState.STATE_PLAYING, actions = AndroidPlaybackState.ACTION_SKIP_TO_NEXT)) }
        i = await { it.canNext }
        assertFalse(i.canPlayPause || i.canPrevious || i.canSeek)
        instr.runOnMainSync { s.setPlaybackState(pstate(AndroidPlaybackState.STATE_PLAYING, actions = 0)) }
        i = await { !it.canNext }
        assertFalse(i.canPlayPause || i.canPrevious || i.canSeek)
    }

    @Test fun transportCallsReachTheSessionCallback() {
        val calls = LinkedBlockingQueue<String>()
        val s = newSession("void-reg-8", meta("SYNTH Transport"), pstate(AndroidPlaybackState.STATE_PLAYING))
        instr.runOnMainSync {
            s.setCallback(object : MediaSession.Callback() {
                override fun onPlay() { calls.add("play") }
                override fun onPause() { calls.add("pause") }
                override fun onSkipToNext() { calls.add("next") }
                override fun onSkipToPrevious() { calls.add("previous") }
            })
        }
        val p = newProvider(); start(p)
        await { it.state == PlaybackState.PLAYING }
        lateinit var t: app.voidtv.launcher.core.media.Transport
        instr.runOnMainSync { t = p.transport()!!; t.playPause(); t.next(); t.previous() }
        assertEquals("pause", calls.poll(5, TimeUnit.SECONDS))        // playing -> toggles to pause
        assertEquals("next", calls.poll(5, TimeUnit.SECONDS))
        assertEquals("previous", calls.poll(5, TimeUnit.SECONDS))
        instr.runOnMainSync { s.setPlaybackState(pstate(AndroidPlaybackState.STATE_PAUSED)) }
        await { it.state == PlaybackState.PAUSED }
        instr.runOnMainSync { p.transport()!!.playPause() }
        assertEquals("play", calls.poll(5, TimeUnit.SECONDS))
    }

    @Test fun transportIsNullWithoutASession() {
        val p = newProvider()
        instr.runOnMainSync { assertNull(p.transport()) }
    }

    @Test fun positionIsStableAcrossPlayPausePlay() {
        val s = newSession("void-reg-9", meta("SYNTH Position"), null)
        fun st(state: Int, pos: Long) = AndroidPlaybackState.Builder().setActions(AndroidPlaybackState.ACTION_PLAY_PAUSE)
            .setState(state, pos, if (state == AndroidPlaybackState.STATE_PLAYING) 1f else 0f, SystemClock.elapsedRealtime()).build()
        instr.runOnMainSync { s.setPlaybackState(st(AndroidPlaybackState.STATE_PLAYING, 20_000)) }
        start(newProvider())
        val playing = await { it.state == PlaybackState.PLAYING }
        val a = playing.positionAt(SystemClock.elapsedRealtime())
        Thread.sleep(1_000)
        val b = playing.positionAt(SystemClock.elapsedRealtime())
        assertTrue("advances ~1s: ${b - a}", b - a in 800..1500)
        val frozenAt = playing.positionAt(SystemClock.elapsedRealtime())
        instr.runOnMainSync { s.setPlaybackState(st(AndroidPlaybackState.STATE_PAUSED, frozenAt)) }
        val paused = await { it.state == PlaybackState.PAUSED }
        val p1 = paused.positionAt(SystemClock.elapsedRealtime()); Thread.sleep(700)
        assertEquals(p1, paused.positionAt(SystemClock.elapsedRealtime()))
        assertTrue(kotlin.math.abs(p1 - frozenAt) < 50)
        instr.runOnMainSync { s.setPlaybackState(st(AndroidPlaybackState.STATE_PLAYING, p1)) }
        val resumed = await { it.state == PlaybackState.PLAYING }
        assertTrue("no jump on resume", kotlin.math.abs(resumed.positionAt(SystemClock.elapsedRealtime()) - p1) < 300)
    }

    @Test fun artworkMemoryStaysBoundedOver50TrackChanges() {
        val s = newSession("void-reg-10", meta("SYNTH T0", art(Color.rgb(200, 30, 30))), pstate(AndroidPlaybackState.STATE_PLAYING))
        val p = newProvider(); start(p)
        val published = ArrayList<WeakReference<Bitmap>>()
        var maxRetained = 0
        for (n in 1..50) {
            val c = Color.HSVToColor(floatArrayOf((n * 37f) % 360f, 0.8f, 0.8f))
            instr.runOnMainSync { s.setMetadata(meta("SYNTH T$n", art(c))) }
            val i = await { it.title == "SYNTH T$n" && it.artwork != null }
            published += WeakReference(i.artwork!!)
            instr.runOnMainSync { maxRetained = maxOf(maxRetained, p.retainedArtworkBytes) }
        }
        assertTrue("retained $maxRetained B", maxRetained in 1..(MediaSessionPlaybackProvider.MAX_ART_PX * MediaSessionPlaybackProvider.MAX_ART_PX * 4))
        events.clear()                                              // drop the test's own strong references
        repeat(5) { Runtime.getRuntime().gc(); System.runFinalization(); Thread.sleep(100) }
        val live = published.count { it.get() != null }
        assertTrue("live published bitmaps after GC: $live of 50", live <= 5)
    }

    @Test fun freshProviderRebuildsStateFromLiveSession() {   // process-death restoration: no persisted state
        newSession("void-reg-11", meta("SYNTH Restore", art(Color.rgb(30, 160, 90))), pstate(AndroidPlaybackState.STATE_PAUSED))
        val first = newProvider(); start(first)
        await { it.title == "SYNTH Restore" && it.artwork != null }
        instr.runOnMainSync { first.stop() }                      // "process dies"
        events.clear()
        val second = newProvider(); start(second)                 // "process restarts"
        val i = await { it.title == "SYNTH Restore" && it.artwork != null && it.palette != null }
        assertEquals(PlaybackState.PAUSED, i.state)
    }

    @Test fun repeatedStartStopLeavesNothingBehind() {
        val s = newSession("void-reg-12", meta("SYNTH Cycle", art(Color.rgb(90, 90, 200))), pstate(AndroidPlaybackState.STATE_PLAYING))
        val p = newProvider()
        repeat(20) {
            start(p); await { it.title == "SYNTH Cycle" }
            instr.runOnMainSync { p.stop(); assertEquals(0, p.retainedArtworkBytes) }
        }
        events.clear()
        instr.runOnMainSync { s.setPlaybackState(pstate(AndroidPlaybackState.STATE_PAUSED)) }
        assertNull(events.poll(1, TimeUnit.SECONDS))
    }

    @Test fun missingMetadataDoesNotLeakPreviousTrack() {
        val s = newSession("void-reg-13", meta("SYNTH Has Art", art(Color.rgb(200, 30, 30))), pstate(AndroidPlaybackState.STATE_PLAYING))
        start(newProvider())
        await { it.title == "SYNTH Has Art" && it.artwork != null }
        instr.runOnMainSync { s.setMetadata(meta("SYNTH No Art", null, duration = null)) }
        val i = await { it.title == "SYNTH No Art" }
        assertNull(i.artwork); assertNull(i.palette); assertEquals(-1L, i.durationMs)
        assertNotNull(i.title)
    }
}
