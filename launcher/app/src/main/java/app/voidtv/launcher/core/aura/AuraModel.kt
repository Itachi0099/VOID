package app.voidtv.launcher.core.aura

/**
 * Shared Aura contract (v0.7.0). Owned by the lead: workers implement against it and must not change it
 * without the lead. Pure Kotlin, unit-testable on the JVM.
 */
enum class AuraMode { AURA, WAVE, MINIMAL }

/**
 * Where the Aura is shown. HOME is VOID Home's restrained edge light (the default; unchanged since v0.7.0). STAGE is
 * the brighter, livelier profile used only by the full-screen Now Playing scene: higher alpha cap, deeper band,
 * richer colours derived from the same palette, a slow breathing pulse, drifting colour glows and a one-off flare on
 * track change. Same per-frame budget: a few paths and ovals, no extra layers, no allocation.
 */
enum class AuraProfile { HOME, STAGE }

/** 2–4 opaque ARGB colours, strongest first. */
class AuraPalette(val colors: IntArray, val name: String = "") {
    init { require(colors.size in 2..4) { "2–4 colours" } }
    override fun equals(other: Any?) = other is AuraPalette && other.colors.contentEquals(colors)
    override fun hashCode() = colors.contentHashCode()
    override fun toString() = "AuraPalette($name)"
}

/**
 * @param intensity 0..1 overall brightness/opacity scale (1 = the renderer's maximum, which is itself restrained).
 * @param speed 0.5..2 animation speed multiplier.
 * @param fps 15..24 target frame rate for ambient animation.
 * @param reducedMotion true → draw one static frame, never animate.
 * @param profile HOME (default) or STAGE (Now Playing only); [intensity] scales the profile's own maximum.
 */
data class AuraConfig(
    val mode: AuraMode = AuraMode.AURA,
    val intensity: Float = 0.6f,
    val speed: Float = 1f,
    val fps: Int = 20,
    val reducedMotion: Boolean = false,
    val profile: AuraProfile = AuraProfile.HOME,
) {
    init {
        require(intensity in 0f..1f); require(speed in 0.5f..2f); require(fps in 15..24)
    }
}

/**
 * Implemented by the renderer View (ui/aura). Lifecycle: the host calls [start] only while VOID is resumed and Aura
 * should animate, [stop] otherwise. Between [stop] and [start] the surface draws nothing per-frame (no invalidation).
 * [release] frees cached shaders/bitmaps (called from onTrimMemory / when Aura is turned off).
 */
interface AuraSurface {
    fun setConfig(config: AuraConfig)
    /** Cross-fades to [palette] (~600 ms) unless [animate] is false or reduced motion is on. */
    fun setPalette(palette: AuraPalette, animate: Boolean = true)
    fun start()
    fun stop()
    fun release()
    /** One-off brightness flare that decays over ~1.5 s (STAGE only; ignored otherwise, when stopped or static). */
    fun flare() {}
    /**
     * Optional hook run on the UI thread just before each animated frame is drawn, so other views can update in the
     * same frame instead of scheduling their own. Returns false if this surface cannot (e.g. it renders off-thread).
     */
    fun setFrameListener(listener: (() -> Unit)?): Boolean = false
    val isRunning: Boolean
}
