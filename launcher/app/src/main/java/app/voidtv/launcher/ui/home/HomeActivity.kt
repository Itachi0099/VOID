package app.voidtv.launcher.ui.home

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewStub
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.voidtv.launcher.R
import app.voidtv.launcher.VoidApp
import app.voidtv.launcher.core.AppCatalog
import app.voidtv.launcher.core.ArtworkStyle
import app.voidtv.launcher.core.Favorites
import app.voidtv.launcher.core.VoidSettings
import app.voidtv.launcher.platform.Platform
import app.voidtv.launcher.ui.art.ArtworkCache
import app.voidtv.launcher.ui.design.Motion
import app.voidtv.launcher.ui.dot.DotMatrixView
import app.voidtv.launcher.ui.drawer.DrawerController
import app.voidtv.launcher.ui.icons.LineIconView
import app.voidtv.launcher.ui.tile.FocusAnimator
import app.voidtv.launcher.ui.tile.LabelMode
import app.voidtv.launcher.ui.tile.TileAdapter
import app.voidtv.launcher.ui.tile.TileHolder
import app.voidtv.launcher.ui.tile.TileHost
import app.voidtv.launcher.ui.tile.TileItem

/**
 * VOID home: wordmark, top controls, clock/date, favourites dock, and the drawer layer.
 *
 * Runs as an ordinary app in this build (no HOME intent filter). BACK on the home layer finishes the
 * activity, which returns to the stock launcher — the safe exit while VOID is being evaluated.
 */
class HomeActivity : Activity(), TileHost {

    private val app get() = application as VoidApp

    private lateinit var homeContent: ViewGroup
    private lateinit var dock: RecyclerView
    private lateinit var dockAdapter: TileAdapter
    private lateinit var btnInput: LineIconView
    private lateinit var btnSettings: LineIconView
    private lateinit var clock: ClockController
    private lateinit var drawer: DrawerController

    private var settings = VoidSettings()
    override var motion: Motion = Motion.from(settings); private set
    override val artStyle: ArtworkStyle get() = settings.artwork
    override val artwork: ArtworkCache get() = app.artwork

    private var seenRevision = -1L
    private var appsDirty = true
    private var dockFocus = 0
    private val packageListener: (String?) -> Unit = { pkg ->
        pkg?.let { app.artwork.invalidate(it) }
        appsDirty = true
        if (hasWindowFocus() || !isFinishing) refresh()
    }

    /** True when started as the HOME activity (future builds). BACK must then never exit. */
    private val isHomeMode: Boolean get() = intent?.hasCategory(Intent.CATEGORY_HOME) == true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)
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

        setupTopButton(btnSettings) { Platform.openSystemSettings(this) }
        setupTopButton(btnInput) { Platform.inputsIntent(this)?.let { Platform.start(this, it) } }
        btnInput.visibility = if (Platform.inputsIntent(this) != null) View.VISIBLE else View.GONE

        dockFocus = savedInstanceState?.getInt(STATE_DOCK_FOCUS) ?: 0
        app.apps.addListener(packageListener)
        refresh()
        if (savedInstanceState?.getBoolean(STATE_DRAWER_OPEN) == true) {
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
        if (!drawer.isOpen && currentFocus == null) focusDock(dockFocus)
    }

    override fun onPause() {
        super.onPause()
        rememberDockFocus()
    }

    override fun onStop() {
        super.onStop()
        clock.stop()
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
            settings = prefs.settings()
            motion = Motion.from(settings)
            clock.apply(settings)
            dockAdapter.notifyItemRangeChanged(0, dockAdapter.itemCount)
            appsDirty = true
        }
        if (!appsDirty) return
        appsDirty = false
        dockAdapter.submit(dockItems())
        if (drawer.isOpen) drawer.submit(drawerItems())
    }

    private fun dockItems(): List<TileItem> {
        val installed = app.apps.installedPackages()
        val hidden = app.prefs.hidden()
        val favs = Favorites.displayed(app.prefs.favourites(), installed, hidden)
        return favs.mapNotNull { pkg -> app.apps.find(pkg)?.let { TileItem.App(it) } } + TileItem.AllApps
    }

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
        if (event.action != KeyEvent.ACTION_DOWN || drawer.isOpen) return super.dispatchKeyEvent(event)

        val focused = currentFocus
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
                // Keep focus inside the dock at its ends (no escape to the top controls, no trap either:
                // UP/DOWN still leave the row).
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
            drawer.isOpen -> drawer.close { focusDock(dockFocus) }
            isHomeMode -> focusDock(dockFocus) // as HOME, BACK never leaves the launcher
            else -> finish()                   // standalone: return safely to the stock launcher
        }
    }

    private fun openDrawer(focusIndex: Int) {
        drawer.open(drawerItems(), focusIndex)
    }

    // ------------------------------------------------------------------------------ TileHost

    override fun onTileClick(item: TileItem, holder: TileHolder) {
        when (item) {
            is TileItem.AllApps -> { rememberDockFocus(); openDrawer(0) }
            is TileItem.App -> {
                if (drawer.isOpen) drawer.rememberFocus() else rememberDockFocus()
                Platform.launchApp(this, item.entry)
            }
        }
    }

    private companion object {
        const val STATE_DOCK_FOCUS = "dock_focus"
        const val STATE_DRAWER_OPEN = "drawer_open"
        const val STATE_DRAWER_FOCUS = "drawer_focus"
    }
}
