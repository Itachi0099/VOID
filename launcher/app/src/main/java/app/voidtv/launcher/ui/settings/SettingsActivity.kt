package app.voidtv.launcher.ui.settings

import app.voidtv.launcher.platform.remote.VoidRemoteService
import android.animation.ValueAnimator
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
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
import app.voidtv.launcher.core.AURA_PALETTE_ALBUM
import app.voidtv.launcher.core.ArtworkStyle
import app.voidtv.launcher.core.aura.AuraMode
import app.voidtv.launcher.core.media.SPOTIFY_TV
import app.voidtv.launcher.core.CinemaDelay
import app.voidtv.launcher.core.ClockFormat
import app.voidtv.launcher.core.DockPosition
import app.voidtv.launcher.core.Favorites
import app.voidtv.launcher.core.LabelVisibility
import app.voidtv.launcher.core.MotionLevel
import app.voidtv.launcher.core.TileSize
import app.voidtv.launcher.core.TileStyle
import app.voidtv.launcher.core.VoidSettings
import app.voidtv.launcher.core.remote.ColorKey
import app.voidtv.launcher.core.remote.ColorKeyShortcuts
import app.voidtv.launcher.core.remote.RemoteAction
import app.voidtv.launcher.platform.Platform
import app.voidtv.launcher.platform.media.MediaDiagnostics
import app.voidtv.launcher.platform.media.NotificationAccess
import app.voidtv.launcher.ui.home.AuraFactory
import app.voidtv.launcher.ui.home.EXTRA_AURA_PREVIEW
import app.voidtv.launcher.ui.home.HomeActivity
import app.voidtv.launcher.ui.remote.RemoteKeys

/**
 * VOID's own settings. Every option writes VOID preferences only; "Android settings" hands off to the
 * system Settings app and changes nothing itself.
 */
class SettingsActivity : Activity() {

    private companion object {
        val AURA_INTENSITIES = intArrayOf(30, 60, 90)
        val AURA_SPEEDS = intArrayOf(50, 100, 150)
        val AURA_FPS = intArrayOf(15, 20, 24)
    }

    private sealed class Page {
        data object Main : Page()
        data object Appearance : Page()
        data object Aura : Page()
        data object Remote : Page()
        data object GlobalRed : Page()
        data object FavouriteList : Page()
        data class FavouriteItem(val pkg: String) : Page()
        data object AddFavourite : Page()
        data object Hidden : Page()
        data object ConfirmReset : Page()
        data object About : Page()
    }

