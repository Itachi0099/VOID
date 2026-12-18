package app.voidtv.launcher.core.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MockPlaybackProviderTest {
    private val pending = ArrayList<Runnable>()
    private fun provider() = MockPlaybackProvider(
        clock = { 1000L }, post = { r, _ -> pending.add(r) }, cancel = { r -> pending.remove(r) },
    )

    @Test fun everyInfoIsMockAndNotSpotify() {
        val got = ArrayList<PlaybackInfo?>()
        val p = provider()
        p.start { got.add(it) }
        repeat(4) { pending.toList().also { pending.clear() }.forEach { it.run() } }
        assertEquals(ProviderStatus.READY, p.status)
        assertTrue(got.size >= 4)
        for (i in got) { assertTrue(i!!.isMock); assertEquals("mock", i.sourcePackage); assertNotEquals(SPOTIFY_TV, i.sourcePackage) }
        assertNotEquals(got[0]!!.title, got[1]!!.title)
    }

    @Test fun noCallbacksOrWorkAfterStop() {
        var n = 0
        val p = provider()
        p.start { n++ }
        val queued = pending.toList()
        p.stop()
        assertTrue(pending.isEmpty())
        queued.forEach { it.run() }   // even a stale runnable must stay silent
        assertEquals(1, n)
        assertTrue(pending.isEmpty())
    }
}
