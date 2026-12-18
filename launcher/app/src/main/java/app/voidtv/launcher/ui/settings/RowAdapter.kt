package app.voidtv.launcher.ui.settings

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import app.voidtv.launcher.R

/** One settings row. [key] must be unique within a page (stable ids keep focus across updates). */
data class Row(
    val key: String,
    val title: String,
    val value: String? = null,
    val marked: Boolean = false,
    /** Optional multi-line explanation shown under the title (wraps; for read-only information rows). */
    val detail: String? = null,
    val onClick: (() -> Unit)? = null,
)

class RowAdapter : RecyclerView.Adapter<RowAdapter.Holder>() {

    var rows: List<Row> = emptyList()
        private set

    init { setHasStableIds(true) }

    fun submit(newRows: List<Row>) {
        rows = newRows
        @Suppress("NotifyDataSetChanged") // pages hold at most a few dozen rows
        notifyDataSetChanged()
    }

    override fun getItemCount() = rows.size
    override fun getItemId(position: Int) = rows[position].key.hashCode().toLong()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_setting, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(rows[position])

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        private val title: TextView = view.findViewById(R.id.row_title)
        private val value: TextView = view.findViewById(R.id.row_value)
        private val mark: View = view.findViewById(R.id.row_mark)
        private val detail: TextView = view.findViewById(R.id.row_detail)

        fun bind(row: Row) {
            title.text = row.title
            value.text = row.value
            value.visibility = if (row.value.isNullOrEmpty()) View.GONE else View.VISIBLE
            mark.visibility = if (row.marked) View.VISIBLE else View.GONE
            detail.text = row.detail
            detail.visibility = if (row.detail.isNullOrEmpty()) View.GONE else View.VISIBLE
            // Info rows stay focusable so they can be read and scrolled to with the D-pad.
            itemView.setOnClickListener(row.onClick?.let { action -> View.OnClickListener { action() } })
            itemView.contentDescription = listOfNotNull(row.title, row.value, row.detail).filter { it.isNotEmpty() }.joinToString(", ")
        }
    }
}
