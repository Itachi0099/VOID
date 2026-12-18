package app.voidtv.launcher.debug

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import app.voidtv.launcher.core.aura.AuraConfig
import app.voidtv.launcher.core.media.PaletteExtractor
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.ui.atmosphere.TransportAction
import app.voidtv.launcher.ui.atmosphere.nowplaying.NowPlayingView

/**
 * DEBUG ONLY. Hosts [NowPlayingView] with labelled SYNTHETIC media (isMock = true → the view shows
 * "SYNTHETIC TEST MEDIA"). Nothing here is Spotify data; the artwork is generated procedurally.
 *
 *   adb shell am start -n app.voidtv.launcher/.debug.NowPlayingDemoActivity \
 *       --es state playing|paused|noart|nothing --es controls shown|hidden  --ez reduced true --ei track 0..2
 * (controls=shown holds the controls on screen for screenshots instead of hiding them after 4 s)
 *
 * Transport buttons act on the synthetic session (play/pause toggles, next/previous switch tracks).
 */
class NowPlayingDemoActivity : Activity() {

    private lateinit var np: NowPlayingView
    /** One generated cover per synthetic track, kept for the activity's life (the view may still fade the old one). */
    private val arts = arrayOfNulls<Bitmap>(3)
    private var track = 0
    private var info: PlaybackInfo? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        np = NowPlayingView(this)
        setContentView(np)
        np.reducedMotion = intent.getBooleanExtra(EXTRA_REDUCED, false)
        np.setAuraConfig(AuraConfig(intensity = 0.55f, fps = 15))
        np.onTransport = ::onTransport
        track = Math.floorMod(intent.getIntExtra(EXTRA_TRACK, 0), TRACKS.size)
        val state = intent.getStringExtra(EXTRA_STATE) ?: "playing"
        info = when (state) {
            "nothing" -> null
            else -> synthetic(
                state = if (state == "paused") PlaybackState.PAUSED else PlaybackState.PLAYING,
                withArt = state != "noart",
            )
        }
        push(animate = false)
        if (intent.getStringExtra(EXTRA_CONTROLS) == "shown") {
            np.hideDelayMs = 600_000L   // screenshot hold; normal auto-hide is NowPlayingView.HIDE_MS (4 s)
            np.post { np.revealControls() }
        }
    }

    private fun synthetic(state: PlaybackState, withArt: Boolean): PlaybackInfo {
        val bmp = if (withArt) arts[track] ?: artwork(track).also { arts[track] = it } else null
        val t = TRACKS[track % TRACKS.size]
        return PlaybackInfo(
            state = state,
            sourcePackage = "synthetic.test",
            title = t[0], artist = t[1], album = t[2],
            artwork = bmp,
            palette = bmp?.let { palette(it) },
            positionMs = 83_000, positionUpdatedAtMs = SystemClock.elapsedRealtime(),
            durationMs = 214_000,
            isMock = true,
            canPlayPause = true, canPrevious = true, canNext = true,
        )
    }

    private fun push(animate: Boolean) {
        val p = info
        np.bind(p)
        np.setPalette(p?.palette ?: PaletteExtractor.FALLBACK, animate)
    }

    private fun onTransport(action: TransportAction) {
        val p = info ?: return
        val now = SystemClock.elapsedRealtime()
        info = when (action) {
            TransportAction.PLAY_PAUSE -> {
                val pos = p.positionMs + if (p.state == PlaybackState.PLAYING) now - p.positionUpdatedAtMs else 0
                p.copy(state = if (p.state == PlaybackState.PLAYING) PlaybackState.PAUSED else PlaybackState.PLAYING,
                    positionMs = pos, positionUpdatedAtMs = now)
            }
            TransportAction.NEXT, TransportAction.PREVIOUS -> {
                track = (track + if (action == TransportAction.NEXT) 1 else TRACKS.size - 1) % TRACKS.size
                synthetic(p.state, p.artwork != null).copy(positionMs = 0)
            }
        }
        push(animate = true)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean = np.handleKey(event) || super.dispatchKeyEvent(event)

    override fun onResume() { super.onResume(); np.start() }

    override fun onPause() { np.stop(); super.onPause() }

    override fun onDestroy() {
        np.release()
        for (i in arts.indices) { arts[i]?.recycle(); arts[i] = null }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_STATE = "state"
        const val EXTRA_CONTROLS = "controls"
        const val EXTRA_REDUCED = "reduced"
        const val EXTRA_TRACK = "track"

        private val TRACKS = arrayOf(
            arrayOf("Synthetic Track", "Test Artist", "Generated Album"),
            arrayOf("Second Synthetic Track With A Much Longer Title", "Test Artist", "Generated Album"),
            arrayOf("Third Track", "Another Test Artist", "Procedural Sessions"),
        )
        private val HUES = arrayOf(
            intArrayOf(0xFFE8613A.toInt(), 0xFF8E2A6B.toInt(), 0xFF1D1340.toInt()),
            intArrayOf(0xFF2EA3A0.toInt(), 0xFF2B4E8C.toInt(), 0xFF0E1A2E.toInt()),
            intArrayOf(0xFFC9B458.toInt(), 0xFF5E7A3A.toInt(), 0xFF1A2414.toInt()),
        )

        /** Procedural 300×300 "cover" (the size Spotify's MediaSession delivers): gradients + rings, no text. */
        fun artwork(index: Int): Bitmap {
            val c = HUES[index % HUES.size]
            val s = 300f
            val bmp = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
            p.shader = LinearGradient(0f, 0f, s, s, intArrayOf(c[0], c[1], c[2]), null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, s, s, p)
            p.shader = RadialGradient(s * 0.68f, s * 0.34f, s * 0.42f, intArrayOf(0x99FFFFFF.toInt(), 0x00FFFFFF), null, Shader.TileMode.CLAMP)
            canvas.drawCircle(s * 0.68f, s * 0.34f, s * 0.42f, p)
            p.shader = null
            p.style = Paint.Style.STROKE
            p.color = 0x55FFFFFF
            for (i in 1..6) { p.strokeWidth = 2f + i * 0.6f; canvas.drawCircle(s * 0.30f, s * 0.72f, i * 18f, p) }
            p.style = Paint.Style.FILL
            p.color = 0xE6080808.toInt()
            canvas.drawCircle(s * 0.30f, s * 0.72f, 10f, p)
            return bmp
        }

        fun palette(bmp: Bitmap) = PaletteExtractor.extract(IntArray(24 * 24).also {
            Bitmap.createScaledBitmap(bmp, 24, 24, true).apply { getPixels(it, 0, 24, 0, 0, 24, 24); recycle() }
        })
    }
}
