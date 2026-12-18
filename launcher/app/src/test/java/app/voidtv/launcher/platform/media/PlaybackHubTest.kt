package app.voidtv.launcher.platform.media

import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackProvider
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.core.media.ProviderStatus
import app.voidtv.launcher.core.media.SPOTIFY_TV
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackHubTest {
    private class Source : PlaybackProvider {
        var starts = 0; var stops = 0
        var listener: ((PlaybackInfo?) -> Unit)? = null
        override var status = ProviderStatus.READY
        override var onStatusChanged: ((ProviderStatus) -> Unit)? = null
        override fun start(listener: (PlaybackInfo?) -> Unit) { starts++; this.listener = listener }
        override fun stop() { stops++; listener = null }
    }

    private val playing = PlaybackInfo(PlaybackState.PLAYING, SPOTIFY_TV)

    @Test fun oneSourceForManySubscribersAndReplay() {
        val src = Source(); val hub = PlaybackHub(src)
        val a = hub.subscriber(); val b = hub.subscriber()
        val gotA = mutableListOf<PlaybackInfo?>(); val gotB = mutableListOf<PlaybackInfo?>()
        a.start { gotA += it }
        src.listener!!(playing)
        b.start { gotB += it }
        assertEquals(1, src.starts)
        assertEquals(listOf(playing), gotA)
        assertEquals(listOf(playing), gotB) // replayed
        src.listener!!(null)
        assertEquals(2, gotA.size); assertEquals(2, gotB.size)
    }

    @Test fun sourceStopsWithLastSubscriberAndStatusFansOut() {
        val src = Source(); val hub = PlaybackHub(src)
        val a = hub.subscriber(); val b = hub.subscriber()
        var statusA: ProviderStatus? = null; var statusB: ProviderStatus? = null
        a.onStatusChanged = { statusA = it }; b.onStatusChanged = { statusB = it }
        a.start {}; b.start {}
        src.onStatusChanged!!(ProviderStatus.NEEDS_ACCESS)
        assertEquals(ProviderStatus.NEEDS_ACCESS, statusA); assertEquals(ProviderStatus.NEEDS_ACCESS, statusB)
        a.stop(); assertEquals(0, src.stops)
        a.stop(); assertEquals(0, src.stops) // idempotent
        b.stop(); assertEquals(1, src.stops)
        assertNull(src.onStatusChanged)
        assertNull(a.transport())
    }
}
