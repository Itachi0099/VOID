package app.voidtv.launcher.core

/**
 * VOID's original 5×7 dot-matrix glyph set ('#' = lit dot). Drawn locally — no font files, no licensing.
 * Covers what VOID renders in dot-matrix: digits, ':', A–Z, space, '-', '.'.
 */
object DotMatrixFont {

    const val ROWS = 7

    class Glyph(val width: Int, private val rows: Array<String>) {
        fun isLit(col: Int, row: Int): Boolean = rows[row][col] == '#'
    }

    private val glyphs: Map<Char, Glyph> = buildMap {
        fun g(c: Char, vararg rows: String) {
            require(rows.size == ROWS) { "glyph '$c' must have $ROWS rows" }
            val w = rows[0].length
            require(rows.all { it.length == w }) { "glyph '$c' rows must be equal width" }
            put(c, Glyph(w, arrayOf(*rows)))
        }
        g('0', " ### ", "#   #", "#   #", "#   #", "#   #", "#   #", " ### ")
        g('1', "  #  ", " ##  ", "  #  ", "  #  ", "  #  ", "  #  ", " ### ")
        g('2', " ### ", "#   #", "    #", "   # ", "  #  ", " #   ", "#####")
        g('3', " ### ", "#   #", "    #", "  ## ", "    #", "#   #", " ### ")
        g('4', "   # ", "  ## ", " # # ", "#  # ", "#####", "   # ", "   # ")
        g('5', "#####", "#    ", "#### ", "    #", "    #", "#   #", " ### ")
        g('6', "  ## ", " #   ", "#    ", "#### ", "#   #", "#   #", " ### ")
        g('7', "#####", "    #", "   # ", "  #  ", " #   ", " #   ", " #   ")
        g('8', " ### ", "#   #", "#   #", " ### ", "#   #", "#   #", " ### ")
        g('9', " ### ", "#   #", "#   #", " ####", "    #", "   # ", " ##  ")
        g(':', " ", " ", "#", " ", "#", " ", " ")
        g('.', " ", " ", " ", " ", " ", " ", "#")
        g('-', "   ", "   ", "   ", "###", "   ", "   ", "   ")
        g(' ', "  ", "  ", "  ", "  ", "  ", "  ", "  ")
        g('A', " ### ", "#   #", "#   #", "#####", "#   #", "#   #", "#   #")
        g('B', "#### ", "#   #", "#   #", "#### ", "#   #", "#   #", "#### ")
        g('C', " ### ", "#   #", "#    ", "#    ", "#    ", "#   #", " ### ")
        g('D', "#### ", "#   #", "#   #", "#   #", "#   #", "#   #", "#### ")
        g('E', "#####", "#    ", "#    ", "#### ", "#    ", "#    ", "#####")
        g('F', "#####", "#    ", "#    ", "#### ", "#    ", "#    ", "#    ")
        g('G', " ### ", "#   #", "#    ", "# ###", "#   #", "#   #", " ####")
        g('H', "#   #", "#   #", "#   #", "#####", "#   #", "#   #", "#   #")
        g('I', "###", " # ", " # ", " # ", " # ", " # ", "###")
        g('J', "  ###", "   # ", "   # ", "   # ", "   # ", "#  # ", " ##  ")
        g('K', "#   #", "#  # ", "# #  ", "##   ", "# #  ", "#  # ", "#   #")
        g('L', "#    ", "#    ", "#    ", "#    ", "#    ", "#    ", "#####")
        g('M', "#   #", "## ##", "# # #", "# # #", "#   #", "#   #", "#   #")
        g('N', "#   #", "#   #", "##  #", "# # #", "#  ##", "#   #", "#   #")
        g('O', " ### ", "#   #", "#   #", "#   #", "#   #", "#   #", " ### ")
        g('P', "#### ", "#   #", "#   #", "#### ", "#    ", "#    ", "#    ")
        g('Q', " ### ", "#   #", "#   #", "#   #", "# # #", "#  # ", " ## #")
        g('R', "#### ", "#   #", "#   #", "#### ", "# #  ", "#  # ", "#   #")
        g('S', " ####", "#    ", "#    ", " ### ", "    #", "    #", "#### ")
        g('T', "#####", "  #  ", "  #  ", "  #  ", "  #  ", "  #  ", "  #  ")
        g('U', "#   #", "#   #", "#   #", "#   #", "#   #", "#   #", " ### ")
        g('V', "#   #", "#   #", "#   #", "#   #", "#   #", " # # ", "  #  ")
        g('W', "#   #", "#   #", "#   #", "# # #", "# # #", "# # #", " # # ")
        g('X', "#   #", "#   #", " # # ", "  #  ", " # # ", "#   #", "#   #")
        g('Y', "#   #", "#   #", " # # ", "  #  ", "  #  ", "  #  ", "  #  ")
        g('Z', "#####", "    #", "   # ", "  #  ", " #   ", "#    ", "#####")
    }

    /** Glyph for [c] (letters are upper-cased); unknown characters render as a blank space. */
    fun glyph(c: Char): Glyph = glyphs[c.uppercaseChar()] ?: glyphs.getValue(' ')

    fun supports(c: Char): Boolean = glyphs.containsKey(c.uppercaseChar())

    /** Total columns for [text] with one empty column between characters. */
    fun columns(text: String): Int =
        if (text.isEmpty()) 0 else text.sumOf { glyph(it).width } + (text.length - 1)

    /**
     * Unlit cells ("ghost dots", like an LED matrix) of every glyph at least [MIN_GHOST_WIDTH] wide, as (col, row)
     * pairs. Narrow glyphs (':', '.', ' ') stay empty so the separators read cleanly. Called on text change only.
     */
    fun unlit(text: String): IntArray {
        val out = ArrayList<Int>(text.length * 24)
        var x = 0
        for (c in text) {
            val g = glyph(c)
            if (g.width >= MIN_GHOST_WIDTH) for (col in 0 until g.width) for (row in 0 until ROWS) {
                if (!g.isLit(col, row)) { out.add(x + col); out.add(row) }
            }
            x += g.width + 1
        }
        return out.toIntArray()
    }

    const val MIN_GHOST_WIDTH = 3

    /**
     * Lit dot centres in column/row units, written as (col, row) pairs into a new array.
     * Called only when the text changes, never per frame.
     */
    fun dots(text: String): IntArray {
        val out = ArrayList<Int>(text.length * 24)
        var x = 0
        for (c in text) {
            val g = glyph(c)
            for (col in 0 until g.width) for (row in 0 until ROWS) {
                if (g.isLit(col, row)) { out.add(x + col); out.add(row) }
            }
            x += g.width + 1
        }
        return out.toIntArray()
    }
}
