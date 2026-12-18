package app.voidtv.launcher.ui.tile

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import app.voidtv.launcher.R
import app.voidtv.launcher.core.AppEntry
import app.voidtv.launcher.core.ArtworkStyle
import app.voidtv.launcher.core.TileStyle
import app.voidtv.launcher.ui.art.Art
import app.voidtv.launcher.ui.art.ArtworkCache
import app.voidtv.launcher.ui.design.Motion
import app.voidtv.launcher.ui.design.VoidColors
import app.voidtv.launcher.ui.icons.LineIconView

sealed class TileItem {
    abstract val id: Long
    data class App(val entry: AppEntry) : TileItem() {
        override val id: Long get() = entry.packageName.hashCode().toLong() shl 1
    }
    data object AllApps : TileItem() {
        override val id: Long get() = 1L
    }
}

/** What a screen hosting tiles provides. */
interface TileHost {
    val motion: Motion
    val artStyle: ArtworkStyle
    val artwork: ArtworkCache
    fun onTileClick(item: TileItem, holder: TileHolder)
    fun onTileLongPress(item: TileItem, holder: TileHolder) {}
    fun onTileFocused(item: TileItem, holder: TileHolder) {}
    fun isMarked(item: TileItem): Boolean = false
}

/** ON_FOCUS: label fades in with focus. ALWAYS: visible, brightens on focus. NEVER: no label row. */
enum class LabelMode { ON_FOCUS, ALWAYS, NEVER }

/** Appearance shared by all tiles of one adapter. Change it, then rebind (TileAdapter.restyle). */
class TileLook(
    var style: TileStyle = TileStyle.TRANSPARENT,
    var scale: Float = 1f,
    var labels: LabelMode = LabelMode.ON_FOCUS,
    var accent: Boolean = true,
)

/** Tile and artwork sizes in px for a style and scale; shared by binding and prewarming so cache keys agree. */
object TileMetrics {
    fun artSize(res: android.content.res.Resources, style: ArtworkStyle, scale: Float): Pair<Int, Int> {
        val (w, h) = if (style == ArtworkStyle.MONOCHROME) R.dimen.tile_logo_w to R.dimen.tile_logo_h
        else R.dimen.tile_w to R.dimen.tile_h
        return px(res, w, scale) to px(res, h, scale)
    }

    fun px(res: android.content.res.Resources, dimen: Int, scale: Float): Int =
        (res.getDimension(dimen) * scale + 0.5f).toInt()
}

