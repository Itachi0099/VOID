package app.voidtv.launcher.ui.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.text.format.DateFormat
import android.view.View
import android.widget.TextView
import app.voidtv.launcher.R
import app.voidtv.launcher.core.ClockText
import app.voidtv.launcher.core.VoidSettings
import app.voidtv.launcher.ui.design.VoidColors
import app.voidtv.launcher.ui.dot.DotMatrixView
import java.util.Calendar
import java.util.Locale

/**
 * Updates the clock only when the minute changes (ACTION_TIME_TICK) or time/zone/locale change —
 * no timers, no seconds, no blinking. Receivers are registered only while the screen is visible.
 */
class ClockController(
    private val context: Context,
    private val clock: DotMatrixView,
    private val amPm: TextView,
    private val date: TextView,
    private val block: View,
) {
    private var settings = VoidSettings()
    private var registered = false
    private var lastDatePattern: String? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_LOCALE_CHANGED) lastDatePattern = null
            update()
        }
    }

    fun apply(s: VoidSettings) {
        settings = s
        clock.ghostColor = if (s.ghostDots) VoidColors.DOT_GHOST else 0
        clock.visibility = if (s.showClock) View.VISIBLE else View.GONE
        date.visibility = if (s.showDate) View.VISIBLE else View.GONE
        block.visibility = if (s.showClock || s.showDate) View.VISIBLE else View.GONE
        update()
    }

    fun start() {
        if (!registered) {
            val f = IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_LOCALE_CHANGED)
            }
            // Protected system broadcasts are still delivered to NOT_EXPORTED receivers.
            if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, f, Context.RECEIVER_NOT_EXPORTED)
            else context.registerReceiver(receiver, f)
            registered = true
        }
        update()
    }

    fun stop() {
        if (registered) context.unregisterReceiver(receiver)
        registered = false
    }

    fun update() {
        val now = Calendar.getInstance()
        val hour = now.get(Calendar.HOUR_OF_DAY)
        val minute = now.get(Calendar.MINUTE)
        val use24 = ClockText.use24Hour(settings.clockFormat, DateFormat.is24HourFormat(context))
        val t = ClockText.time(hour, minute, use24)
        clock.text = t
        amPm.visibility = if (use24 || !settings.showClock) View.GONE else View.VISIBLE
        val amPmText = context.getString(if (ClockText.isPm(hour)) R.string.pm else R.string.am)
        amPm.text = amPmText
        clock.contentDescription = DateFormat.getTimeFormat(context).format(now.time)

        val pattern = lastDatePattern
            ?: DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM").also { lastDatePattern = it }
        val d = DateFormat.format(pattern, now).toString()
        if (date.text.toString() != d) date.text = d
    }
}
