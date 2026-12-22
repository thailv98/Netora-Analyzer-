package com.yourstudio.netoraanalyzer.ui.premium

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.PremiumPlan
import com.yourstudio.netoraanalyzer.base.PremiumPlans

/** Shows the plans Google Play sells, at the prices it returned. */
class PremiumPlanAdapter(
    private val onClick: (PremiumPlan) -> Unit
) : RecyclerView.Adapter<PremiumPlanAdapter.VH>() {

    private var plans = emptyList<Pair<PremiumPlan, String>>()

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val title: TextView = v.findViewById(R.id.txtTitle)
        val price: TextView = v.findViewById(R.id.txtPrice)
        val best: View = v.findViewById(R.id.txtBest)
    }

    @Suppress("NotifyDataSetChanged") // A handful of rows that change together.
    fun submit(prices: Map<String, String>) {
        plans = PremiumPlans.ALL.mapNotNull { plan -> prices[plan.id]?.let { plan to it } }
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(
        LayoutInflater.from(parent.context).inflate(R.layout.item_premium_plan, parent, false)
    )

    override fun getItemCount() = plans.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val (plan, price) = plans[pos]
        h.title.setText(plan.title)
        h.price.text = price
        h.best.isVisible = plan.highlight
        h.itemView.isSelected = plan.highlight
        h.itemView.setOnClickListener { onClick(plan) }
    }
}
