package app.voidtv.launcher.ui.drawer

import android.view.View
import android.view.ViewGroup
import android.view.ViewStub
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.voidtv.launcher.R
import app.voidtv.launcher.ui.tile.LabelMode
import app.voidtv.launcher.ui.tile.TileAdapter
import app.voidtv.launcher.ui.tile.TileHost
import app.voidtv.launcher.ui.tile.TileItem
import app.voidtv.launcher.ui.tile.TileLook

/**
 * The full application grid, layered over the home screen inside the same activity: opening it costs
 * no activity launch. Inflated on first use only.
 */
class DrawerController(
    private val stub: ViewStub,
    private val host: TileHost,
    private val homeContent: ViewGroup,
    /** Drawer tiles follow the tile style and accent; labels are always shown and size stays regular. */
    val look: TileLook = TileLook(labels = LabelMode.ALWAYS),
) {
    private var root: View? = null
    private var grid: RecyclerView? = null
    private var adapter: TileAdapter? = null
    var lastFocused = 0
        private set

    val isOpen: Boolean get() = root?.visibility == View.VISIBLE
    val view: View? get() = root

    private fun ensure(): View = root ?: stub.inflate().also { v ->
        v.visibility = View.GONE // inflated hidden; open() shows it
        root = v
        val g: RecyclerView = v.findViewById(R.id.drawer_grid)
        val columns = v.resources.getInteger(R.integer.drawer_columns)
        g.layoutManager = GridLayoutManager(v.context, columns)
        g.itemAnimator = null // no implicit change animations; focus motion is ours
        g.setHasFixedSize(true)
        val a = TileAdapter(host, look)
        g.adapter = a
        grid = g
        adapter = a
    }

    /** Inflate ahead of time (idle), so the first open costs no inflation. */
    fun prepare() { ensure() }

    /** Close without animation (activity going to the background). */
    fun closeNow() {
        val v = root ?: return
        if (v.visibility != View.VISIBLE) return
        v.animate().cancel()
        v.visibility = View.GONE
        lastFocused = 0
    }

    fun restyle() { adapter?.restyle() }

    fun submit(items: List<TileItem>) {
        adapter?.submit(items)
    }

    fun open(items: List<TileItem>, focusIndex: Int = 0) {
        val v = ensure()
        adapter?.submit(items)
        // The home layer must not take focus or be read by accessibility while covered.
        homeContent.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        homeContent.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        v.visibility = View.VISIBLE
        val m = host.motion
        v.animate().cancel()
        if (m.enabled) {
            v.alpha = 0f
            v.translationY = v.resources.displayMetrics.density * 24f
            v.animate().alpha(1f).translationY(0f).setDuration(m.drawerMs).setInterpolator(m.interpolator).start()
        } else {
            v.alpha = 1f; v.translationY = 0f
        }
        focus(focusIndex.coerceIn(0, maxOf(0, items.size - 1)))
    }

    fun close(onClosed: () -> Unit) {
        val v = root ?: return onClosed()
        rememberFocus()
        homeContent.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        homeContent.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        val m = host.motion
        v.animate().cancel()
        if (m.enabled) {
            v.animate().alpha(0f).setDuration(m.menuOutMs).setInterpolator(m.interpolator)
                .withEndAction { v.visibility = View.GONE }.start()
        } else {
            v.visibility = View.GONE
        }
        onClosed()
    }

    fun rememberFocus() {
        val g = grid ?: return
        val f = g.focusedChild ?: return
        lastFocused = g.getChildAdapterPosition(f).coerceAtLeast(0)
    }

    fun focus(index: Int) {
        val g = grid ?: return
        g.scrollToPosition(index)
        g.post {
            val v = g.findViewHolderForAdapterPosition(index)?.itemView
            (v ?: g.getChildAt(0))?.requestFocus()
        }
    }

    fun focusedIndex(): Int {
        val g = grid ?: return -1
        val f = g.focusedChild ?: return -1
        return g.getChildAdapterPosition(f)
    }

    fun columns(): Int = (grid?.layoutManager as? GridLayoutManager)?.spanCount ?: 1
}
