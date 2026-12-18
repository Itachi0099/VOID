package app.voidtv.launcher.platform.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState as AndroidPlaybackState
import android.os.Handler
import android.os.Looper
import app.voidtv.launcher.core.media.PaletteExtractor
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackProvider
import app.voidtv.launcher.core.media.PlaybackState
import app.voidtv.launcher.core.media.ProviderStatus
import app.voidtv.launcher.core.media.SPOTIFY_TV
import app.voidtv.launcher.core.media.Transport
import app.voidtv.launcher.core.aura.AuraPalette
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Reads the Spotify TV MediaSession. Needs the owner to enable notification access for [listener] (VoidNotificationListener).
 * Event-driven: no polling, no timers. Call start() from the main thread (onResume) and stop() from onPause.
 * The listener lambda is always invoked on the main thread.
 * Privacy: only the [targetPackage] session is read; nothing is logged or persisted (artwork/palette live in memory
 * until the next track, session loss or stop()).
 *
 * Artwork ownership: the provider retains exactly ONE bitmap (the current track's, at most [MAX_ART_PX] px on the long
 * edge, never upscaled). A bitmap handed out in a PlaybackInfo is shared with the consumer and is NEVER recycled by the
 * provider once published; superseded bitmaps are simply dropped and reclaimed by the GC. Consumers must not recycle it.
 *
 * Access revocation surfaces three ways (see [onStatusChanged]): (1) VoidNotificationListener.onListenerDisconnected, which
 * the system calls when the owner turns access off; (2) a SecurityException from MediaSessionManager; (3) a re-check on
 * every active-session change. In each case status becomes NEEDS_ACCESS, the playback listener gets null, and the
 * status listener fires. Nothing is persisted: start() rebuilds all state from the live session (process death safe).
 */
