package app.voidtv.launcher.ui.settings

import android.animation.ValueAnimator
import android.app.Activity
import android.os.Bundle
import android.text.format.DateFormat
import android.view.KeyEvent
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.voidtv.launcher.BuildConfig
import app.voidtv.launcher.R
import app.voidtv.launcher.VoidApp
import app.voidtv.launcher.core.AppCatalog
import app.voidtv.launcher.core.ArtworkStyle
import app.voidtv.launcher.core.ClockFormat
import app.voidtv.launcher.core.Favorites
import app.voidtv.launcher.core.MotionLevel
import app.voidtv.launcher.core.VoidSettings
import app.voidtv.launcher.platform.Platform

/**
 * VOID's own settings. Every option writes VOID preferences only; "Android settings" hands off to the
 * system Settings app and changes nothing itself.
 */
class SettingsActivity : Activity() {

    private sealed class Page {
        data object Main : Page()
        data object FavouriteList : Page()
        data class FavouriteItem(val pkg: String) : Page()
        data object AddFavourite : Page()
        data object Hidden : Page()
        data object ConfirmReset : Page()
        data object About : Page()
        data object Home : Page()
    }

    private val app get() = application as VoidApp
    private val prefs get() = app.prefs

    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var list: RecyclerView
    private val adapter = RowAdapter()

