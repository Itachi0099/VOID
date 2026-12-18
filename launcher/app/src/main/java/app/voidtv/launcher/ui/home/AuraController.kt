package app.voidtv.launcher.ui.home

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import app.voidtv.launcher.R
import app.voidtv.launcher.core.AURA_PALETTE_ALBUM
import app.voidtv.launcher.core.VoidSettings
import app.voidtv.launcher.core.aura.AuraConfig
import app.voidtv.launcher.core.aura.AuraPalette
import app.voidtv.launcher.core.aura.AuraPolicy
import app.voidtv.launcher.core.aura.AuraSurface
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.PlaybackProvider

/** Intent extra: show a labelled Aura preview with the named sample palette (empty = the preferred one). */
const val EXTRA_AURA_PREVIEW = "void.aura.preview"

/**
 * Owns Aura on the home screen. Nothing exists while Aura is off and no preview is showing: no view, no provider,
 * no callbacks. The renderer is created on first need and released when Aura is switched off or memory is trimmed.
 */
class AuraController(private val root: ViewGroup, private val previewLabel: TextView) {

    private val context: Context get() = root.context
    private var surface: AuraSurface? = null
    private var provider: PlaybackProvider? = null
    private var settings = VoidSettings()
    private var resumed = false
    private var playback: PlaybackInfo? = null

    /** Sample palette name while a manual preview is showing, else null. */
    var previewName: String? = null
        private set

    val isPreviewing: Boolean get() = previewName != null

    /**
     * True while an opaque full-screen layer (the app drawer) covers the home screen. Aura then stops and is hidden:
     * every Aura frame would otherwise make the window redraw the whole covered scene for nothing. Nothing is released
     * (shaders, provider), so uncovering resumes at once.
     */
    var covered = false
        private set

    fun setCovered(value: Boolean) {
        if (covered == value) return
        covered = value
        update(animatePalette = false)
    }

    fun apply(s: VoidSettings, globalReducedMotion: Boolean) {
        settings = s.copy(auraReducedMotion = s.auraReducedMotion || globalReducedMotion)
        if (!s.aura) {
            provider?.stop(); provider = null; playback = null
        }
        surface?.setConfig(config())
        update(animatePalette = false)
    }

    fun onResume() {
        resumed = true
        if (settings.aura) {
            if (provider == null) provider = AuraFactory.provider(context)
            provider?.start { p -> playback = p; update(animatePalette = true) }
        }
        update(animatePalette = false)
    }

    fun onPause() {
        resumed = false
        provider?.stop()
        update(animatePalette = false)
    }

    fun startPreview(name: String?) {
        previewName = name?.takeIf { AuraFactory.hasSample(it) } ?: AuraFactory.defaultSample(settings.auraPalette)
        update(animatePalette = false)
    }

    /** BACK during a preview ends it. */
    fun endPreview(): Boolean {
        if (previewName == null) return false
        previewName = null
        update(animatePalette = false)
        return true
    }

    /** Memory pressure or leaving: drop shaders/views; recreated on next need. */
    fun trim() {
        if (resumed && decision() != AuraPolicy.Decision.OFF) return
        releaseSurface()
    }

    private fun decision() = AuraPolicy.decide(resumed, settings.aura, previewName != null, playback)

    private fun config() = AuraConfig(
        mode = settings.auraMode,
        intensity = settings.auraIntensity / 100f,
        speed = settings.auraSpeed / 100f,
        fps = settings.auraFps,
        reducedMotion = settings.auraReducedMotion,
    )

    private fun palette(d: AuraPolicy.Decision): AuraPalette = when {
        d == AuraPolicy.Decision.PREVIEW -> AuraFactory.sample(previewName!!)
        settings.auraPalette == AURA_PALETTE_ALBUM -> playback?.palette ?: AuraFactory.fallback()
        else -> AuraFactory.sample(settings.auraPalette)
    }

    private fun update(animatePalette: Boolean) {
        val d = decision()
        previewLabel.visibility = if (d == AuraPolicy.Decision.PREVIEW) View.VISIBLE else View.GONE
        if (d == AuraPolicy.Decision.OFF) {
            // stop() freezes the last frame: hide it as well.
            surface?.let { it.stop(); (it as View).visibility = View.INVISIBLE }
            if (!settings.aura && previewName == null) releaseSurface()
            return
        }
        if (covered) {
            surface?.let { it.stop(); (it as View).visibility = View.INVISIBLE }
            return
        }
        val s = surface ?: createSurface() ?: return
        s.setConfig(config())
        s.setPalette(palette(d), animatePalette)
        (s as View).visibility = View.VISIBLE
        if (!s.isRunning) s.start()
    }

    private fun createSurface(): AuraSurface? {
        val v = AuraFactory.surface(context) ?: return null
        // Behind everything else, full screen; the renderer draws only in the edge band.
        root.addView(v, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        surface = v as AuraSurface
        return surface
    }

    private fun releaseSurface() {
        val s = surface ?: return
        s.stop(); s.release()
        root.removeView(s as View)
        surface = null
    }

    companion object {
        fun previewLabel(context: Context): TextView = TextView(context, null, 0, R.style.Void_Text_Secondary).apply {
            setText(R.string.aura_preview_label)
            textSize = 16f
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL,
            ).apply { topMargin = context.resources.getDimensionPixelSize(R.dimen.safe_top) }
        }
    }
}
