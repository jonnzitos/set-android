package com.set.app.ui.cardio

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.set.app.data.CardioEntry
import com.set.app.databinding.ItemCardioBinding
import com.set.app.domain.Fmt

class CardioAdapter(
    private val onClick: (CardioEntry) -> Unit
) : RecyclerView.Adapter<CardioAdapter.VH>() {

    private val items = ArrayList<CardioEntry>()

    fun submit(list: List<CardioEntry>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    inner class VH(val b: ItemCardioBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemCardioBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val entry = items[position]
        holder.b.type.text = entry.type
        holder.b.details.text = buildDetails(entry)
        holder.b.kcal.text = "${Fmt.kcal(entry.calories)} kcal"
        holder.b.date.text = Fmt.shortDate(entry.date)
        holder.b.root.setOnClickListener { onClick(entry) }
    }

    override fun getItemCount(): Int = items.size

    companion object {
        fun buildDetails(entry: CardioEntry): String {
            val parts = ArrayList<String>()
            parts.add(Fmt.duration(entry.durationMin.toInt()))
            entry.speedKmh?.takeIf { it > 0 }?.let { parts.add("${Fmt.weight(it)} km/h") }
            entry.inclinePct?.takeIf { it > 0 }?.let { parts.add("${Fmt.weight(it)}%") }
            entry.distanceKm?.takeIf { it > 0 }?.let { parts.add("${Fmt.weight(it)} km") }
            entry.avgHr?.takeIf { it > 0 }?.let { parts.add("${it} bpm") }
            return parts.joinToString(" · ")
        }
    }
}
