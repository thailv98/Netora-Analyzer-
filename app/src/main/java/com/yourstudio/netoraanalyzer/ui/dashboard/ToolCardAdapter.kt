package com.yourstudio.netoraanalyzer.ui.dashboard

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.model.ToolType

class ToolCardAdapter(
    private val onClick: (ToolType) -> Unit
) : RecyclerView.Adapter<ToolCardAdapter.VH>() {

    private val tools = ToolType.entries

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.imgTool)
        val title: TextView = v.findViewById(R.id.txtToolTitle)
        val tagline: TextView = v.findViewById(R.id.txtToolTagline)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(
        LayoutInflater.from(parent.context).inflate(R.layout.item_tool_card, parent, false)
    )

    override fun getItemCount() = tools.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val tool = tools[pos]
        h.icon.setImageResource(tool.icon)
        h.title.setText(tool.title)
        h.tagline.setText(tool.tagline)
        h.itemView.setOnClickListener { onClick(tool) }
    }
}
