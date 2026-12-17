package app.voidtv.launcher.ui.home

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewStub
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.voidtv.launcher.R
import app.voidtv.launcher.VoidApp
import app.voidtv.launcher.core.AppCatalog
import app.voidtv.launcher.core.AppEntry
import app.voidtv.launcher.core.ArtworkStyle
import app.voidtv.launcher.core.Favorites
import app.voidtv.launcher.core.VoidSettings
import app.voidtv.launcher.platform.Platform
import app.voidtv.launcher.ui.art.ArtworkCache
import app.voidtv.launcher.ui.design.Motion
import app.voidtv.launcher.ui.dot.DotMatrixView
import app.voidtv.launcher.ui.drawer.DrawerController
import app.voidtv.launcher.ui.icons.LineIconView
import app.voidtv.launcher.ui.menu.MenuAction
import app.voidtv.launcher.ui.menu.MenuController
import app.voidtv.launcher.ui.settings.SettingsActivity
import app.voidtv.launcher.ui.tile.FocusAnimator
import app.voidtv.launcher.ui.tile.LabelMode
import app.voidtv.launcher.ui.tile.TileAdapter
import app.voidtv.launcher.ui.tile.TileHolder
import app.voidtv.launcher.ui.tile.TileHost
import app.voidtv.launcher.ui.tile.TileItem

/**
 * VOID home: wordmark, top controls, clock/date, favourites dock, and the drawer + menu layers.
 *
 * Runs as an ordinary app in this build (no HOME intent filter). BACK on the home layer finishes the
 * activity, which returns to the stock launcher — the safe exit while VOID is being evaluated.
 */
class HomeActivity : Activity(), TileHost {

    private val app get() = application as VoidApp

    private lateinit var root: ViewGroup
    private lateinit var homeContent: ViewGroup
    private lateinit var dock: RecyclerView
    private lateinit var dockAdapter: TileAdapter
    private lateinit var btnInput: LineIconView
    private lateinit var btnSettings: LineIconView
    private lateinit var clock: ClockController
    private lateinit var drawer: DrawerController
    private lateinit var menu: MenuController

    private var settings = VoidSettings()
    override var motion: Motion = Motion.from(settings); private set
    override val artStyle: ArtworkStyle get() = settings.artwork
    override val artwork: ArtworkCache get() = app.artwork

    private var seenRevision = -1L
    private var settingsApplied = false
    private var prewarmed = false
    /** Initial dock focus is owed until the first app list arrives (cold start without a cached list). */
    private var initialFocusPending = true
    private var launchedFromDrawer = false
    private var appsDirty = true
    private var dockFocus = 0

    /** Package being reordered in the dock, or null. */
    private var moving: String? = null

    private val packageListener: (String?) -> Unit = { pkg ->
        pkg?.let { app.artwork.invalidate(it) }
        appsDirty = true
        if (!isFinishing) refresh()
    }

