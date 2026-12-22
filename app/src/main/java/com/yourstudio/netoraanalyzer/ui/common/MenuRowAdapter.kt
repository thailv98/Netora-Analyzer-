package com.yourstudio.netoraanalyzer.ui.common

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.yourstudio.netoraanalyzer.R

/** Icon + title + subtitle rows, shared by the dashboard, settings, tools and history lists. */
class MenuRowAdapter(
    private var rows: List<MenuRow> = emptyList()
) : RecyclerView.Adapter<MenuRowAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.imgIcon)
        val title: TextView = v.findViewById(R.id.txtTitle)
        val subtitle: TextView = v.findViewById(R.id.txtSubtitle)
        val badge: TextView = v.findViewById(R.id.txtBadge)
        val chevron: View = v.findViewById(R.id.imgChevron)
    }

    @Suppress("NotifyDataSetChanged") // Short lists that are always replaced as a whole.
    fun submit(newRows: List<MenuRow>) {
        rows = newRows
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(
        LayoutInflater.from(parent.context).inflate(R.layout.item_menu_row, parent, false)
    )

    override fun getItemCount() = rows.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val row = rows[pos]
        h.icon.setImageResource(row.icon)
        h.title.text = row.title
        h.subtitle.text = row.subtitle
        h.badge.text = row.badge
        h.badge.isVisible = row.badge != null
        h.chevron.isVisible = row.onClick != null && row.badge == null
        h.itemView.setOnClickListener(row.onClick?.let { action -> View.OnClickListener { action() } })
        h.itemView.isClickable = row.onClick != null
    }
}
