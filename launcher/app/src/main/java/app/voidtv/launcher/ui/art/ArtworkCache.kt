package app.voidtv.launcher.ui.art

import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import app.voidtv.launcher.core.AppEntry
import app.voidtv.launcher.core.ArtKey
import app.voidtv.launcher.core.ArtOverrides
import app.voidtv.launcher.core.ArtSource
import app.voidtv.launcher.core.OpticalSize
import app.voidtv.launcher.core.ArtworkStyle
import app.voidtv.launcher.core.MonoMask
import java.nio.ByteBuffer
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Rendered artwork for a tile. [mask] is ALPHA_8 and is tinted at draw time; [full] is the original art. */
sealed class Art {
    class Mask(val bitmap: Bitmap) : Art()
    class Full(val bitmap: Bitmap) : Art()
    data object None : Art()
}

/**
 * Loads app banners/icons off the main thread, downsampled to the exact tile size, and keeps them in
 * a byte-bounded LRU. Monochrome masks are ALPHA_8 (1 byte/pixel). Nothing is fetched from the network.
 */
class ArtworkCache(context: Context, lowRam: Boolean) {

    private val pm: PackageManager = context.applicationContext.packageManager
    private val main = Handler(Looper.getMainLooper())
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "void-artwork").apply { priority = Thread.NORM_PRIORITY - 2; isDaemon = true }
    }
    private val maxBytes = if (lowRam) 3 * 1024 * 1024 else 8 * 1024 * 1024
    private val cache = object : LruCache<String, Art>(maxBytes) {
        override fun sizeOf(key: String, value: Art): Int = when (value) {
            is Art.Mask -> value.bitmap.allocationByteCount
            is Art.Full -> value.bitmap.allocationByteCount
            Art.None -> 64
        }
    }
    private val inFlight = HashMap<String, MutableList<(Art) -> Unit>>()

    /**
     * Rendered art persisted across process deaths (the TV reclaims VOID's process during playback, measured),
     * so a cold start decodes small files instead of re-rendering every banner/mask. Keyed by the package's
     * lastUpdateTime, so updates invalidate automatically; removed packages are deleted via [invalidate].
     */
    private val cacheRoot = context.applicationContext.cacheDir
    private val disk = ArtDiskCache(java.io.File(cacheRoot, ArtKey.dirName))

    init {
        // Rendering changed between versions: drop caches written by any other RENDER_VERSION (incl. v0.5.1 "art-v1").
        executor.execute {
            ArtKey.staleDirs(cacheRoot.list()?.toList().orEmpty()).forEach { java.io.File(cacheRoot, it).deleteRecursively() }
        }
    }

    fun key(entry: AppEntry, style: ArtworkStyle, w: Int, h: Int) =
        ArtKey.of(entry.packageName, entry.activityName, style, w, h)

    fun peek(key: String): Art? = cache.get(key)

    /** Main thread only. [onReady] runs on the main thread; callers check their view still wants [key]. */
    fun load(entry: AppEntry, style: ArtworkStyle, w: Int, h: Int, onReady: (Art) -> Unit) {
        val key = key(entry, style, w, h)
        cache.get(key)?.let { onReady(it); return }
        inFlight[key]?.let { it.add(onReady); return }
        inFlight[key] = mutableListOf(onReady)
        executor.execute {
            val art = try { loadOrRender(key, entry, style, w, h) } catch (t: Throwable) { Art.None }
            main.post {
                cache.put(key, art)
                inFlight.remove(key)?.forEach { it(art) }
            }
        }
    }

    /** Drop cached art for a package (it was updated or removed). */
    fun invalidate(packageName: String) {
        cache.snapshot().keys.filter { it.startsWith("$packageName/") }.forEach { cache.remove(it) }
        executor.execute { disk.deletePackage(packageName) }
    }

    fun onTrimMemory(level: Int) {
        // API 34+ delivers only UI_HIDDEN and BACKGROUND. Artwork is cheap to re-render (a few ms per tile),
        // so a backgrounded VOID gives all of it back; a merely hidden VOID keeps the dock's share.
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> cache.evictAll()
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> cache.trimToSize(maxBytes / 4)
        }
    }

    fun sizeBytes(): Int = cache.size()

    // ---------------------------------------------------------------- rendering (worker thread)

    private fun loadOrRender(key: String, entry: AppEntry, style: ArtworkStyle, w: Int, h: Int): Art {
        val stamp = try { pm.getPackageInfo(entry.packageName, 0).lastUpdateTime } catch (e: PackageManager.NameNotFoundException) { return Art.None }
        val t0 = android.os.SystemClock.elapsedRealtimeNanos()
        disk.read(entry.packageName, key, stamp)?.let {
            if (app.voidtv.launcher.BuildConfig.DEBUG) android.util.Log.d("VOID.Art", "disk ${entry.packageName} ${(android.os.SystemClock.elapsedRealtimeNanos() - t0) / 1000} us")
            return it
        }
        val art = render(entry, style, w, h)
        if (app.voidtv.launcher.BuildConfig.DEBUG) android.util.Log.d("VOID.Art", "render ${entry.packageName} ${(android.os.SystemClock.elapsedRealtimeNanos() - t0) / 1000} us")
        disk.write(entry.packageName, key, stamp, art)
        return art
    }

    private fun render(entry: AppEntry, requested: ArtworkStyle, w: Int, h: Int): Art {
        val style = ArtKey.renderStyle(requested)
        val info = pm.getActivityInfo(ComponentName(entry.packageName, entry.activityName), 0)
        if (style == ArtworkStyle.ORIGINAL) {
            info.loadBanner(pm)?.let { return renderDrawable(it, style, w, h, fillOriginal = true) }
            val side = (minOf(w, h) * 0.78f).toInt()
            return renderDrawable(info.loadIcon(pm), style, side, side, fillOriginal = false)
        }
        // Monochrome: prefer the app's standalone symbol (themed icon → adaptive foreground → legacy icon);
        // fall back to the banner wordmark, then to a monogram (Art.None). Per-package overrides may change the order.
        val o = ArtOverrides.of(entry.packageName)
        fun symbol(): Art? {
            if (o.source == ArtSource.BANNER) return null
            val icon = info.loadIcon(pm)
            val d: Drawable = if (icon is AdaptiveIconDrawable) {
                (if (Build.VERSION.SDK_INT >= 33) icon.monochrome else null) ?: icon.foreground ?: icon
            } else icon
            val src = (h * 2).coerceAtMost(256)
            return (renderDrawable(d, style, src, src, fillOriginal = false, facets = o.facets) as? Art.Mask)?.let { fit(it.bitmap, w, h, o.scale) }
        }
        fun banner(): Art? {
            if (o.source == ArtSource.ICON) return null
            val b = info.loadBanner(pm) ?: return null
            return (renderDrawable(b, style, w * 2, h * 2, fillOriginal = false, facets = o.facets) as? Art.Mask)?.let { fit(it.bitmap, w, h, o.scale) }
        }
        return (if (o.source == ArtSource.BANNER) banner() ?: symbol() else symbol() ?: banner()) ?: Art.None
    }

    /**
     * Crops a mask to its visible bounds and scales it to a consistent *optical* size: equal visual area for every
     * logo (square symbols and wide wordmarks alike), aspect ratio preserved, clamped to the box.
     */
    private fun fit(mask: Bitmap, w: Int, h: Int, extra: Float = 1f): Art {
        val mw = mask.width; val mh = mask.height
        val buf = ByteArray(mask.rowBytes * mh)
        mask.copyPixelsToBuffer(ByteBuffer.wrap(buf))
        var l = mw; var t = mh; var r = -1; var btm = -1
        var ink = 0L
        for (y in 0 until mh) for (x in 0 until mw) {
            val v = buf[y * mask.rowBytes + x].toInt() and 0xFF
            ink += v
            if (v > 24) {
                if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > btm) btm = y
            }
        }
        if (r < 0) { mask.recycle(); return Art.None }
        val bw = (r - l + 1).toFloat(); val bh = (btm - t + 1).toFloat()
        val coverage = ink / (255f * bw * bh)
        val k = OpticalSize.scale(bw, bh, coverage, w, h, extra)
        val dw = bw * k; val dh = bh * k
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        val left = (w - dw) / 2f; val top = (h - dh) / 2f
        Canvas(out).drawBitmap(mask, Rect(l, t, r + 1, btm + 1), RectF(left, top, left + dw, top + dh), FIT_PAINT)
        mask.recycle()
        return Art.Mask(out)
    }

    private fun renderDrawable(d: Drawable, style: ArtworkStyle, w: Int, h: Int, fillOriginal: Boolean, facets: Boolean = false): Art {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val iw = d.intrinsicWidth.takeIf { it > 0 } ?: w
        val ih = d.intrinsicHeight.takeIf { it > 0 } ?: h
        // Fit for logos (keep everything visible); crop-fill for original banners so tiles look uniform.
        val scale = if (style == ArtworkStyle.ORIGINAL && fillOriginal) maxOf(w / iw.toFloat(), h / ih.toFloat())
        else minOf(w / iw.toFloat(), h / ih.toFloat())
        val dw = (iw * scale).toInt(); val dh = (ih * scale).toInt()
        val left = (w - dw) / 2; val top = (h - dh) / 2
        d.setBounds(left, top, left + dw, top + dh)
        d.draw(canvas)
        if (style == ArtworkStyle.ORIGINAL) return Art.Full(bmp)

        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        bmp.recycle()
        val mask = MonoMask.compute(px, w, h, facets) ?: return Art.None
        val alpha = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        val stride = alpha.rowBytes
        val bytes = if (stride == w) mask else ByteArray(stride * h).also { padded ->
            for (row in 0 until h) System.arraycopy(mask, row * w, padded, row * stride, w)
        }
        alpha.copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
        return Art.Mask(alpha)
    }

    private companion object {
        val FIT_PAINT = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    }
}
