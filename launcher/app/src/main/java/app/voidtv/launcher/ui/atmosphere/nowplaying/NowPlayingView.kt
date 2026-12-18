package app.voidtv.launcher.ui.atmosphere.nowplaying

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import app.voidtv.launcher.R
import app.voidtv.launcher.core.ClockText
import app.voidtv.launcher.core.aura.AuraConfig
import app.voidtv.launcher.core.aura.AuraMode
import app.voidtv.launcher.core.aura.AuraPalette
import app.voidtv.launcher.core.aura.AuraPalettes
import app.voidtv.launcher.core.aura.AuraProfile
import app.voidtv.launcher.core.aura.AuraSurface
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.ui.atmosphere.NowPlayingSurface
import app.voidtv.launcher.ui.atmosphere.TransportAction
import app.voidtv.launcher.ui.design.VoidColors
import app.voidtv.launcher.ui.dot.DotMatrixView
import app.voidtv.launcher.ui.home.AuraFactory
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.sin

/**
 * Immersive Now Playing (v0.8.0). Landscape, designed on a 720p grid and scaled to the view height.
 *
 * Left: square artwork (≤ 1.5× its own size, rounded, cross-fading). Right column, bottom-anchored to the artwork:
 * dot-matrix status, title, artist, album, progress, and the advertised transport buttons. Behind: album wash +
 * palette glows ([NpBackdropView]) and the Aura edge light. Top-right: a small dim dot-matrix clock.
 *
 * Cost model: no metadata polling. While started, one 4 Hz handler tick (1 Hz in reduced motion) interpolates the
 * progress (redraws only the progress view, only on a visible change) and drifts backdrop/artwork a few px through
 * render-node translation (no onDraw). Aura renders at its own capped fps (15 by default). Cross-fades use short
 * ValueAnimators. Stopped: no ticks, Aura stopped, nothing invalidated. Reduced motion: static imagery, Aura off.
 *
 * Controls: hidden by default; the first navigation key (or [revealControls]) shows them, they hide 4 s after the
 * last input. BACK, volume and media keys are never consumed.
 */
class NowPlayingView(context: Context) : FrameLayout(context), NowPlayingSurface {

    override val view: View get() = this

    private val backdrop = NpBackdropView(context)
    private val auraView: View = AuraFactory.surface(context)
    private val aura: AuraSurface = auraView as AuraSurface
    private val art = NpArtworkView(context)
    private val status = DotMatrixView(context)
    private val title = text(Typeface.create("sans-serif-medium", Typeface.NORMAL), VoidColors.TEXT, 2)
    private val artist = text(Typeface.create("sans-serif", Typeface.NORMAL), ARTIST_COLOR, 1)
    private val album = text(Typeface.create("sans-serif", Typeface.NORMAL), ALBUM_COLOR, 1)
    private val progress = NpProgressView(context)
    private val buttons = arrayOf(
        NpTransportButton(context, TransportAction.PREVIOUS),
        NpTransportButton(context, TransportAction.PLAY_PAUSE),
        NpTransportButton(context, TransportAction.NEXT),
    )
    private val clock = DotMatrixView(context)
    private val mockLabel = text(Typeface.create("sans-serif-medium", Typeface.NORMAL), MOCK_COLOR, 1)

    private val controls = NpControlsModel()
    private val handler = Handler(Looper.getMainLooper())

    private var playback: PlaybackInfo? = null
    private var palette: AuraPalette = AuraPalettes.FALLBACK
    private var tiny: Bitmap? = null   // owned by the backdrop
    private var auraConfig = AuraConfig(mode = AuraMode.AURA, intensity = 0.55f, fps = 15, profile = AuraProfile.STAGE)
    private var running = false
    private var released = false
    private var clockRegistered = false

    private var shown = 0f              // controls reveal fraction (0 hidden, 1 visible)
    private var shownAnimator: ValueAnimator? = null
    private var textAnimator: ValueAnimator? = null
    private var textPending = false

    // 720p-grid metrics, scaled by [u].
    private var u = 0f
    private var artSize = 0
    private var artLeft = 0
    private var artTop = 0
    private var colLeft = 0
    private var colWidth = 0
    private var controlsShift = 0f

    /** Delay before the controls hide again (tests may shorten it). */
    internal var hideDelayMs = HIDE_MS

    override var onTransport: ((TransportAction) -> Unit)? = null

