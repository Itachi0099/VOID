package app.voidtv.launcher.core.aura

/**
 * Built-in sample palettes: restrained, low-saturation, opaque, strongest first. Deterministic (fixed values, fixed
 * order) so previews and tests are stable. [FALLBACK] (= [MONO]) is used for anything unknown or missing.
 */
object AuraPalettes {
    /** Neutral greys (VOID's monochrome family, dimmed). Also the fallback. */
    val MONO = AuraPalette(intArrayOf(0xFF8C8C8C.toInt(), 0xFF4A4A4A.toInt()), "Mono")
    val EMBER = AuraPalette(intArrayOf(0xFFB4532A.toInt(), 0xFF7A2E1F.toInt(), 0xFFC98A52.toInt()), "Ember")
    val TIDE = AuraPalette(intArrayOf(0xFF2F6F8F.toInt(), 0xFF1F4A66.toInt(), 0xFF5F9EA3.toInt()), "Tide")
    val MOSS = AuraPalette(intArrayOf(0xFF5E7A3A.toInt(), 0xFF34502C.toInt(), 0xFF97A268.toInt()), "Moss")
    val DUSK = AuraPalette(
        intArrayOf(0xFF6A4C8C.toInt(), 0xFF3A2F5E.toInt(), 0xFFA8688A.toInt(), 0xFF2C3E66.toInt()), "Dusk",
    )
    /** VOID's accent red, dimmed. */
    val SIGNAL = AuraPalette(intArrayOf(0xFFB8322A.toInt(), 0xFF5A1612.toInt()), "Signal")

    /** Monochrome palette used when nothing else is available. */
    val FALLBACK: AuraPalette get() = MONO

    /** All built-in palettes, fallback first; names are unique. */
    val ALL: List<AuraPalette> = listOf(MONO, EMBER, TIDE, MOSS, DUSK, SIGNAL)

    /** Case-insensitive lookup by name; unknown → null (use [FALLBACK] or [orFallback]). */
    fun byName(name: String): AuraPalette? = ALL.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }

    /** Deterministic palette for any index (wraps, negative-safe). */
    fun at(index: Int): AuraPalette = ALL[Math.floorMod(index, ALL.size)]

    fun orFallback(palette: AuraPalette?): AuraPalette = palette ?: FALLBACK

    /**
     * Colours for the top, right, bottom and left edges (forced opaque). 2 colours alternate; 3 colours wrap the
     * strongest back onto the left edge; 4 map one per edge.
     */
    fun edgeColors(palette: AuraPalette, out: IntArray = IntArray(4)): IntArray {
        val c = palette.colors
        for (i in 0 until 4) out[i] = c[i % c.size] or OPAQUE
        return out
    }

    /** STAGE variant of [palette]: every colour through [AuraMath.stageColor] (allocates; call on palette change only). */
    fun stage(palette: AuraPalette): AuraPalette =
        AuraPalette(IntArray(palette.colors.size) { AuraMath.stageColor(palette.colors[it]) }, palette.name)

    private const val OPAQUE = 0xFF shl 24
}