    /** True when started as the HOME activity (future builds). BACK must then never exit. */
    private val isHomeMode: Boolean get() = intent?.hasCategory(Intent.CATEGORY_HOME) == true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)
        root = findViewById(R.id.home_root)
        homeContent = findViewById(R.id.home_content)
        dock = findViewById(R.id.dock)
        btnInput = findViewById(R.id.btn_input)
        btnSettings = findViewById(R.id.btn_settings)

        clock = ClockController(
            this,
            findViewById<DotMatrixView>(R.id.clock),
            findViewById<TextView>(R.id.clock_ampm),
            findViewById<TextView>(R.id.date),
            findViewById(R.id.clock_block),
        )

        dockAdapter = TileAdapter(this, LabelMode.ON_FOCUS)
        dock.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        dock.adapter = dockAdapter
        dock.itemAnimator = null

        drawer = DrawerController(findViewById<ViewStub>(R.id.drawer_stub), this, homeContent)
        menu = MenuController(findViewById(R.id.menu_stub)) { motion }

        setupTopButton(btnSettings) { startActivity(Intent(this, SettingsActivity::class.java)) }
        setupTopButton(btnInput) { Platform.inputsIntent(this)?.let { Platform.start(this, it) } }
        btnInput.visibility = if (Platform.inputsIntent(this) != null) View.VISIBLE else View.GONE

        dockFocus = savedInstanceState?.getInt(STATE_DOCK_FOCUS) ?: 0
        app.apps.addListener(packageListener)
        refresh()
        if (savedInstanceState?.getBoolean(STATE_DRAWER_OPEN) == true) {
            initialFocusPending = false
            openDrawer(savedInstanceState.getInt(STATE_DRAWER_FOCUS))
        } else {
            focusDock(dockFocus)
        }
    }

    private fun setupTopButton(v: LineIconView, action: () -> Unit) {
        val anim = FocusAnimator { f ->
            v.focusFraction = f
            val s = 1f + (motion.focusScale - 1f) * f
            v.scaleX = s; v.scaleY = s
        }
        v.setOnFocusChangeListener { _, has -> anim.animateTo(if (has) 1f else 0f, motion) }
        v.setOnClickListener { action() }
    }

    override fun onStart() {
        super.onStart()
        clock.start()
    }

    override fun onResume() {
        super.onResume()
        refresh()
        if (!drawer.isOpen && !menu.isOpen && currentFocus == null) focusDock(dockFocus)
    }

    override fun onPause() {
        super.onPause()
        endMove()
        rememberDockFocus()
    }

    override fun onStop() {
        super.onStop()
        clock.stop()
        // Leaving VOID (Home, another app) resets to the dock — except when an app was opened from the drawer.
        if (!launchedFromDrawer) {
            if (menu.isOpen) menu.close()
            drawer.closeNow()
            homeContent.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            homeContent.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }
        launchedFromDrawer = false
    }

    /** Home pressed while VOID is HOME (via the alias): return to the dock's first tile. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            if (menu.isOpen) menu.close()
            endMove()
            if (drawer.isOpen) drawer.close { focusDock(0) } else focusDock(0)
        }
    }

    override fun onDestroy() {
        app.apps.removeListener(packageListener)
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        rememberDockFocus()
        outState.putInt(STATE_DOCK_FOCUS, dockFocus)
        outState.putBoolean(STATE_DRAWER_OPEN, drawer.isOpen)
        if (drawer.isOpen) outState.putInt(STATE_DRAWER_FOCUS, drawer.focusedIndex().coerceAtLeast(0))
    }

    /** Re-reads preferences and installed apps only when something changed. */
    private fun refresh() {
        val prefs = app.prefs
        if (prefs.revision != seenRevision) {
            seenRevision = prefs.revision
            val old = settings
            settings = prefs.settings()
            if (settings != old || !settingsApplied) {
                settingsApplied = true
                motion = Motion.from(settings)
                clock.apply(settings)
                if (settings.artwork != old.artwork || settings.motion != old.motion) {
                    dockAdapter.notifyItemRangeChanged(0, dockAdapter.itemCount)
                }
            }
            appsDirty = true
        }
        if (!appsDirty) return
        // Never block the UI on PackageManager: the disk cache draws instantly, the background refresh follows.
        if (app.apps.snapshot() == null) return
        appsDirty = false
        dockAdapter.submit(dockItems())
        if (drawer.isOpen) drawer.submit(drawerItems())
        if (initialFocusPending) {
            initialFocusPending = false
            if (!drawer.isOpen && !menu.isOpen) focusDock(dockFocus)
        }
        if (!prewarmed) {
            prewarmed = true
            Looper.myQueue().addIdleHandler { prewarmDrawer(); false }
        }
    }

    /** When idle after the first frame: inflate the drawer and decode its artwork in the background. */
    private fun prewarmDrawer() {
        if (isFinishing) return
        drawer.prepare()
        val w = resources.getDimensionPixelSize(R.dimen.tile_logo_w)
        val h = resources.getDimensionPixelSize(R.dimen.tile_logo_h)
        drawerItems().forEach { (it as? TileItem.App)?.let { a -> app.artwork.load(a.entry, settings.artwork, w, h) {} } }
    }

    private fun storedFavourites(): List<String> = app.prefs.favourites() ?: Favorites.DEFAULTS

    private fun displayedFavourites(): List<String> =
        Favorites.displayed(app.prefs.favourites(), app.apps.installedPackages(), app.prefs.hidden())

    private fun dockItems(): List<TileItem> =
        displayedFavourites().mapNotNull { pkg -> app.apps.find(pkg)?.let { TileItem.App(it) } } + TileItem.AllApps

    private fun drawerItems(): List<TileItem> =
        AppCatalog.visible(app.apps.apps(), app.prefs.hidden()).map { TileItem.App(it) }

    // ------------------------------------------------------------------------------ focus

    private fun rememberDockFocus() {
        val f = dock.focusedChild ?: return
        val p = dock.getChildAdapterPosition(f)
        if (p >= 0) dockFocus = p
    }

    private fun focusDock(index: Int) {
        val target = index.coerceIn(0, maxOf(0, dockAdapter.itemCount - 1))
        dockFocus = target
        dock.scrollToPosition(target)
        dock.post {
            (dock.findViewHolderForAdapterPosition(target)?.itemView ?: dock.getChildAt(0))?.requestFocus()
        }
    }

    private fun isInDock(v: View?): Boolean = v != null && v.parent === dock

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) onBack()
            return true
        }
        if (menu.handleKey(event, root)) return true
        if (moving != null && handleMoveKey(event)) return true
        if (event.action != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(event)

        val focused = currentFocus
        if (event.keyCode == KeyEvent.KEYCODE_MENU && event.repeatCount == 0 && !menu.isOpen) {
            val holder = focused?.let { f -> (f.parent as? RecyclerView)?.getChildViewHolder(f) as? TileHolder }
            holder?.item?.let { onTileLongPress(it, holder) }
            return true
        }
        if (drawer.isOpen || menu.isOpen) return super.dispatchKeyEvent(event)

        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> if (isInDock(focused)) {
                rememberDockFocus()
                (if (btnInput.visibility == View.VISIBLE) btnInput else btnSettings).requestFocus()
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (isInDock(focused)) {
                    rememberDockFocus()
                    if (event.repeatCount == 0) openDrawer(0)
                    return true
                }
                if (focused === btnInput || focused === btnSettings) {
                    focusDock(dockFocus)
                    return true
                }
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> if (isInDock(focused)) {
                // Keep focus inside the dock at its ends (no escape to the top controls; UP/DOWN still leave).
                val p = dock.getChildAdapterPosition(focused!!)
                val atStart = p == 0 && event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                val atEnd = p == dockAdapter.itemCount - 1 && event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                if (atStart || atEnd) return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun onBack() {
        when {
            menu.isOpen -> menu.close()
            moving != null -> endMove()
            drawer.isOpen -> drawer.close { focusDock(dockFocus) }
            isHomeMode -> focusDock(dockFocus) // as HOME, BACK never leaves the launcher
            else -> finish()                   // standalone: return safely to the stock launcher
        }
    }

    private fun openDrawer(focusIndex: Int) {
        drawer.open(drawerItems(), focusIndex)
    }

    // ------------------------------------------------------------------------------ reorder

    private fun startMove(pkg: String) {
        moving = pkg
        dockAdapter.refreshMarks()
        Toast.makeText(this, R.string.moving_hint, Toast.LENGTH_SHORT).show()
    }

    private fun endMove() {
        if (moving == null) return
        moving = null
        dockAdapter.refreshMarks()
    }

    /** In move mode LEFT/RIGHT carry the tile; OK, UP or DOWN finish. Held keys repeat the move. */
    private fun handleMoveKey(event: KeyEvent): Boolean {
        val pkg = moving ?: return false
        val code = event.keyCode
        val isOk = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
        val isVertical = code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN
        val isHorizontal = code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT
        if (!isOk && !isVertical && !isHorizontal) return false
        if (event.action != KeyEvent.ACTION_DOWN) return true
        if (!isHorizontal) { endMove(); return true }

        val shown = displayedFavourites()
        val moved = Favorites.move(shown, pkg, if (code == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
        val from = shown.indexOf(pkg)
        val to = moved.indexOf(pkg)
        if (from < 0 || from == to) return true
        app.prefs.setFavourites(Favorites.merge(moved, app.prefs.favourites()))
        seenRevision = app.prefs.revision // our own write: the dock is updated in place below
        dockAdapter.move(from, to)
        dock.scrollToPosition(to)
        dockFocus = to
        return true
    }

    // ------------------------------------------------------------------------------ TileHost

    override fun isMarked(item: TileItem): Boolean = item is TileItem.App && item.entry.packageName == moving

    override fun onTileClick(item: TileItem, holder: TileHolder) {
        when (item) {
            is TileItem.AllApps -> { rememberDockFocus(); openDrawer(0) }
            is TileItem.App -> {
                if (drawer.isOpen) { drawer.rememberFocus(); launchedFromDrawer = true } else rememberDockFocus()
                Platform.launchApp(this, item.entry)
            }
        }
    }

    override fun onTileLongPress(item: TileItem, holder: TileHolder) {
        if (menu.isOpen || moving != null) return
        val inDock = holder.itemView.parent === dock
        val position = holder.bindingAdapterPosition
        val restore: () -> Unit = {
            if (inDock) focusDock(position) else drawer.focus(position.coerceAtLeast(0))
        }
        val cover = listOfNotNull(homeContent, drawer.view)
        when (item) {
            is TileItem.AllApps -> menu.show(
                getString(R.string.all_apps),
                listOf(MenuAction(getString(R.string.menu_void_settings)) {
                    restore(); startActivity(Intent(this, SettingsActivity::class.java))
                }),
                cover, restore,
            )
            is TileItem.App -> menu.show(item.entry.label, appActions(item.entry, inDock, position, restore), cover, restore)
        }
    }

    private fun appActions(e: AppEntry, inDock: Boolean, position: Int, restore: () -> Unit): List<MenuAction> {
        val pkg = e.packageName
        val isFavourite = pkg in displayedFavourites()
        val list = ArrayList<MenuAction>()
        if (inDock) list += MenuAction(getString(R.string.menu_move)) { restore(); startMove(pkg) }
        list += if (isFavourite) {
            MenuAction(getString(R.string.menu_remove_favourite)) {
                app.prefs.setFavourites(Favorites.remove(storedFavourites(), pkg))
                refresh()
                if (inDock) focusDock(position) else restore()
            }
        } else {
            MenuAction(getString(R.string.menu_add_favourite)) {
                app.prefs.setFavourites(Favorites.add(storedFavourites(), pkg))
                refresh()
                restore()
            }
        }
        list += MenuAction(getString(R.string.menu_hide)) {
            app.prefs.setHidden(app.prefs.hidden() + pkg)
            refresh()
            if (inDock) focusDock(position)
            else drawer.focus(position.coerceAtMost(drawerItems().size - 1).coerceAtLeast(0))
            Toast.makeText(this, getString(R.string.hidden_toast, e.label), Toast.LENGTH_LONG).show()
        }
        list += MenuAction(getString(R.string.menu_app_info)) { restore(); Platform.openAppInfo(this, pkg) }
        return list
    }

    private companion object {
        const val STATE_DOCK_FOCUS = "dock_focus"
        const val STATE_DRAWER_OPEN = "drawer_open"
        const val STATE_DRAWER_FOCUS = "drawer_focus"
    }
}