class MediaSessionPlaybackProvider(
    context: Context,
    private val listener: ComponentName,
    private val targetPackage: String = SPOTIFY_TV,
) : PlaybackProvider {

    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    override var status: ProviderStatus = ProviderStatus.NEEDS_ACCESS
        private set

    private var callback: ((PlaybackInfo?) -> Unit)? = null
    private var msm: MediaSessionManager? = null
    private var sessionsListener: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private var controller: MediaController? = null
    private var controllerCallback: MediaController.Callback? = null
    private var executor: ExecutorService? = null
    private var generation = 0

    /** Fires (main thread) whenever [status] changes while started, e.g. READY -> NEEDS_ACCESS on revocation. */
    override var onStatusChanged: ((ProviderStatus) -> Unit)? = null
    private val accessListener: () -> Unit = { recheckAccess() }

    /** Bytes held by the retained artwork bitmap (0 when none). Test seam for the bounded-memory guarantee. */
    internal val retainedArtworkBytes: Int get() = artBitmap?.allocationByteCount ?: 0

    // Artwork cache keyed by track identity so play/pause changes do not redo the work.
    private var artKey: String? = null
    private var artBitmap: Bitmap? = null
    private var artPalette: AuraPalette? = null

    override fun start(listener: (PlaybackInfo?) -> Unit) {
        stop()
        callback = listener
        NotificationAccessSignal.register(accessListener)
        if (!accessGranted()) { setStatus(ProviderStatus.NEEDS_ACCESS); listener(null); return }
        val m = appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        if (m == null) { setStatus(ProviderStatus.UNSUPPORTED); listener(null); return }
        try {
            val l = MediaSessionManager.OnActiveSessionsChangedListener { list -> attach(list) }
            val sessions = m.getActiveSessions(this.listener)
            m.addOnActiveSessionsChangedListener(l, this.listener, main)
            msm = m; sessionsListener = l
            setStatus(ProviderStatus.READY)
            executor = Executors.newSingleThreadExecutor { r -> Thread(r, "void-art").apply { isDaemon = true } }
            attach(sessions)
        } catch (e: SecurityException) {
            releaseAll(); callback = listener; NotificationAccessSignal.register(accessListener)
            setStatus(ProviderStatus.NEEDS_ACCESS); listener(null)
        }
    }

    override fun stop() {
        NotificationAccessSignal.unregister(accessListener)
        releaseAll()
        callback = null
    }

    private fun setStatus(s: ProviderStatus) {
        if (status == s) return
        status = s
        onStatusChanged?.invoke(s)
    }

    /** Access may have been revoked (listener disconnected / session list changed). Cheap: one binder call. */
    private fun recheckAccess() {
        val cb = callback ?: return
        if (status == ProviderStatus.READY && !accessGranted()) {
            releaseAll(); callback = cb   // keep the callback so a later start() / re-grant path stays simple
            NotificationAccessSignal.register(accessListener)
            setStatus(ProviderStatus.NEEDS_ACCESS)
            cb(null)
        } else if (status == ProviderStatus.NEEDS_ACCESS && accessGranted()) {
            start(cb)   // owner re-granted while the scene is open: resume without a restart
        }
    }

    private fun releaseAll() {
        generation++
        detachController()
        sessionsListener?.let { try { msm?.removeOnActiveSessionsChangedListener(it) } catch (_: SecurityException) {} }
        sessionsListener = null; msm = null
        executor?.shutdownNow(); executor = null
        clearArt()
    }

    /** Drops the retained artwork reference (never recycles: a published PlaybackInfo may still show it). */
    private fun clearArt() { artKey = null; artBitmap = null; artPalette = null }

    private fun detachController() {
        controllerCallback?.let { controller?.unregisterCallback(it) }
        controllerCallback = null; controller = null
    }

    private fun attach(sessions: List<MediaController>?) {
        if (callback == null) return
        if (status == ProviderStatus.READY && !accessGranted()) { recheckAccess(); return }
        val target = sessions?.firstOrNull { it.packageName == targetPackage }
        if (target?.sessionToken == controller?.sessionToken && target != null) { publish(); return }
        detachController()
        if (target == null) { clearArt(); callback?.invoke(null); return }
        val cb = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
            override fun onPlaybackStateChanged(state: AndroidPlaybackState?) = publish()
            override fun onSessionDestroyed() { detachController(); clearArt(); callback?.invoke(null) }
        }
        controller = target; controllerCallback = cb
        target.registerCallback(cb, main)
        publish()
    }

    private fun publish() {
        val cb = callback ?: return
        val c = controller ?: return
        val md: MediaMetadata?
        val ps: AndroidPlaybackState?
        try { md = c.metadata; ps = c.playbackState } catch (_: SecurityException) { recheckAccess(); return }
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
        val album = md?.getString(MediaMetadata.METADATA_KEY_ALBUM)
        val art = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val artUri = if (art != null) null else listOf(
            MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI,
        ).firstNotNullOfOrNull { k -> md?.getString(k)?.takeIf { it.isNotBlank() } }
        val key = "$title\u0000$artist\u0000$album\u0000${art?.let(::artFingerprint) ?: 0}\u0000$artUri"
        if (key != artKey) {
            artKey = key; artBitmap = null; artPalette = null
            val scheme = artUri?.let { Uri.parse(it).scheme?.lowercase() }
            when {
                art != null -> { MediaDiagnostics.record(md, "image ${art.width}×${art.height}"); processArt(key) { art } }
                artUri != null && scheme in LOCAL_SCHEMES -> {
                    MediaDiagnostics.record(md, "link: $scheme")
                    processArt(key) { loadLocal(Uri.parse(artUri)) }
                }
                artUri != null -> { MediaDiagnostics.record(md, "link: $scheme (not loaded)"); MediaDiagnostics.colours = MediaDiagnostics.Colours.NO_ART }
                else -> { MediaDiagnostics.record(md, "none"); MediaDiagnostics.colours = MediaDiagnostics.Colours.NO_ART }
            }
        }
        val dur = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        cb(
            PlaybackInfo(
                state = mapState(ps?.state), sourcePackage = c.packageName,
                title = title, artist = artist, album = album, artwork = artBitmap, palette = artPalette,
                positionMs = ps?.position ?: -1, positionUpdatedAtMs = ps?.lastPositionUpdateTime ?: 0,
                speed = ps?.playbackSpeed ?: 1f, durationMs = if (dur > 0) dur else -1,
                canPlayPause = has(ps, AndroidPlaybackState.ACTION_PLAY_PAUSE) ||
                    (has(ps, AndroidPlaybackState.ACTION_PLAY) && has(ps, AndroidPlaybackState.ACTION_PAUSE)),
                canPrevious = has(ps, AndroidPlaybackState.ACTION_SKIP_TO_PREVIOUS),
                canNext = has(ps, AndroidPlaybackState.ACTION_SKIP_TO_NEXT),
                canSeek = has(ps, AndroidPlaybackState.ACTION_SEEK_TO),
            )
        )
    }

    /** Decodes a local (content / android.resource / file) artwork link, downsampled to at least [MAX_ART_PX] px. Worker thread. */
    private fun loadLocal(uri: Uri): Bitmap? {
        val cr = appContext.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_ART_PX) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    private fun processArt(key: String, source: () -> Bitmap?) {
        val ex = executor ?: return
        val gen = generation
        MediaDiagnostics.colours = MediaDiagnostics.Colours.WAITING
        try {
            ex.execute {
                var src: Bitmap? = null
                var small: Bitmap? = null
                var tiny: Bitmap? = null
                try {
                    src = source() ?: run { MediaDiagnostics.colours = MediaDiagnostics.Colours.FAILED; return@execute }
                    val scale = MAX_ART_PX.toFloat() / maxOf(src.width, src.height, 1)
                    small = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt().coerceAtLeast(1), (src.height * scale).toInt().coerceAtLeast(1), true) else src.copy(Bitmap.Config.ARGB_8888, false)
                    tiny = Bitmap.createScaledBitmap(small!!, 24, 24, true)
                    val px = IntArray(24 * 24)
                    tiny.getPixels(px, 0, 24, 0, 0, 24, 24)
                    val palette = PaletteExtractor.extract(px)
                    MediaDiagnostics.colours =
                        if (palette === PaletteExtractor.FALLBACK) MediaDiagnostics.Colours.GREY_ART else MediaDiagnostics.Colours.ALBUM
                    val result = small
                    val original = src
                    main.post {
                        if (gen == generation && key == artKey && callback != null) {
                            artBitmap = result; artPalette = palette; publish()
                        } else if (result !== original) result?.recycle()
                    }
                    // Ownership of `small` passed to the main thread; never recycle it (or a session-owned src) here.
                    if (tiny !== result && tiny !== src) tiny.recycle()
                    tiny = null; small = null
                } catch (_: Throwable) {
                    // Artwork is optional; the track still shows without it.
                    MediaDiagnostics.colours = MediaDiagnostics.Colours.FAILED
                } finally {
                    if (tiny != null && tiny !== small && tiny !== src) tiny.recycle()
                    if (small != null && small !== src) small.recycle()
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {}
    }

    private fun mapState(s: Int?): PlaybackState = when (s) {
        AndroidPlaybackState.STATE_PLAYING, AndroidPlaybackState.STATE_BUFFERING,
        AndroidPlaybackState.STATE_FAST_FORWARDING, AndroidPlaybackState.STATE_REWINDING -> PlaybackState.PLAYING
        AndroidPlaybackState.STATE_PAUSED -> PlaybackState.PAUSED
        AndroidPlaybackState.STATE_STOPPED, AndroidPlaybackState.STATE_NONE -> PlaybackState.STOPPED
        else -> PlaybackState.UNKNOWN
    }

    private fun accessGranted(): Boolean = NotificationAccess.granted(appContext, listener)

    /**
     * Identity of artwork content. MediaController.getMetadata() unparcels a NEW Bitmap on every call, so generationId
     * changes on each playback update; size plus a 16-point pixel sample is stable for the same image.
     */
    private fun artFingerprint(b: Bitmap): Long = try {
        var h = 31L * b.width + b.height
        for (i in 1..4) for (j in 1..4) h = h * 31 + b.getPixel(b.width * i / 5, b.height * j / 5)
        h
    } catch (_: IllegalStateException) { (b.width.toLong() shl 32) or b.height.toLong() }

    companion object {
        /** Long-edge cap for retained artwork. Spotify TV supplies 300x300, which therefore passes through unscaled. */
        const val MAX_ART_PX = 320
        private val LOCAL_SCHEMES = setOf("content", "android.resource", "file")
    }

    private fun has(ps: AndroidPlaybackState?, action: Long) = ps != null && (ps.actions and action) != 0L

    /** Transport for the attached Spotify session, or null. Main thread only. Sends only what the caller asks. */
    override fun transport(): Transport? {
        val c = controller ?: return null
        return object : Transport {
            override fun playPause() {
                val playing = c.playbackState?.state == AndroidPlaybackState.STATE_PLAYING
                if (playing) c.transportControls.pause() else c.transportControls.play()
            }
            override fun previous() = c.transportControls.skipToPrevious()
            override fun next() = c.transportControls.skipToNext()
        }
    }
}
