package com.example.myapplication

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class MonthlyChartAdapter(private var monthlyTotals: List<MonthlyTotal>) :
    RecyclerView.Adapter<MonthlyChartAdapter.ChartViewHolder>() {

    class ChartViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvBarAmount: TextView = view.findViewById(R.id.tvBarAmount)
        val viewBar: View = view.findViewById(R.id.viewBar)
        val tvBarLabel: TextView = view.findViewById(R.id.tvBarLabel)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChartViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_chart_bar, parent, false)
        return ChartViewHolder(view)
    }

    override fun onBindViewHolder(holder: ChartViewHolder, position: Int) {
        val item = monthlyTotals[position]
        holder.tvBarLabel.text = item.month
        holder.tvBarAmount.text = "₹${item.total.toInt()}"

        // Calculate height based on total (max height 150dp)
        val maxTotal = monthlyTotals.maxOfOrNull { it.total } ?: 1.0
        val scale = if (maxTotal > 0) item.total / maxTotal else 0.0
        
        val params = holder.viewBar.layoutParams
        params.height = (scale * 300).toInt().coerceAtLeast(10) // 300px max height
        holder.viewBar.layoutParams = params
    }

    override fun getItemCount() = monthlyTotals.size

    fun updateData(newTotals: List<MonthlyTotal>) {
        monthlyTotals = newTotals
        notifyDataSetChanged()
    }
}
