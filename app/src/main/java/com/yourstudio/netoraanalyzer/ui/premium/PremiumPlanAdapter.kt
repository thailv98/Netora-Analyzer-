package com.yourstudio.netoraanalyzer.ui.premium

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.PremiumPlan

class PremiumPlanAdapter(
    private var list: List<PremiumPlan>,
    private val onClick: (PremiumPlan) -> Unit
) : RecyclerView.Adapter<PremiumPlanAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val title: TextView = v.findViewById(R.id.txtTitle)
        val price: TextView = v.findViewById(R.id.txtPrice)
        val best: TextView = v.findViewById(R.id.txtBest)
    }

    /** Swaps reference prices for the ones Google Play returned. */
    fun updatePrices(prices: Map<String, String>) {
        list = list.map { it.copy(price = prices[it.id] ?: it.price) }
        notifyItemRangeChanged(0, list.size)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_premium_plan, parent, false)
        return VH(v)
    }

    override fun getItemCount() = list.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val item = list[pos]
        h.title.text = item.title
        h.price.text = item.price
        h.best.visibility = if (item.highlight) View.VISIBLE else View.GONE
        h.itemView.isSelected = item.highlight
        h.itemView.setOnClickListener { onClick(item) }
    }
}
