package app.voidtv.launcher.ui.atmosphere

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import app.voidtv.launcher.R
import app.voidtv.launcher.core.aura.AuraPalette
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.ui.design.VoidColors

/**
 * Minimal surface (title, artist, progress) that exercises [NowPlayingScene]'s [NowPlayingProgress] tick. Not the
 * default: [AtmosphereFactory.nowPlaying] creates the immersive NowPlayingView. Kept as a test/diagnostic surface.
 */
class PlaceholderNowPlaying(context: Context) : NowPlayingSurface, NowPlayingProgress {

    private val title = TextView(context, null, 0, R.style.Void_Text_Title).apply { textSize = 32f }
    private val artist = TextView(context, null, 0, R.style.Void_Text_Secondary).apply { textSize = 20f }
    private val bar = ProgressLine(context)

    override val view: View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        val pad = resources.getDimensionPixelSize(R.dimen.safe_h)
        setPadding(pad, pad, pad, pad)
        addView(title)
        addView(artist)
        addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (4 * resources.displayMetrics.density).toInt())
            .apply { topMargin = pad / 2 })
        isFocusable = false
    }

    private var running = false
    override val isAnimating: Boolean get() = running && !reducedMotion
    override var reducedMotion: Boolean = false
    override var onTransport: ((TransportAction) -> Unit)? = null

    override fun bind(playback: PlaybackInfo?) {
        val ctx = view.context
        if (playback == null) {
            title.text = ctx.getString(R.string.now_playing_nothing)
            artist.text = ""
            bar.visibility = View.INVISIBLE
            return
        }
        title.text = playback.title ?: ctx.getString(R.string.now_playing_unknown_title)
        artist.text = if (playback.state == PlaybackState.PAUSED) ctx.getString(R.string.now_playing_paused) else playback.artist.orEmpty()
        bar.visibility = if (playback.durationMs > 0) View.VISIBLE else View.INVISIBLE
    }

    override fun onProgress(positionMs: Long, durationMs: Long) {
        val f = if (positionMs >= 0 && durationMs > 0) positionMs.toFloat() / durationMs else 0f
        if (f != bar.fraction) { bar.fraction = f; bar.invalidate() }
    }

    override fun setPalette(palette: AuraPalette, animate: Boolean) = Unit
    override fun revealControls() = Unit

    override fun handleKey(event: KeyEvent): Boolean {
        val ok = event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER
        if (!ok) return false
        if (event.action == KeyEvent.ACTION_UP) onTransport?.invoke(TransportAction.PLAY_PAUSE)
        return true
    }

    override fun start() { running = true }
    override fun stop() { running = false }
    override fun release() { running = false; onTransport = null }

    private class ProgressLine(context: Context) : View(context) {
        var fraction = 0f
        private val paint = Paint()
        override fun onDraw(canvas: Canvas) {
            paint.color = VoidColors.TILE
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.color = VoidColors.TEXT
            canvas.drawRect(0f, 0f, width * fraction, height.toFloat(), paint)
        }
    }
}
