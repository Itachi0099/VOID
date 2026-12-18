package app.voidtv.launcher.core

import kotlin.math.pow
import kotlin.math.sqrt

/** Identity of a rendered piece of tile art, in memory and on disk. Pure, so it is unit-tested. */
object ArtKey {
    /**
     * Bump whenever rendering output changes (mask rules, optical sizing, overrides). Cached art from another
     * version is never read: keys differ and the old cache directory is deleted.
     * 1: v0.5.1. 2: v0.6.0 optical sizing, coverage weighting, per-package overrides.
     */
    const val RENDER_VERSION = 2

    const val DIR_PREFIX = "art-"
    val dirName: String get() = "${DIR_PREFIX}r$RENDER_VERSION"

    /** QUIET draws the ORIGINAL art with a filter, so both share one rendering. */
    fun renderStyle(style: ArtworkStyle): ArtworkStyle =
        if (style == ArtworkStyle.MONOCHROME) ArtworkStyle.MONOCHROME else ArtworkStyle.ORIGINAL

    fun of(packageName: String, activityName: String, style: ArtworkStyle, w: Int, h: Int): String =
        "$packageName/$activityName|${renderStyle(style)}|${w}x$h|r$RENDER_VERSION"

    /** Cache directories left by other render versions (including v0.5.1's "art-v1"). */
    fun staleDirs(names: List<String>): List<String> = names.filter { it.startsWith(DIR_PREFIX) && it != dirName }
}

enum class ArtSource { AUTO, BANNER, ICON }

/**
 * Per-package rendering adjustments for artwork the generic pipeline gets wrong. No bundled logos:
 * only which of the app's own images to use and how to size or separate it.
 */
data class ArtOverride(
    val source: ArtSource = ArtSource.AUTO,
    /** Extra optical scale on top of [OpticalSize]. */
    val scale: Float = 1f,
    /** Separate differently coloured facets with thin gaps instead of merging them into one solid shape. */
    val facets: Boolean = false,
)

object ArtOverrides {
    private val table = mapOf(
        // Multicolour triangle: as a plain alpha mask it becomes a solid white triangle.
        "com.android.vending" to ArtOverride(facets = true),
    )

    fun of(packageName: String): ArtOverride = table[packageName] ?: NONE

    val NONE = ArtOverride()
}

/**
 * Optical sizing for monochrome symbols. Equal *visual* size for square symbols and wide wordmarks:
 * scale by the ink bounding box's area, then weight by ink coverage so light, open marks (a star, a two-line
 * wordmark) grow and heavy solid shapes (a filled disc) do not dominate. Clamped to the art box.
 */
object OpticalSize {
    const val OPTICAL = 0.62f      // sqrt(bbox area) as a fraction of box height
    const val MAX_HEIGHT = 0.70f   // of box height
    const val MAX_WIDTH = 0.86f    // of box width
    const val TARGET_COVERAGE = 0.50f
    const val WEIGHT_EXPONENT = 0.25f
    const val MIN_WEIGHT = 0.90f
    const val MAX_WEIGHT = 1.15f

    fun weight(coverage: Float): Float {
        if (coverage <= 0f) return MAX_WEIGHT
        return (TARGET_COVERAGE / coverage).pow(WEIGHT_EXPONENT).coerceIn(MIN_WEIGHT, MAX_WEIGHT)
    }

    /** Scale factor from the ink bounding box ([bw]×[bh] px, [coverage] 0..1 inside it) to a [boxW]×[boxH] box. */
    fun scale(bw: Float, bh: Float, coverage: Float, boxW: Int, boxH: Int, extra: Float = 1f): Float {
        val k = OPTICAL * boxH / sqrt(bw * bh) * weight(coverage) * extra
        return minOf(k, boxW * MAX_WIDTH / bw, boxH * MAX_HEIGHT / bh)
    }
}

/** Cinema mode key policy. Only navigation keys wake the interface; every other key passes through untouched. */
object CinemaPolicy {
    // android.view.KeyEvent codes (constants, so this stays plain Kotlin).
    private val WAKE = intArrayOf(
        19, 20, 21, 22, 23, // DPAD_UP, DOWN, LEFT, RIGHT, CENTER
        66, 160,            // ENTER, NUMPAD_ENTER
        4, 82,              // BACK, MENU
        96, 97,             // BUTTON_A, BUTTON_B
    )

    fun wakes(keyCode: Int): Boolean = keyCode in WAKE

    fun delayMs(d: CinemaDelay): Long = d.minutes * 60_000L
}
