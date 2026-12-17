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
import app.voidtv.launcher.core.ArtworkStyle
import app.voidtv.launcher.core.MonoMask
import java.nio.ByteBuffer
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

    fun key(entry: AppEntry, style: ArtworkStyle, w: Int, h: Int) =
        "${entry.packageName}/${entry.activityName}|$style|${w}x$h"

    fun peek(key: String): Art? = cache.get(key)

    /** Main thread only. [onReady] runs on the main thread; callers check their view still wants [key]. */
    fun load(entry: AppEntry, style: ArtworkStyle, w: Int, h: Int, onReady: (Art) -> Unit) {
        val key = key(entry, style, w, h)
        cache.get(key)?.let { onReady(it); return }
        inFlight[key]?.let { it.add(onReady); return }
        inFlight[key] = mutableListOf(onReady)
        executor.execute {
            val art = try { render(entry, style, w, h) } catch (t: Throwable) { Art.None }
            main.post {
                cache.put(key, art)
                inFlight.remove(key)?.forEach { it(art) }
            }
        }
    }

    /** Drop cached art for a package (it was updated or removed). */
    fun invalidate(packageName: String) {
        cache.snapshot().keys.filter { it.startsWith("$packageName/") }.forEach { cache.remove(it) }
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

    private fun render(entry: AppEntry, style: ArtworkStyle, w: Int, h: Int): Art {
        val info = pm.getActivityInfo(ComponentName(entry.packageName, entry.activityName), 0)
        val banner: Drawable? = info.loadBanner(pm)
        return if (banner != null) {
            renderDrawable(banner, style, w, h, fillOriginal = true)
        } else {
            var icon: Drawable = info.loadIcon(pm)
            // For a monochrome glyph the adaptive foreground layer is the logo; its background is decoration.
            if (style == ArtworkStyle.MONOCHROME && icon is AdaptiveIconDrawable && icon.foreground != null) {
                icon = icon.foreground
            }
            val side = (minOf(w, h) * 0.78f).toInt()
            renderDrawable(icon, style, side, side, fillOriginal = false)
        }
    }

    private fun renderDrawable(d: Drawable, style: ArtworkStyle, w: Int, h: Int, fillOriginal: Boolean): Art {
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
        val mask = MonoMask.compute(px, w, h) ?: return Art.None
        val alpha = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        val stride = alpha.rowBytes
        val bytes = if (stride == w) mask else ByteArray(stride * h).also { padded ->
            for (row in 0 until h) System.arraycopy(mask, row * w, padded, row * stride, w)
        }
        alpha.copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
        return Art.Mask(alpha)
    }
}
