package app.voidtv.launcher.ui.menu

import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewStub
import android.widget.LinearLayout
import android.widget.TextView
import app.voidtv.launcher.R
import app.voidtv.launcher.ui.design.Motion

data class MenuAction(val label: String, val run: () -> Unit)

/**
 * Small modal option list (long-press OK / MENU). Focus is kept inside it by explicit key handling
 * rather than geometric focus search, so it can never leak to the tiles underneath.
 */
class MenuController(private val stub: ViewStub, private val motionProvider: () -> Motion) {

    private var scrim: View? = null
    private lateinit var panel: View
    private lateinit var title: TextView
    private lateinit var items: LinearLayout
    private var onClosed: (() -> Unit)? = null
    private var covered: List<View> = emptyList()
    private val coveredA11y = HashMap<View, Int>()

    val isOpen: Boolean get() = scrim?.visibility == View.VISIBLE && closing.not()
    private var closing = false

    private fun ensure(): View = scrim ?: stub.inflate().also { v ->
        scrim = v
        panel = v.findViewById(R.id.menu_panel)
        title = v.findViewById(R.id.menu_title)
        items = v.findViewById(R.id.menu_items)
    }

    /**
     * @param cover layers underneath, hidden from accessibility while the menu is open.
     * @param onClosed called after any close (action or BACK) — typically restores focus to the anchor.
     */
    fun show(heading: String, actions: List<MenuAction>, cover: List<View>, onClosed: () -> Unit) {
        if (actions.isEmpty()) return
        val v = ensure()
        this.onClosed = onClosed
        closing = false
        title.text = heading
        items.removeAllViews()
        val inflater = LayoutInflater.from(v.context)
        actions.forEach { action ->
            val item = inflater.inflate(R.layout.item_menu, items, false) as TextView
            item.text = action.label
            item.setOnClickListener {
                // Close first so the action can move focus or start an activity freely.
                dismiss(restoreFocus = false)
                action.run()
            }
            items.addView(item)
        }

        covered = cover
        coveredA11y.clear()
        cover.forEach {
            coveredA11y[it] = it.importantForAccessibility
            it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }

        v.visibility = View.VISIBLE
        val m = motionProvider()
        v.animate().cancel(); panel.animate().cancel()
        if (m.enabled) {
            v.alpha = 0f
            panel.scaleX = 0.96f; panel.scaleY = 0.96f
            v.animate().alpha(1f).setDuration(m.menuInMs).setInterpolator(m.interpolator).start()
            panel.animate().scaleX(1f).scaleY(1f).setDuration(m.menuInMs).setInterpolator(m.interpolator).start()
        } else {
            v.alpha = 1f; panel.scaleX = 1f; panel.scaleY = 1f
        }
        items.getChildAt(0).requestFocus()
    }

    /** Closes via BACK: restores focus to the anchor through onClosed. */
    fun close() = dismiss(restoreFocus = true)

    private fun dismiss(restoreFocus: Boolean) {
        val v = scrim ?: return
        if (v.visibility != View.VISIBLE || closing) return
        closing = true
        covered.forEach { it.importantForAccessibility = coveredA11y[it] ?: View.IMPORTANT_FOR_ACCESSIBILITY_AUTO }
        covered = emptyList()
        val done = onClosed
        onClosed = null
        // Hand focus back before the fade so the user never sees an unfocused frame.
        if (restoreFocus) done?.invoke()
        val m = motionProvider()
        v.animate().cancel()
        val finish = {
            v.visibility = View.GONE
            closing = false
            items.removeAllViews()
        }
        if (m.enabled) {
            v.animate().alpha(0f).setDuration(m.menuOutMs).setInterpolator(m.interpolator)
                .withEndAction(finish).start()
        } else finish()
        // The items stop being focusable immediately, so the fade can't hold focus.
        for (i in 0 until items.childCount) items.getChildAt(i).isFocusable = false
        if (!restoreFocus) done?.invoke()
    }

    /** Returns true when the event was consumed by the open menu. */
    fun handleKey(event: KeyEvent, root: ViewGroup): Boolean {
        if (!isOpen) return false
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val focused = root.findFocus()
        val index = (0 until items.childCount).firstOrNull { items.getChildAt(it) === focused } ?: -1
        return when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> { if (index > 0) items.getChildAt(index - 1).requestFocus() else if (index < 0) items.getChildAt(0).requestFocus(); true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { if (index in 0 until items.childCount - 1) items.getChildAt(index + 1).requestFocus() else if (index < 0) items.getChildAt(0).requestFocus(); true }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> true
            KeyEvent.KEYCODE_MENU -> { close(); true }
            else -> false
        }
    }
}