class TileHolder(view: View, private val host: TileHost, private val look: TileLook) :
    RecyclerView.ViewHolder(view) {

    val card: TileCardView = view.findViewById(R.id.tile_card)
    private val label: TextView = view.findViewById(R.id.tile_label)
    private val fallback: TextView = view.findViewById(R.id.tile_fallback)
    private val glyph: LineIconView = view.findViewById(R.id.tile_glyph)
    private val mark: View = view.findViewById(R.id.tile_mark)

    var item: TileItem? = null
        private set
    private var artKey: String? = null
    private val focus = FocusAnimator(::applyFocus)

    private val res = view.resources
    private var appliedScale = -1f

    init {
        view.setOnFocusChangeListener { _, has ->
            focus.animateTo(if (has) 1f else 0f, host.motion)
            if (has) item?.let { host.onTileFocused(it, this) }
        }
        view.setOnClickListener { item?.let { host.onTileClick(it, this) } }
        view.setOnLongClickListener { item?.let { host.onTileLongPress(it, this) }; item != null }
    }

    /** Applies the shared [TileLook]; size changes only touch layout params when the scale actually changed. */
    private fun applyLook() {
        val s = look.scale
        if (s != appliedScale) {
            appliedScale = s
            val w = TileMetrics.px(res, R.dimen.tile_w, s)
            card.layoutParams = card.layoutParams.apply { width = w; height = TileMetrics.px(res, R.dimen.tile_h, s) }
            label.layoutParams = label.layoutParams.apply { width = w }
            val g = TileMetrics.px(res, R.dimen.tile_glyph, s)
            glyph.layoutParams = glyph.layoutParams.apply { width = g; height = g }
        }
        card.tileStyle = look.style
        card.quiet = host.artStyle == ArtworkStyle.QUIET
        label.visibility = if (look.labels == LabelMode.NEVER) View.GONE else View.VISIBLE
        mark.setBackgroundColor(if (look.accent) VoidColors.ACCENT else VoidColors.TEXT)
    }

    fun bind(newItem: TileItem) {
        item = newItem
        applyLook()
        when (newItem) {
            is TileItem.AllApps -> {
                val text = res.getString(R.string.all_apps)
                label.text = text
                itemView.contentDescription = text
                artKey = null
                card.setArt(Art.None)
                fallback.visibility = View.GONE
                glyph.visibility = View.VISIBLE
            }
            is TileItem.App -> {
                val e = newItem.entry
                label.text = e.label
                itemView.contentDescription = e.label
                glyph.visibility = View.GONE
                fallback.text = monogram(e.label) // the full name is already the label below
                val style = host.artStyle
                val (w, h) = TileMetrics.artSize(res, style, look.scale)
                val key = host.artwork.key(e, style, w, h)
                artKey = key
                val cached = host.artwork.peek(key)
                if (cached != null) showArt(cached) else {
                    card.setArt(Art.None)
                    fallback.visibility = View.INVISIBLE // reserve, avoid flashing text before art loads
                    host.artwork.load(e, style, w, h) { art -> if (artKey == key) showArt(art) }
                }
            }
        }
        mark.visibility = if (host.isMarked(newItem)) View.VISIBLE else View.INVISIBLE
        focus.snapTo(if (itemView.hasFocus()) 1f else 0f)
    }

    fun refreshMark() {
        item?.let { mark.visibility = if (host.isMarked(it)) View.VISIBLE else View.INVISIBLE }
    }

    private fun showArt(art: Art) {
        card.setArt(art)
        fallback.visibility = if (art is Art.None) View.VISIBLE else View.GONE
    }

    private fun applyFocus(f: Float) {
        val m = host.motion
        val s = 1f + (m.focusScale - 1f) * f
        card.scaleX = s
        card.scaleY = s
        // Colour leads scale slightly (colour token 120 ms vs focus/scale 140 ms).
        val c = if (f >= 1f || m.colorMs >= m.focusMs) f else (f * m.focusMs / m.colorMs).coerceAtMost(1f)
        card.setFocusFraction(c)
        glyph.focusFraction = c
        glyph.tint = VoidColors.blend(VoidColors.SYMBOL_REST, VoidColors.ON_FOCUSED, c)
        fallback.setTextColor(VoidColors.blend(VoidColors.SYMBOL_REST, VoidColors.ON_FOCUSED, c))
        when (look.labels) {
            LabelMode.ON_FOCUS -> { label.alpha = f; label.setTextColor(VoidColors.TEXT) }
            LabelMode.ALWAYS -> { label.alpha = 1f; label.setTextColor(VoidColors.blend(VoidColors.TEXT_SECONDARY, VoidColors.TEXT, f)) }
            LabelMode.NEVER -> Unit
        }
    }
}

/** "Sony LIV" → "SL", "JioHotstar" → "J". */
internal fun monogram(label: String): String =
    label.split(' ', '-', '_').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
        .ifEmpty { "?" }

class TileAdapter(private val host: TileHost, val look: TileLook) :
    RecyclerView.Adapter<TileHolder>() {

    private companion object { val PAYLOAD_MARK = Any() }

    var items: List<TileItem> = emptyList()
        private set

    init { setHasStableIds(true) }

    fun submit(newItems: List<TileItem>) {
        if (newItems == items) return
        items = newItems
        @Suppress("NotifyDataSetChanged") // ≤ a few dozen items; stable ids keep focus
        notifyDataSetChanged()
    }

    /** Moves one item, keeping its view (and therefore focus) attached. */
    fun move(from: Int, to: Int) {
        if (from == to || from !in items.indices || to !in items.indices) return
        items = items.toMutableList().apply { add(to, removeAt(from)) }
        notifyItemMoved(from, to)
    }

    /** Re-applies [look] and artwork to every bound tile (appearance settings changed). */
    fun restyle() = notifyItemRangeChanged(0, items.size)

    fun refreshMarks() = notifyItemRangeChanged(0, items.size, PAYLOAD_MARK)

    override fun onBindViewHolder(holder: TileHolder, position: Int, payloads: MutableList<Any>) {
        if (payloads.isNotEmpty() && payloads.all { it === PAYLOAD_MARK }) holder.refreshMark()
        else holder.bind(items[position])
    }

    override fun getItemCount() = items.size
    override fun getItemId(position: Int) = items[position].id

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TileHolder {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_tile, parent, false)
        return TileHolder(v, host, look)
    }

    override fun onBindViewHolder(holder: TileHolder, position: Int) = holder.bind(items[position])
}
