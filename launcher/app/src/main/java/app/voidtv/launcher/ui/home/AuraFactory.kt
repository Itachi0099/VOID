package app.voidtv.launcher.ui.home

import android.content.ComponentName
import android.content.Context
import android.view.View
import app.voidtv.launcher.BuildConfig
import app.voidtv.launcher.R
import app.voidtv.launcher.core.aura.AuraPalette
import app.voidtv.launcher.core.aura.AuraPalettes
import app.voidtv.launcher.core.media.PlaybackProvider
import app.voidtv.launcher.platform.media.PlaybackHub
import app.voidtv.launcher.platform.media.VoidNotificationListener
import app.voidtv.launcher.ui.aura.AuraSurfaceView
import app.voidtv.launcher.ui.aura.AuraView
import java.io.File

/**
 * The single place where the home screen meets the worker-built components (renderer, palettes, provider).
 */
/** Debug/testing launch extra selecting the Aura renderer: `canvas` | `surface` | `surface-half`. */
const val EXTRA_AURA_RENDERER = "void.aura.renderer"

internal object AuraFactory {
    /** Aura renderer A/B (experimental). CANVAS is the shipped default. */
    enum class Renderer(val key: String) {
        CANVAS("canvas"), SURFACE("surface"), SURFACE_HALF("surface-half");

        companion object {
            fun parse(key: String?): Renderer? = entries.firstOrNull { it.key == key?.trim()?.lowercase() }
        }
    }

    /**
     * Process-wide renderer override (null = default). Set by the host, e.g. from the debug launch extra
     * [EXTRA_AURA_RENDERER], before the surface is created. Takes effect on the next [surface] call.
     */
    @Volatile var renderer: Renderer? = null

    /** Debug builds only: `run-as app.voidtv.launcher sh -c 'echo surface > files/aura_renderer'`, then force-stop. */
    private const val DEBUG_RENDERER_FILE = "aura_renderer"

    private var debugFileRenderer: Renderer? = null
    private var debugFileRead = false

    /** The renderer [surface] will create: [renderer] if set, else (debug only) the file flag, else CANVAS. */
    fun selectedRenderer(context: Context): Renderer {
        renderer?.let { return it }
        if (!BuildConfig.DEBUG) return Renderer.CANVAS
        if (!debugFileRead) {
            debugFileRead = true   // read once per process (tiny file, debug only)
            debugFileRenderer = runCatching {
                Renderer.parse(File(context.filesDir, DEBUG_RENDERER_FILE).takeIf { it.isFile }?.readText())
            }.getOrNull()
        }
        return debugFileRenderer ?: Renderer.CANVAS
    }

    fun surface(context: Context): View {
        val v = when (selectedRenderer(context)) {
            Renderer.CANVAS -> AuraView(context)
            Renderer.SURFACE -> AuraSurfaceView(context, halfResolution = false, backgroundColor = windowBackground(context))
            Renderer.SURFACE_HALF -> AuraSurfaceView(context, halfResolution = true, backgroundColor = windowBackground(context))
        }
        return v.apply {
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
    }

    /** The surface sits behind a hole in the window, so it repaints the window background itself. */
    private fun windowBackground(context: Context): Int = context.getColor(R.color.void_bg)

    /**
     * Genuine Spotify data only. The standard edition has no provider (music mode stays off); the music edition declares
     * the notification listener and delivers data only after the owner grants access on the TV.
     */
    fun provider(context: Context): PlaybackProvider? = PlaybackHub.subscriber(context)

    val sampleNames: List<String> = AuraPalettes.ALL.map { it.name }

    fun hasSample(name: String) = name in sampleNames

    fun defaultSample(preferred: String) = if (hasSample(preferred)) preferred else sampleNames.first()

    fun sample(name: String): AuraPalette = AuraPalettes.byName(name) ?: AuraPalettes.FALLBACK

    fun fallback(): AuraPalette = AuraPalettes.FALLBACK
}