    private val app get() = application as VoidApp
    private val prefs get() = app.prefs

    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var list: RecyclerView
    private val adapter = RowAdapter()
    private val remoteTarget by lazy { RemoteKeys.viaHome(this) }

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
        if (RemoteKeys.dispatch(this, event, remoteTarget)) return true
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
            Page.Appearance -> appearance()
            Page.Aura -> aura()
            Page.Remote -> remote()
            Page.GlobalRed -> globalRed()
            Page.FavouriteList -> favouriteList()
            is Page.FavouriteItem -> favouriteItem(p.pkg)
            Page.AddFavourite -> addFavourite()
            Page.Hidden -> hidden()
            Page.ConfirmReset -> confirmReset()
            Page.About -> about()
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
            Row("art", getString(R.string.s_artwork), getString(when (s.artwork) {
                ArtworkStyle.MONOCHROME -> R.string.s_artwork_mono
                ArtworkStyle.QUIET -> R.string.s_artwork_quiet
                ArtworkStyle.ORIGINAL -> R.string.s_artwork_original
            })) { update { it.copy(artwork = next(it.artwork)) } },
            Row("appearance", getString(R.string.s_appearance), getString(R.string.s_appearance_value)) { open(Page.Appearance) },
            Row("aura", getString(R.string.s_aura), onOff(s.aura)) { open(Page.Aura) },
            Row("remote", getString(R.string.s_remote), getString(R.string.remote_value, remoteOnCount(s), ColorKey.entries.size)) {
                open(Page.Remote)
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
            Row("android", getString(R.string.s_android_settings)) { Platform.openSystemSettings(this) },
            Row("reset", getString(R.string.s_reset)) { open(Page.ConfirmReset) },
            Row("about", getString(R.string.s_about), BuildConfig.VERSION_NAME) { open(Page.About) },
        )
    }

    private inline fun <reified E : Enum<E>> next(e: E): E = enumValues<E>().let { it[(e.ordinal + 1) % it.size] }

    private fun appearance(): List<Row> {
        heading(R.string.s_appearance, R.string.appearance_subtitle)
        val s = prefs.settings()
        return listOf(
            Row("tile_style", getString(R.string.s_tile_style), getString(when (s.tileStyle) {
                TileStyle.TRANSPARENT -> R.string.tile_transparent
                TileStyle.SOFT -> R.string.tile_soft
                TileStyle.SOLID -> R.string.tile_solid
            })) { update { it.copy(tileStyle = next(it.tileStyle)) } },
            Row("tile_size", getString(R.string.s_tile_size), getString(when (s.tileSize) {
                TileSize.COMPACT -> R.string.size_compact
                TileSize.REGULAR -> R.string.size_regular
                TileSize.LARGE -> R.string.size_large
            })) { update { it.copy(tileSize = next(it.tileSize)) } },
            Row("labels", getString(R.string.s_labels), getString(when (s.labels) {
                LabelVisibility.FOCUSED -> R.string.labels_focused
                LabelVisibility.ALWAYS -> R.string.labels_always
                LabelVisibility.NEVER -> R.string.labels_never
            })) { update { it.copy(labels = next(it.labels)) } },
            Row("dock_position", getString(R.string.s_dock_position), getString(
                if (s.dockPosition == DockPosition.BOTTOM) R.string.position_bottom else R.string.position_middle,
            )) { update { it.copy(dockPosition = next(it.dockPosition)) } },
            Row("accent", getString(R.string.s_accent), onOff(s.accent)) { update { it.copy(accent = !it.accent) } },
            Row("ghost", getString(R.string.s_clock_dots), getString(
                if (s.ghostDots) R.string.clock_dots_matrix else R.string.clock_dots_plain,
            )) { update { it.copy(ghostDots = !it.ghostDots) } },
            Row("cinema", getString(R.string.s_cinema),
                if (s.cinema == CinemaDelay.OFF) getString(R.string.off) else getString(R.string.cinema_after, s.cinema.minutes),
            ) { update { it.copy(cinema = next(it.cinema)) } },
        )
    }

    private fun aura(): List<Row> {
        heading(R.string.s_aura, R.string.aura_subtitle)
        val s = prefs.settings()
        val palettes = listOf(AURA_PALETTE_ALBUM) + AuraFactory.sampleNames
        val palette = s.auraPalette.takeIf { it in palettes } ?: AURA_PALETTE_ALBUM
        return listOf(
            Row("aura_on", getString(R.string.s_aura_enabled), onOff(s.aura)) { update { it.copy(aura = !it.aura) } },
            Row("aura_mode", getString(R.string.s_aura_mode), getString(when (s.auraMode) {
                AuraMode.AURA -> R.string.aura_mode_aura
                AuraMode.WAVE -> R.string.aura_mode_wave
                AuraMode.MINIMAL -> R.string.aura_mode_minimal
            })) { update { it.copy(auraMode = next(it.auraMode)) } },
            Row("aura_intensity", getString(R.string.s_aura_intensity), "${s.auraIntensity}%") {
                update { it.copy(auraIntensity = cycle(it.auraIntensity, AURA_INTENSITIES)) }
            },
            Row("aura_speed", getString(R.string.s_aura_speed), getString(when {
                s.auraSpeed < 100 -> R.string.aura_speed_slow
                s.auraSpeed == 100 -> R.string.aura_speed_normal
                else -> R.string.aura_speed_fast
            })) { update { it.copy(auraSpeed = cycle(it.auraSpeed, AURA_SPEEDS)) } },
            Row("aura_palette", getString(R.string.s_aura_palette),
                if (palette == AURA_PALETTE_ALBUM) getString(R.string.aura_palette_album) else palette,
            ) { update { it.copy(auraPalette = palettes[(palettes.indexOf(palette) + 1) % palettes.size]) } },
            Row("aura_fps", getString(R.string.s_aura_fps), getString(R.string.aura_fps_value, s.auraFps)) {
                update { it.copy(auraFps = cycle(it.auraFps, AURA_FPS)) }
            },
            Row("aura_motion", getString(R.string.s_reduced_motion), onOff(s.auraReducedMotion)) {
                update { it.copy(auraReducedMotion = !it.auraReducedMotion) }
            },
            musicSourceRow(),
            Row("aura_preview", getString(R.string.s_aura_preview), getString(R.string.aura_preview_value)) {
                val name = if (palette == AURA_PALETTE_ALBUM) "" else palette
                startActivity(Intent(this, HomeActivity::class.java).putExtra(EXTRA_AURA_PREVIEW, name))
            },
        )
    }

    private fun remoteOnCount(s: VoidSettings): Int = ColorKey.entries.count {
        val a = s.remote.actionFor(it)
        a != RemoteAction.OFF && ColorKeyShortcuts.supported(a, BuildConfig.MUSIC)
    }

    /** Remote colour buttons (v0.8.1): one row per button; OK cycles Off → VOID Home → Spotify → (Now Playing) → Cinema. */
    private fun remote(): List<Row> {
        heading(R.string.s_remote, if (BuildConfig.MUSIC) R.string.remote_subtitle_music else R.string.remote_subtitle)
        val s = prefs.settings()
        return ColorKey.entries.map { key ->
            val action = s.remote.actionFor(key)
            val name = getString(remoteActionName(action))
            val value = if (ColorKeyShortcuts.supported(action, BuildConfig.MUSIC)) name else getString(R.string.remote_not_in_edition, name)
            Row("remote_${key.name.lowercase()}", getString(remoteKeyName(key)), value) {
                update { it.copy(remote = it.remote.with(key, ColorKeyShortcuts.next(it.remote.actionFor(key), BuildConfig.MUSIC))) }
            }
        } + listOfNotNull(
            // Music edition: optional global red button (accessibility service the owner turns on; VOID never does).
            if (!BuildConfig.MUSIC) null else Row(
                "remote_global", getString(R.string.remote_global),
                getString(if (VoidRemoteService.enabled(this)) R.string.remote_global_on else R.string.remote_global_off),
            ) { open(Page.GlobalRed) },
        )
    }

    /**
     * Music edition: the compatibility step shown before Android's Accessibility settings. It explains what the global
     * red button does, what Android will ask for (and warn about), the known volume-hold limitation and how to turn it
     * off. Only the explicit "Open Accessibility settings" row leaves VOID; VOID never enables the service itself.
     */
    private fun globalRed(): List<Row> {
        val on = VoidRemoteService.enabled(this)
        heading(R.string.remote_global, if (on) R.string.global_red_subtitle_on else R.string.global_red_subtitle_off)
        return listOf(
            Row("gr_what", getString(R.string.global_red_what), detail = getString(R.string.global_red_what_detail)),
            Row("gr_access", getString(R.string.global_red_access), detail = getString(R.string.global_red_access_detail)),
            Row("gr_limit", getString(R.string.global_red_limit), detail = getString(R.string.global_red_limit_detail)),
            Row("gr_off", getString(R.string.global_red_turn_off), detail = getString(R.string.global_red_turn_off_detail)),
            Row("gr_open", getString(R.string.global_red_open)) {
                Platform.start(this, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            },
            Row("gr_cancel", getString(R.string.global_red_not_now)) { back() },
        )
    }

    private fun remoteKeyName(k: ColorKey) = when (k) {
        ColorKey.RED -> R.string.remote_red
        ColorKey.GREEN -> R.string.remote_green
        ColorKey.YELLOW -> R.string.remote_yellow
        ColorKey.BLUE -> R.string.remote_blue
    }

    private fun remoteActionName(a: RemoteAction) = when (a) {
        RemoteAction.OFF -> R.string.off
        RemoteAction.HOME -> R.string.remote_action_home
        RemoteAction.SPOTIFY -> R.string.remote_action_spotify
        RemoteAction.NOW_PLAYING -> R.string.remote_action_now_playing
        RemoteAction.CINEMA -> R.string.remote_action_cinema
    }

    /**
     * Standard build: informational only. Music build: shows whether the owner has enabled notification access and
     * opens the system page to change it. VOID never grants access itself. Re-rendered in onResume.
     */
    private fun musicSourceRow(): Row {
        val label = getString(R.string.s_aura_source)
        if (!BuildConfig.MUSIC) return Row("aura_source", label, getString(R.string.aura_source_not_in_build))
        if (NotificationAccess.granted(this)) {
            // Access alone isn't a source: without Spotify there is nothing to connect to.
            if (packageManager.getLeanbackLaunchIntentForPackage(SPOTIFY_TV) == null) {
                return Row("aura_source", label, getString(R.string.aura_source_no_spotify))
            }
            val value = getString(R.string.aura_source_connected) + " · " + MediaDiagnostics.summary()
            return Row("aura_source", label, value) {
                Toast.makeText(this, MediaDiagnostics.details(), Toast.LENGTH_LONG).show()
            }
        }
        return Row("aura_source", label, getString(R.string.aura_source_access_off)) {
            Toast.makeText(this, R.string.aura_source_privacy, Toast.LENGTH_LONG).show()
            try {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, R.string.aura_source_no_settings, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun cycle(v: Int, steps: IntArray): Int = steps.firstOrNull { it > v } ?: steps.first()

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

    private fun about(): List<Row> {
        heading(R.string.app_name, R.string.about_subtitle)
        return listOf(
            Row("version", getString(R.string.about_version), BuildConfig.VERSION_NAME),
            Row("perm", getString(R.string.about_permissions), getString(R.string.about_permissions_value)),
        ) + listOfNotNull(
            // Music edition: special access the owner may grant in Android settings (not permissions VOID requests).
            if (!BuildConfig.MUSIC) null else Row("access", getString(R.string.about_access), getString(R.string.about_access_value)),
        ) + listOf(
            Row("net", getString(R.string.about_network), getString(R.string.about_network_value)),
            Row("store", getString(R.string.about_storage), getString(R.string.about_storage_value)),
            Row("remove", getString(R.string.about_remove), getString(R.string.about_remove_value)),
        )
    }
}