    /** Page stack with the focused row of each parent, so BACK returns to where you were. */
    private val stack = ArrayList<Pair<Page, Int>>()
    private var page: Page = Page.Main

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        title = findViewById(R.id.settings_title)
        subtitle = findViewById(R.id.settings_subtitle)
        list = findViewById(R.id.settings_list)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
        list.itemAnimator = null
        show(Page.Main, 0)
    }

    override fun onResume() {
        super.onResume()
        render(keepFocus = true) // e.g. an app was installed/removed while we were away
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) back()
            return true
        }
        // A vertical list: LEFT/RIGHT have nowhere to go, and must not escape it.
        if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) return true
        return super.dispatchKeyEvent(event)
    }

    private fun back() {
        val previous = stack.removeLastOrNull() ?: return finish()
        page = previous.first
        render(keepFocus = false, focus = previous.second)
    }

    private fun open(next: Page) {
        stack += page to focusedIndex()
        show(next, 0)
    }

    private fun show(p: Page, focus: Int) {
        page = p
        render(keepFocus = false, focus = focus)
    }

    private fun focusedIndex(): Int = list.focusedChild?.let { list.getChildAdapterPosition(it) }?.takeIf { it >= 0 } ?: 0

    private fun render(keepFocus: Boolean, focus: Int = 0) {
        val p0 = page
        // A favourite that disappeared (uninstalled, hidden, removed) can't be edited: go back up.
        if (p0 is Page.FavouriteItem && p0.pkg !in displayedFavourites()) return back()
        val target = if (keepFocus) focusedIndex() else focus
        val rows = when (val p = page) {
            Page.Main -> main()
            Page.FavouriteList -> favouriteList()
            is Page.FavouriteItem -> favouriteItem(p.pkg)
            Page.AddFavourite -> addFavourite()
            Page.Hidden -> hidden()
            Page.ConfirmReset -> confirmReset()
            Page.About -> about()
            Page.Home -> home()
        }
        adapter.submit(rows)
        focusRow(target.coerceIn(0, maxOf(0, rows.size - 1)))
    }

    private fun focusRow(index: Int) {
        list.scrollToPosition(index)
        list.post { (list.findViewHolderForAdapterPosition(index)?.itemView ?: list.getChildAt(0))?.requestFocus() }
    }

    private fun heading(t: Int, s: Int?) {
        title.setText(t)
        if (s == null) subtitle.text = null else subtitle.setText(s)
    }

    private fun update(change: (VoidSettings) -> VoidSettings) {
        prefs.setSettings(change(prefs.settings()))
        render(keepFocus = true)
    }

    private fun onOff(b: Boolean) = getString(if (b) R.string.on else R.string.off)

    // ------------------------------------------------------------------------------ pages

    private fun main(): List<Row> {
        heading(R.string.settings_title, R.string.settings_subtitle)
        val s = prefs.settings()
        val favCount = displayedFavourites().size
        val hiddenCount = prefs.hidden().size
        val systemAnimOff = !ValueAnimator.areAnimatorsEnabled()
        val system24 = DateFormat.is24HourFormat(this)
        return listOf(
            Row("fav", getString(R.string.s_favourites), favCount.toString()) { open(Page.FavouriteList) },
            Row("hidden", getString(R.string.s_hidden), hiddenCount.toString()) { open(Page.Hidden) },
            Row("art", getString(R.string.s_artwork), getString(
                if (s.artwork == ArtworkStyle.MONOCHROME) R.string.s_artwork_mono else R.string.s_artwork_original,
            )) {
                update { it.copy(artwork = if (it.artwork == ArtworkStyle.MONOCHROME) ArtworkStyle.ORIGINAL else ArtworkStyle.MONOCHROME) }
            },
            Row("clock_format", getString(R.string.s_clock_format), when (s.clockFormat) {
                ClockFormat.SYSTEM -> getString(R.string.s_clock_system, getString(if (system24) R.string.s_clock_24 else R.string.s_clock_12))
                ClockFormat.H12 -> getString(R.string.s_clock_12)
                ClockFormat.H24 -> getString(R.string.s_clock_24)
            }) {
                update {
                    it.copy(clockFormat = when (it.clockFormat) {
                        ClockFormat.SYSTEM -> ClockFormat.H12
                        ClockFormat.H12 -> ClockFormat.H24
                        ClockFormat.H24 -> ClockFormat.SYSTEM
                    })
                }
            },
            Row("show_clock", getString(R.string.s_show_clock), onOff(s.showClock)) { update { it.copy(showClock = !it.showClock) } },
            Row("show_date", getString(R.string.s_show_date), onOff(s.showDate)) { update { it.copy(showDate = !it.showDate) } },
            Row("motion", getString(R.string.s_animation), getString(
                if (s.motion == MotionLevel.STANDARD) R.string.s_animation_standard else R.string.s_animation_subtle,
            )) {
                update { it.copy(motion = if (it.motion == MotionLevel.STANDARD) MotionLevel.SUBTLE else MotionLevel.STANDARD) }
            },
            Row("reduced", getString(R.string.s_reduced_motion),
                if (systemAnimOff) getString(R.string.s_reduced_motion_system) else onOff(s.reducedMotion),
            ) { update { it.copy(reducedMotion = !it.reducedMotion) } },
            Row("home", getString(R.string.s_home), onOff(Platform.isHomeOffered(this))) { open(Page.Home) },
            Row("android", getString(R.string.s_android_settings)) { Platform.openSystemSettings(this) },
            Row("reset", getString(R.string.s_reset)) { open(Page.ConfirmReset) },
            Row("about", getString(R.string.s_about), BuildConfig.VERSION_NAME) { open(Page.About) },
        )
    }

    private fun storedFavourites(): List<String> = prefs.favourites() ?: Favorites.DEFAULTS

    private fun displayedFavourites(): List<String> =
        Favorites.displayed(prefs.favourites(), app.apps.installedPackages(), prefs.hidden())

    private fun label(pkg: String) = app.apps.find(pkg)?.label ?: pkg

    private fun favouriteList(): List<Row> {
        heading(R.string.s_favourites, R.string.fav_subtitle)
        val shown = displayedFavourites()
        return shown.mapIndexed { i, pkg ->
            Row("f:$pkg", label(pkg), "${i + 1}") { open(Page.FavouriteItem(pkg)) }
        } + Row("add", getString(R.string.fav_add)) { open(Page.AddFavourite) }
    }

    private fun favouriteItem(pkg: String): List<Row> {
        val shown = displayedFavourites()
        val index = shown.indexOf(pkg)
        title.text = label(pkg)
        subtitle.text = getString(R.string.fav_position, index + 1, shown.size)
        fun move(delta: Int) {
            prefs.setFavourites(Favorites.merge(Favorites.move(shown, pkg, delta), prefs.favourites()))
            render(keepFocus = true)
        }
        return listOf(
            Row("up", getString(R.string.fav_move_up)) { move(-1) },
            Row("down", getString(R.string.fav_move_down)) { move(1) },
            Row("remove", getString(R.string.menu_remove_favourite)) {
                prefs.setFavourites(Favorites.remove(storedFavourites(), pkg))
                back()
            },
        )
    }

    private fun addFavourite(): List<Row> {
        heading(R.string.fav_add, R.string.fav_add_subtitle)
        val shown = displayedFavourites().toSet()
        val candidates = AppCatalog.visible(app.apps.apps(), prefs.hidden()).filter { it.packageName !in shown }
        if (candidates.isEmpty()) return listOf(Row("none", getString(R.string.fav_none_left)))
        return candidates.map { e ->
            Row("a:${e.packageName}", e.label) {
                prefs.setFavourites(Favorites.add(storedFavourites(), e.packageName))
                render(keepFocus = true)
            }
        }
    }

    private fun hidden(): List<Row> {
        heading(R.string.s_hidden, R.string.hidden_subtitle)
        val hidden = prefs.hidden()
        if (hidden.isEmpty()) return listOf(Row("none", getString(R.string.hidden_none)))
        return hidden.sortedBy { label(it).lowercase() }.map { pkg ->
            Row("h:$pkg", label(pkg), getString(R.string.restore)) {
                prefs.setHidden(prefs.hidden() - pkg)
                render(keepFocus = true)
            }
        }
    }

    private fun confirmReset(): List<Row> {
        heading(R.string.s_reset, R.string.reset_subtitle)
        return listOf(
            Row("cancel", getString(R.string.cancel)) { back() },
            Row("confirm", getString(R.string.reset_confirm)) {
                prefs.reset()
                Toast.makeText(this, R.string.reset_done, Toast.LENGTH_SHORT).show()
                back()
            },
        )
    }

    private fun home(): List<Row> {
        heading(R.string.s_home, R.string.home_subtitle)
        val offered = Platform.isHomeOffered(this)
        return listOf(
            Row("offer", getString(R.string.home_offer), onOff(offered)) {
                Platform.setHomeOffered(this, !offered)
                render(keepFocus = true)
            },
            Row("choose", getString(R.string.home_choose)) { Platform.openHomeChooser(this) },
            Row("stock", getString(R.string.home_open_stock)) { Platform.openStockHome(this) },
        )
    }

    private fun about(): List<Row> {
        heading(R.string.app_name, R.string.about_subtitle)
        return listOf(
            Row("version", getString(R.string.about_version), BuildConfig.VERSION_NAME),
            Row("perm", getString(R.string.about_permissions), getString(R.string.about_permissions_value)),
            Row("net", getString(R.string.about_network), getString(R.string.about_network_value)),
            Row("store", getString(R.string.about_storage), getString(R.string.about_storage_value)),
            Row("remove", getString(R.string.about_remove), getString(R.string.about_remove_value)),
        )
    }
}
