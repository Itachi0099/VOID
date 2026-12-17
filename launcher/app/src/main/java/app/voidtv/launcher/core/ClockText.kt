package app.voidtv.launcher.core

/** Clock string rules. The dot-matrix font has glyphs for digits and ':' only for the clock. */
object ClockText {

    fun use24Hour(format: ClockFormat, system24: Boolean): Boolean = when (format) {
        ClockFormat.SYSTEM -> system24
        ClockFormat.H24 -> true
        ClockFormat.H12 -> false
    }

    /** "20:45" in 24-hour mode, "8:45" in 12-hour mode (no leading zero, AM/PM shown separately). */
    fun time(hour: Int, minute: Int, use24: Boolean): String {
        require(hour in 0..23 && minute in 0..59)
        val mm = if (minute < 10) "0$minute" else minute.toString()
        if (use24) {
            val hh = if (hour < 10) "0$hour" else hour.toString()
            return "$hh:$mm"
        }
        val h12 = (hour % 12).let { if (it == 0) 12 else it }
        return "$h12:$mm"
    }

    fun isPm(hour: Int): Boolean = hour >= 12
}