    override var reducedMotion: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            for (b in buttons) b.animate = !value
            if (value) resetDrift()
            if (running) { applyAura(); restartTicker() }
        }

    /** Motion only while genuinely playing: paused / stopped / nothing playing is a still frame (no Aura frames). */
    private val playing: Boolean get() = playback?.state == PlaybackState.PLAYING

    override val isAnimating: Boolean get() = running && !released && !reducedMotion && playing

    // Test/diagnostic hooks.
    internal val controlsVisible: Boolean get() = controls.visible
    internal val visibleActions: List<TransportAction> get() = buttons.filter { it.visibility == VISIBLE }.map { it.action }
    internal val focusedAction: TransportAction? get() = controls.focus
    internal val isReleased: Boolean get() = released
    internal val auraProfile: AuraProfile get() = auraConfig.profile
    internal val heldArtwork: Int get() = art.heldBitmaps
    internal val ownedBitmaps: Int get() = backdrop.ownedBitmaps
    internal val titleText: CharSequence? get() = title.text.takeIf { title.visibility == VISIBLE }
    internal val artistText: CharSequence? get() = artist.text.takeIf { artist.visibility == VISIBLE }
    internal val albumText: CharSequence? get() = album.text.takeIf { album.visibility == VISIBLE }
    internal val progressMode: NpProgressView.Mode get() = if (progress.visibility == VISIBLE) progress.mode else NpProgressView.Mode.NONE
    internal val progressElapsed: String get() = progress.elapsedText
    internal val progressRemaining: String get() = progress.remainingText
    internal val hasArtwork: Boolean get() = art.bitmap != null
    internal val mockLabelVisible: Boolean get() = mockLabel.visibility == VISIBLE
    internal val auraVisible: Boolean get() = auraView.visibility == VISIBLE
    internal var tickerPending = false; private set
    /** Progress/drift updates ride on Aura frames (no separate ticker). */
    internal val progressOnAuraFrames: Boolean get() = auraFrameSync

    private val auraFrame: () -> Unit = {
        if (running && !released) onTick(SystemClock.elapsedRealtime())
    }

    private val tick = object : Runnable {
        override fun run() {
            tickerPending = false
            if (!running || released) return
            onTick(SystemClock.elapsedRealtime())
            postTick()
        }
    }

    private val hideRunnable = Runnable { if (controls.hide()) applyControls(animate = true) }

    private val clockReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) = updateClock()
    }

    init {
        setBackgroundColor(VoidColors.BACKGROUND)
        clipChildren = false
        backdrop.scaleX = BACKDROP_SCALE
        backdrop.scaleY = BACKDROP_SCALE
        addView(backdrop)
        addView(auraView)
        art.contentDescription = context.getString(R.string.np_cd_artwork_missing)
        addView(art)
        status.dotColor = STATUS_COLOR
        addView(status)
        addView(title); addView(artist); addView(album)
        addView(progress)
        for (b in buttons) {
            b.contentDescription = context.getString(
                when (b.action) {
                    TransportAction.PREVIOUS -> R.string.np_cd_previous
                    TransportAction.PLAY_PAUSE -> R.string.np_cd_play
                    TransportAction.NEXT -> R.string.np_cd_next
                },
            )
            b.visibility = GONE
            b.alpha = 0f
            addView(b)
        }
        clock.dotColor = CLOCK_COLOR
        clock.ghostColor = CLOCK_GHOST
        clock.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        addView(clock)
        mockLabel.text = context.getString(R.string.np_mock_label).uppercase()
        mockLabel.letterSpacing = 0.16f
        mockLabel.visibility = GONE
        addView(mockLabel)
        auraView.visibility = INVISIBLE
        aura.setConfig(auraConfig)
        backdrop.set(palette, null, animate = false)
        bind(null)
        updateClock()
    }

    private fun text(face: Typeface, color: Int, lines: Int) = TextView(context).apply {
        typeface = face
        setTextColor(color)
        includeFontPadding = false
        maxLines = lines
        isSingleLine = lines == 1
        ellipsize = TextUtils.TruncateAt.END
        isFocusable = false
    }

    // ---------------------------------------------------------------- contract

    override fun bind(playback: PlaybackInfo?) {
        if (released) return
        val old = this.playback
        this.playback = playback
        val now = SystemClock.elapsedRealtime()
        val trackChanged = (old == null) != (playback == null) ||
            (old != null && playback != null &&
                !NpMath.sameTrack(old.title, old.artist, old.album, playback.title, playback.artist, playback.album))
        val motion = motionAllowed()

        // Text: cross-fade on a new track; otherwise apply in place (no flashing on play/pause or position).
        if (trackChanged && motion && old != null && isLaidOut) crossFadeText() else if (!textPending) applyText()

        // Artwork: fade on a new track or when art appears/disappears; a new Bitmap instance for the same track swaps.
        val bmp = playback?.artwork?.takeUnless { it.isRecycled }
        val presenceChanged = (bmp == null) != (art.bitmap == null)
        art.setArtwork(bmp, NpArtworkView.monogramFor(playback?.title), dim = playback == null,
            animate = motion && isLaidOut && (trackChanged || presenceChanged))
        art.contentDescription = context.getString(if (bmp != null) R.string.np_cd_artwork else R.string.np_cd_artwork_missing)
        if (trackChanged || presenceChanged) {
            tiny = NpBackdropView.tinyOf(bmp)
            backdrop.set(palette, tiny, animate = motion && isLaidOut)
        }
        // Play/pause changes switch between animated and still (the frozen Aura frame stays visible while paused).
        if (old?.state != playback?.state && running) { applyAura(); restartTicker() }
        // A new track (not the first bind, not playback loss) briefly lifts the stage light.
        if (trackChanged && old != null && playback != null && motion && running) aura.flare()

        // State.
        val playing = playback?.state == PlaybackState.PLAYING
        status.text = when (playback?.state) {
            null -> ""
            PlaybackState.PLAYING -> context.getString(R.string.np_status_playing)
            PlaybackState.PAUSED -> context.getString(R.string.np_status_paused)
            PlaybackState.STOPPED -> context.getString(R.string.np_status_stopped)
            PlaybackState.UNKNOWN -> ""
        }
        status.visibility = if (status.text.isEmpty()) INVISIBLE else VISIBLE
        val pp = buttons[1]
        pp.playing = playing
        pp.contentDescription = context.getString(if (playing) R.string.np_cd_pause else R.string.np_cd_play)
        val restScale = if (playback != null && !playing) PAUSED_SCALE else 1f
        if (art.scaleX != restScale) {
            art.animate().cancel()
            if (motion && isLaidOut) art.animate().scaleX(restScale).scaleY(restScale).setDuration(PAUSE_MS)
                .setInterpolator(EASE).start()
            else { art.scaleX = restScale; art.scaleY = restScale }
        }

        // Controls: only what the session advertises.
        if (controls.setAvailable(playback?.canPrevious == true, playback?.canPlayPause == true, playback?.canNext == true)) {
            for (b in buttons) b.visibility = if (b.action in controls.available) VISIBLE else GONE
            applyFocus()
            requestLayout()
        }

        val oldMode = progressMode
        progress.bind(playback, now)
        progress.visibility = if (progress.mode == NpProgressView.Mode.NONE) GONE else VISIBLE
        if (progressMode != oldMode) requestLayout()

        mockLabel.visibility = if (playback?.isMock == true) VISIBLE else GONE
        if (running) restartTicker()
    }

    override fun setPalette(palette: AuraPalette, animate: Boolean) {
        if (released) return
        val changed = palette != this.palette
        this.palette = palette
        val a = animate && motionAllowed() && isLaidOut
        aura.setPalette(palette, a)
        if (changed) backdrop.set(palette, tiny, a)
        art.placeholderColor = (0x30 shl 24) or (palette.colors[0] and 0xFFFFFF)
    }

    /**
     * Aura appearance for this scene (fps 15–24, intensity 0–1). Always drawn with the STAGE profile (the user's
     * intensity scales the stage maximum). Reduced motion is applied on top.
     */
    fun setAuraConfig(config: AuraConfig) {
        if (released) return
        auraConfig = config.copy(reducedMotion = false, profile = AuraProfile.STAGE)
        aura.setConfig(auraConfig)
    }

    override fun revealControls() {
        if (released) return
        if (controls.reveal()) applyControls(animate = true)
        scheduleHide()
    }

    override fun handleKey(event: KeyEvent): Boolean {
        if (released) return false
        val down = event.action == KeyEvent.ACTION_DOWN
        if (!down && event.action != KeyEvent.ACTION_UP) return false
        return when (controls.onKey(event.keyCode, down, event.repeatCount)) {
            NpControlsModel.Outcome.IGNORED -> false
            NpControlsModel.Outcome.REVEAL -> { applyControls(animate = true); scheduleHide(); true }
            NpControlsModel.Outcome.MOVE -> { applyFocus(); scheduleHide(); true }
            NpControlsModel.Outcome.ACTIVATE -> {
                scheduleHide()
                controls.focus?.let { onTransport?.invoke(it) }
                true
            }
            NpControlsModel.Outcome.CONSUMED -> { if (down) scheduleHide(); true }
        }
    }

    override fun start() {
        if (released || running) return
        running = true
        registerClock()
        updateClock()
        applyAura()
        restartTicker()
    }

    override fun stop() {
        if (!running) return
        running = false
        cancelTick()
        aura.stop()
        unregisterClock()
    }

    override fun release() {
        if (released) return
        stop()
        released = true
        aura.setFrameListener(null)
        handler.removeCallbacksAndMessages(null)
        tickerPending = false
        shownAnimator?.cancel(); shownAnimator = null
        textAnimator?.cancel(); textAnimator = null
        art.animate().cancel()
        aura.release()
        auraView.visibility = INVISIBLE
        art.clear()
        backdrop.clear()
        tiny = null
        playback = null
        progress.bind(null, 0L)
        onTransport = null
    }

    // ---------------------------------------------------------------- internals

    private fun motionAllowed() = !reducedMotion && ValueAnimator.areAnimatorsEnabled()

    private fun applyText() {
        textPending = false
        val p = playback
        if (p == null) {
            setText(title, context.getString(R.string.np_nothing_playing))
            title.setTextColor(VoidColors.TEXT_SECONDARY)
            setText(artist, null); setText(album, null)
        } else {
            title.setTextColor(VoidColors.TEXT)
            setText(title, p.title); setText(artist, p.artist); setText(album, p.album)
        }
    }

    private fun setText(v: TextView, value: String?) {
        val s = value?.trim()?.takeIf { it.isNotEmpty() }
        val vis = if (s == null) GONE else VISIBLE
        if (s != null && v.text.toString() != s) v.text = s
        if (v.visibility != vis) v.visibility = vis
    }

    private fun crossFadeText() {
        textAnimator?.cancel()
        textPending = true
        textAnimator = ValueAnimator.ofFloat(0f, 2f).apply {
            duration = TEXT_FADE_MS
            addUpdateListener {
                val v = it.animatedValue as Float
                if (v >= 1f && textPending) applyText()
                val a = if (v < 1f) 1f - v else v - 1f
                title.alpha = a; artist.alpha = a; album.alpha = a
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (textPending) applyText()
                    title.alpha = 1f; artist.alpha = 1f; album.alpha = 1f
                }
            })
            start()
        }
    }

    private fun scheduleHide() {
        handler.removeCallbacks(hideRunnable)
        handler.postDelayed(hideRunnable, hideDelayMs)
    }

    private fun applyFocus() {
        for (b in buttons) b.setFocusedLook(controls.visible && b.action == controls.focus)
    }

    private fun applyControls(animate: Boolean) {
        applyFocus()
        val target = if (controls.visible && controls.available.isNotEmpty()) 1f else 0f
        shownAnimator?.cancel()
        if (!animate || !motionAllowed()) { setShown(target); return }
        shownAnimator = ValueAnimator.ofFloat(shown, target).apply {
            duration = CONTROLS_MS
            interpolator = EASE
            addUpdateListener { setShown(it.animatedValue as Float) }
            start()
        }
    }

    /** Controls reveal: the info block slides up by one controls row while the buttons fade in. */
    private fun setShown(f: Float) {
        shown = f
        val dy = (1f - f) * controlsShift
        status.translationY = dy; title.translationY = dy; artist.translationY = dy; album.translationY = dy
        progress.translationY = dy
        for (b in buttons) { b.alpha = f; b.translationY = (1f - f) * controlsShift * 0.35f }
    }

    private fun applyAura() {
        if (running && !reducedMotion && !released && playing) {
            aura.setConfig(auraConfig)
            aura.setPalette(palette, false)
            auraView.visibility = VISIBLE
            auraSynced = aura.setFrameListener(auraFrame)
            aura.start()
        } else if (running && !reducedMotion && !released && auraView.visibility == VISIBLE) {
            aura.stop() // paused: keep the last frame as a still glow, no further frames
        } else {
            aura.stop()
            auraView.visibility = INVISIBLE
        }
    }

    private fun restartTicker() {
        cancelTick()
        if (!running || released) return
        onTick(SystemClock.elapsedRealtime())
        postTick()
    }

    /**
     * While the Aura animates, progress and drift ride on its frames (one combined ~15 fps stream); the 4 Hz ticker
     * would otherwise add its own, unaligned frames. Static (paused, reduced motion, off-thread Aura): 1 s ticker.
     */
    private val auraFrameSync: Boolean get() = isAnimating && aura.isRunning && auraSynced

    private var auraSynced = false

    private fun postTick() {
        if (auraFrameSync) return
        handler.postDelayed(tick, if (isAnimating) TICK_MS else TICK_STATIC_MS)
        tickerPending = true
    }

    private fun cancelTick() {
        handler.removeCallbacks(tick)
        tickerPending = false
    }

    private fun onTick(now: Long) {
        progress.update(now)
        if (isAnimating) drift(now)
    }

    /** A few px over tens of seconds, via render-node translation only (no view redraw). */
    private fun drift(now: Long) {
        val t = (now % DRIFT_PERIOD_MS).toDouble() / DRIFT_PERIOD_MS * 2.0 * PI
        backdrop.translationX = (sin(t * 5.0) * DRIFT_BG_X * u).toFloat()
        backdrop.translationY = (sin(t * 4.0 + 1.3) * DRIFT_BG_Y * u).toFloat()
        art.translationX = (sin(t * 7.0 + 0.4) * DRIFT_ART * u).toFloat()
        art.translationY = (sin(t * 6.0 + 2.1) * DRIFT_ART * u).toFloat()
    }

    private fun resetDrift() {
        backdrop.translationX = 0f; backdrop.translationY = 0f
        art.translationX = 0f; art.translationY = 0f
    }

    private fun registerClock() {
        if (clockRegistered) return
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(clockReceiver, f, Context.RECEIVER_NOT_EXPORTED)
        else context.registerReceiver(clockReceiver, f)
        clockRegistered = true
    }

    private fun unregisterClock() {
        if (!clockRegistered) return
        runCatching { context.unregisterReceiver(clockReceiver) }
        clockRegistered = false
    }

    private fun updateClock() {
        val now = Calendar.getInstance()
        clock.text = ClockText.time(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), DateFormat.is24HourFormat(context))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (running) { applyAura(); restartTicker() }
    }

    override fun onDetachedFromWindow() {
        cancelTick()   // the host's start/stop stays authoritative; resumes on re-attach
        super.onDetachedFromWindow()
    }

    // ---------------------------------------------------------------- layout (720p grid × u)

    private fun applyUnit(newU: Float) {
        if (newU == u) return
        u = newU
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, 46f * u)
        title.letterSpacing = -0.012f
        title.setLineSpacing(0f, 1.04f)
        artist.setTextSize(TypedValue.COMPLEX_UNIT_PX, 26f * u)
        album.setTextSize(TypedValue.COMPLEX_UNIT_PX, 20f * u)
        mockLabel.setTextSize(TypedValue.COMPLEX_UNIT_PX, 12f * u)
        status.pitch = 3.2f * u; status.dotSize = 2.3f * u
        clock.pitch = 4.2f * u; clock.dotSize = 3f * u
        progress.unit = u
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        if (w == 0 || h == 0) return
        applyUnit(h / 720f)
        artSize = (ART * u).toInt()
        artLeft = (ART_LEFT * u).toInt()
        artTop = (h - artSize) / 2
        colLeft = artLeft + artSize + (GUTTER * u).toInt()
        colWidth = (w - colLeft - (RIGHT_MARGIN * u).toInt()).coerceAtLeast(0)

        backdrop.measure(exactly(w), exactly(h))
        auraView.measure(exactly(w), exactly(h))
        art.measure(exactly(artSize), exactly(artSize))
        val unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        status.measure(unspecified, unspecified)
        clock.measure(unspecified, unspecified)
        val col = MeasureSpec.makeMeasureSpec(colWidth, MeasureSpec.AT_MOST)
        val colExact = exactly(colWidth)
        title.measure(col, unspecified)
        artist.measure(col, unspecified)
        album.measure(col, unspecified)
        mockLabel.measure(unspecified, unspecified)
        progress.measure(colExact, unspecified)
        for (b in buttons) {
            val s = ((if (b.action == TransportAction.PLAY_PAUSE) PLAY else SKIP) * u).toInt()
            b.measure(exactly(s), exactly(s))
        }
    }

    private fun exactly(px: Int) = MeasureSpec.makeMeasureSpec(px, MeasureSpec.EXACTLY)

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val w = right - left
        val h = bottom - top
        backdrop.layout(0, 0, w, h)
        auraView.layout(0, 0, w, h)
        art.layout(artLeft, artTop, artLeft + artSize, artTop + artSize)
        art.pivotX = artSize / 2f; art.pivotY = artSize / 2f
        backdrop.setFocus(artLeft + artSize / 2f, artTop + artSize / 2f)

        // Bottom-anchored column: controls row ends at the artwork's bottom edge; text grows upwards, so a longer
        // title never moves the progress bar or the buttons.
        val anchor = artTop + artSize
        val hasControls = controls.available.isNotEmpty()
        controlsShift = if (hasControls) (PLAY + GAP_PROGRESS_CONTROLS) * u else 0f
        val playPx = (PLAY * u).toInt()
        var y = anchor
        if (hasControls) {
            val rowCenter = anchor - playPx / 2
            // A leading round button sits slightly left so its glyph, not its faint plate, lines up with the text.
            var x = colLeft - (SKIP_INSET * u).toInt()
            for (b in buttons) {
                if (b.visibility != VISIBLE) continue
                val s = b.measuredWidth
                b.layout(x, rowCenter - s / 2, x + s, rowCenter - s / 2 + s)
                x += s + (BUTTON_GAP * u).toInt()
            }
            y = anchor - playPx - (GAP_PROGRESS_CONTROLS * u).toInt()
        }
        if (progress.visibility == VISIBLE) {
            val ph = progress.measuredHeight
            progress.layout(colLeft, y - ph, colLeft + colWidth, y)
            y -= ph + (GAP_TEXT_PROGRESS * u).toInt()
        }
        if (playback == null) {
            // Nothing playing: centre the single line on the artwork.
            y = artTop + artSize / 2 + title.measuredHeight / 2
        }
        y = place(album, y, 6f)
        y = place(artist, y, 12f)
        y = place(title, y, 22f)
        status.layout(colLeft, y - status.measuredHeight, colLeft + status.measuredWidth, y)

        val margin = (EDGE_MARGIN * u).toInt()
        clock.layout(w - margin - clock.measuredWidth, margin, w - margin, margin + clock.measuredHeight)
        mockLabel.layout(margin, h - margin - mockLabel.measuredHeight, margin + mockLabel.measuredWidth, h - margin)
        setShown(shown)
    }

    /** Lays [v] out with its bottom at [bottom]; returns the next bottom above it (minus [gapAbove] grid px). */
    private fun place(v: View, bottom: Int, gapAbove: Float): Int {
        if (v.visibility == GONE) return bottom
        val t = bottom - v.measuredHeight
        v.layout(colLeft, t, colLeft + v.measuredWidth, bottom)
        return t - (gapAbove * u).toInt()
    }

    companion object {
        const val HIDE_MS = 4_000L
        const val TICK_MS = 250L
        const val TICK_STATIC_MS = 1_000L
        const val TEXT_FADE_MS = 400L
        private const val CONTROLS_MS = 320L
        private const val PAUSE_MS = 450L
        private const val PAUSED_SCALE = 0.94f
        private const val BACKDROP_SCALE = 1.05f
        private const val DRIFT_PERIOD_MS = 600_000L   // harmonics of 10 min → 2–2.5 min cycles
        private const val DRIFT_BG_X = 14f
        private const val DRIFT_BG_Y = 9f
        private const val DRIFT_ART = 3f

        // 720p grid (px).
        private const val ART = 432f
        private const val ART_LEFT = 120f
        private const val GUTTER = 80f
        private const val RIGHT_MARGIN = 104f
        private const val PLAY = 76f
        private const val SKIP = 60f
        private const val SKIP_INSET = 10f
        private const val BUTTON_GAP = 18f
        private const val GAP_PROGRESS_CONTROLS = 34f
        private const val GAP_TEXT_PROGRESS = 34f
        private const val EDGE_MARGIN = 56f

        private const val ARTIST_COLOR = 0xC7FFFFFF.toInt()
        private const val ALBUM_COLOR = 0x80FFFFFF.toInt()
        private const val STATUS_COLOR = 0x8CFFFFFF.toInt()
        private const val CLOCK_COLOR = 0x66FFFFFF
        private const val CLOCK_GHOST = 0x0DFFFFFF
        private const val MOCK_COLOR = 0x99FF3B30.toInt()
        private val EASE = DecelerateInterpolator(1.6f)
    }
}
