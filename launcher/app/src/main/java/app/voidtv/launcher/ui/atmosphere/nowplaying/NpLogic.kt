package app.voidtv.launcher.ui.atmosphere.nowplaying

import android.view.KeyEvent
import app.voidtv.launcher.ui.atmosphere.TransportAction
import kotlin.math.max
import kotlin.math.min

/** Pure helpers for the Now Playing UI (JVM unit-tested; no Android framework calls beyond int constants). */
internal object NpKeys {
    /** Keys the Now Playing UI must never consume: BACK, volume, media and system keys. */
    fun isPassThrough(code: Int): Boolean = when (code) {
        KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_HOME,
        KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_MUTE,
        KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_STOP,
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_HEADSETHOOK,
        KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD, KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD,
        KeyEvent.KEYCODE_MEDIA_STEP_FORWARD, KeyEvent.KEYCODE_MEDIA_STEP_BACKWARD,
        KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_SLEEP, KeyEvent.KEYCODE_WAKEUP,
        -> true
        else -> false
    }

    fun isNavigation(code: Int): Boolean = when (code) {
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        -> true
        else -> isActivate(code)
    }

    fun isActivate(code: Int): Boolean = when (code) {
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A,
        -> true
        else -> false
    }
}

/**
 * Controls visibility + focus state machine. The first navigation key reveals the controls (consumed, including its
 * key-up); while visible LEFT/RIGHT move focus among the advertised buttons and CENTER activates. Pass-through keys
 * (BACK, volume, media) are always [Outcome.IGNORED].
 */
internal class NpControlsModel {
    enum class Outcome { IGNORED, CONSUMED, REVEAL, MOVE, ACTIVATE }

    var visible = false; private set
    /** Advertised actions in on-screen order. */
    var available: List<TransportAction> = emptyList(); private set
    var focus: TransportAction? = null; private set
    private var swallowCode = NONE

    fun setAvailable(previous: Boolean, playPause: Boolean, next: Boolean): Boolean {
        val list = ArrayList<TransportAction>(3)
        if (previous) list.add(TransportAction.PREVIOUS)
        if (playPause) list.add(TransportAction.PLAY_PAUSE)
        if (next) list.add(TransportAction.NEXT)
        if (list == available) return false
        available = list
        if (focus !in list) focus = if (TransportAction.PLAY_PAUSE in list) TransportAction.PLAY_PAUSE else list.firstOrNull()
        return true
    }

    fun reveal(): Boolean { if (visible) return false; visible = true; return true }

    fun hide(): Boolean { swallowCode = NONE; if (!visible) return false; visible = false; return true }

    fun onKey(code: Int, down: Boolean, repeat: Int): Outcome {
        if (NpKeys.isPassThrough(code) || !NpKeys.isNavigation(code)) return Outcome.IGNORED
        if (!down) {
            if (code == swallowCode) { swallowCode = NONE; return Outcome.CONSUMED }
            return if (visible) Outcome.CONSUMED else Outcome.IGNORED
        }
        if (!visible) {
            visible = true
            swallowCode = code
            return Outcome.REVEAL
        }
        if (code == swallowCode) return Outcome.CONSUMED   // auto-repeat of the revealing key
        return when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (move(-1)) Outcome.MOVE else Outcome.CONSUMED
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (move(1)) Outcome.MOVE else Outcome.CONSUMED
            else -> if (NpKeys.isActivate(code) && repeat == 0 && focus != null) Outcome.ACTIVATE else Outcome.CONSUMED
        }
    }

    private fun move(delta: Int): Boolean {
        val i = available.indexOf(focus)
        if (i < 0) return false
        val j = (i + delta).coerceIn(0, available.size - 1)
        if (j == i) return false
        focus = available[j]
        return true
    }

    private companion object { const val NONE = Int.MIN_VALUE }
}

internal object NpMath {
    /** Upscaling limit for low-resolution MediaSession artwork (~300 px): beyond this it looks soft. */
    const val MAX_UPSCALE = 1.5f

    /**
     * Rectangle (l, t, r, b) inside a [frame]-px square for a [bw]×[bh] bitmap: aspect ratio preserved, centred,
     * never larger than the frame nor [maxUpscale] × its own size.
     */
    fun fitArt(bw: Int, bh: Int, frame: Float, maxUpscale: Float, out: FloatArray) {
        if (bw <= 0 || bh <= 0 || frame <= 0f) { out.fill(0f); return }
        val longest = max(bw, bh).toFloat()
        val target = min(frame, longest * maxUpscale)
        val s = target / longest
        val dw = bw * s
        val dh = bh * s
        out[0] = (frame - dw) / 2f; out[1] = (frame - dh) / 2f
        out[2] = out[0] + dw; out[3] = out[1] + dh
    }

    /**
     * Writes [ms] as m:ss (h:mm:ss from one hour) into [out], prefixed with '-' when [negative]. Returns the length.
     * Allocation-free, for onDraw-adjacent use.
     */
    fun formatTime(ms: Long, negative: Boolean, out: CharArray): Int {
        var total = (ms.coerceAtLeast(0) / 1000).toInt()
        val h = total / 3600; total %= 3600
        val m = total / 60
        val s = total % 60
        var n = 0
        if (negative) out[n++] = '-'
        if (h > 0) {
            n = writeInt(h, out, n)
            out[n++] = ':'
            out[n++] = '0' + m / 10
            out[n++] = '0' + m % 10
        } else {
            n = writeInt(m, out, n)
        }
        out[n++] = ':'
        out[n++] = '0' + s / 10
        out[n++] = '0' + s % 10
        return n
    }

    private fun writeInt(v: Int, out: CharArray, start: Int): Int {
        if (v >= 10) { val n = writeInt(v / 10, out, start); out[n] = '0' + v % 10; return n + 1 }
        out[start] = '0' + v
        return start + 1
    }

    /** True when two snapshots describe the same track (title/artist/album). */
    fun sameTrack(t1: String?, a1: String?, b1: String?, t2: String?, a2: String?, b2: String?): Boolean =
        t1 == t2 && a1 == a2 && b1 == b2
}
