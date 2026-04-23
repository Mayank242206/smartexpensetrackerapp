package com.example.myapplication

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView

class HeatMapAdapter(private var dailyTotals: List<DailyTotal>) :
    RecyclerView.Adapter<HeatMapAdapter.HeatMapViewHolder>() {

    class HeatMapViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cardHeatMap: MaterialCardView = view.findViewById(R.id.cardHeatMap)
        val tvDay: TextView = view.findViewById(R.id.tvDay)
        val tvDailyTotal: TextView = view.findViewById(R.id.tvDailyTotal)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HeatMapViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_heat_map, parent, false)
        return HeatMapViewHolder(view)
    }

    override fun onBindViewHolder(holder: HeatMapViewHolder, position: Int) {
        val item = dailyTotals[position]
        holder.tvDay.text = item.day
        holder.tvDailyTotal.text = "₹${item.total.toInt()}"

        val avg = dailyTotals.map { it.total }.average()
        if (item.total > avg && item.total > 0) {
            holder.cardHeatMap.setCardBackgroundColor(Color.parseColor("#FFEBEE"))
            holder.cardHeatMap.strokeColor = Color.parseColor("#FFCDD2")
            holder.tvDailyTotal.setTextColor(Color.parseColor("#D32F2F"))
        } else {
            holder.cardHeatMap.setCardBackgroundColor(Color.WHITE)
            holder.cardHeatMap.strokeColor = Color.parseColor("#E0E0E0")
            holder.tvDailyTotal.setTextColor(Color.BLACK)
        }
    }

    override fun getItemCount() = dailyTotals.size

    fun updateData(newTotals: List<DailyTotal>) {
        dailyTotals = newTotals
        notifyDataSetChanged()
    }
}
