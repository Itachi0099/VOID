package app.voidtv.launcher

import android.graphics.Rect
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.voidtv.launcher.core.DockPosition
import app.voidtv.launcher.core.LabelVisibility
import app.voidtv.launcher.core.PreferenceRepository
import app.voidtv.launcher.core.TileSize
import app.voidtv.launcher.core.TileStyle
import app.voidtv.launcher.ui.home.HomeActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Every dock configuration (style × size × labels × position) launches, keeps the focused tile unclipped,
 * keeps regular/compact docks inside the safe area, and honours the label setting.
 */
@RunWith(AndroidJUnit4::class)
class DockConfigurationTest {

    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext

    private class Geometry(val dockBottom: Int, val labelsGone: Boolean)

    private fun launch(style: TileStyle, size: TileSize, labels: LabelVisibility, position: DockPosition): Geometry {
        ctx.getSharedPreferences("void_prefs", 0).edit().clear()
            .putString(PreferenceRepository.K_TILE_STYLE, style.name)
            .putString(PreferenceRepository.K_TILE_SIZE, size.name)
            .putString(PreferenceRepository.K_LABELS, labels.name)
            .putString(PreferenceRepository.K_DOCK_POSITION, position.name)
            .commit()
        val scenario = ActivityScenario.launch(HomeActivity::class.java)
        try {
            instr.waitForIdleSync(); Thread.sleep(600); instr.waitForIdleSync()
            var g: Geometry? = null
            scenario.onActivity { a ->
                val what = "$style/$size/$labels/$position"
                val dock = a.findViewById<RecyclerView>(R.id.dock)
                assertTrue("$what: dock empty", dock.childCount > 0)
                val res = a.resources
                val safeH = res.getDimensionPixelSize(R.dimen.safe_h)
                val safeBottom = res.getDimensionPixelSize(R.dimen.safe_bottom)
                val screenW = a.window.decorView.width
                val screenH = a.window.decorView.height
                val dockLoc = IntArray(2).also { dock.getLocationOnScreen(it) }

                // Focused tile: scaled, and not clipped by any parent.
                val focused = a.currentFocus
                assertTrue("$what: focus not in dock", focused != null && focused.parent === dock)
                val card = focused!!.findViewById<View>(R.id.tile_card)
                val visible = Rect()
                assertTrue(card.getGlobalVisibleRect(visible))
                val expectW = card.width * card.scaleX
                val expectH = card.height * card.scaleY
                assertTrue("$what: focused tile not scaled", card.scaleX > 1f)
                assertTrue("$what: focused tile clipped ${visible.width()} < $expectW", visible.width() >= expectW - 2)
                assertTrue("$what: focused tile clipped ${visible.height()} < $expectH", visible.height() >= expectH - 2)

                var labelsGone = true
                for (i in 0 until dock.childCount) {
                    val item = dock.getChildAt(i)
                    val c = item.findViewById<View>(R.id.tile_card)
                    val label = item.findViewById<View>(R.id.tile_label)
                    if (label.visibility != View.GONE) labelsGone = false
                    val left = dockLoc[0] + item.left + c.left
                    val right = left + c.width
                    if (size != TileSize.LARGE) {
                        // Regular and compact: every tile (six at most on the emulator) inside the horizontal safe area.
                        assertTrue("$what: tile $i left $left < $safeH", left >= safeH - 1)
                        assertTrue("$what: tile $i right $right > ${screenW - safeH}", right <= screenW - safeH + 1)
                    }
                    val bottom = dockLoc[1] + item.top + (if (label.visibility == View.VISIBLE) label.bottom else c.bottom)
                    assertTrue("$what: tile $i bottom $bottom past safe area", bottom <= screenH - safeBottom + 1)
                    if (labels == LabelVisibility.ALWAYS && item !== focused) assertEquals("$what: label hidden", 1f, label.alpha, 0.01f)
                }
                assertEquals("$what: label visibility", labels == LabelVisibility.NEVER, labelsGone)
                g = Geometry(dockLoc[1] + dock.height, labelsGone)
            }
            return g!!
        } finally {
            scenario.close()
        }
    }

    @Test fun everyConfiguration() {
        for (size in TileSize.entries) for (labels in LabelVisibility.entries) {
            val styles = TileStyle.entries
            val style = styles[(size.ordinal + labels.ordinal) % styles.size] // every style is covered, geometry is style-independent
            val bottom = launch(style, size, labels, DockPosition.BOTTOM)
            val middle = launch(style, size, labels, DockPosition.MIDDLE)
            assertTrue("$size/$labels: middle dock not above bottom dock", middle.dockBottom < bottom.dockBottom)
        }
    }

    @Test fun sixRegularTilesFitTheSafeAreaExactly() {
        val res = ctx.resources
        val tile = res.getDimension(R.dimen.tile_w) + 2 * res.getDimension(R.dimen.tile_gap_half)
        val inner = res.displayMetrics.widthPixels - 2 * res.getDimension(R.dimen.safe_h)
        assertTrue("6 × $tile > $inner", 6 * tile <= inner + 1)
    }
}
