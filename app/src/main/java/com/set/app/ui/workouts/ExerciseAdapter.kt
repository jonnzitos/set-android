package com.set.app.ui.workouts

import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.set.app.data.Exercise
import com.set.app.databinding.ItemExerciseEditBinding
import com.set.app.domain.Fmt
import com.set.app.ui.doubleOrNull
import com.set.app.ui.intOrNull
import com.set.app.ui.textValue

/**
 * Lista de exercícios do treino com edição inline de séries, repetições e carga.
 * Alterações são gravadas a cada digitação (o banco é local e rápido).
 */
class ExerciseAdapter(
    private val onChanged: (Exercise) -> Unit,
    private val onMenu: (Exercise, View) -> Unit
) : RecyclerView.Adapter<ExerciseAdapter.VH>() {

    private val items = ArrayList<Exercise>()
    private var binding = false
    var itemTouchHelper: ItemTouchHelper? = null

    fun submit(list: List<Exercise>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    fun move(from: Int, to: Int) {
        if (from == to) return
        if (from < to) {
            for (i in from until to) java.util.Collections.swap(items, i, i + 1)
        } else {
            for (i in from downTo to + 1) java.util.Collections.swap(items, i, i - 1)
        }
        notifyItemMoved(from, to)
    }

    fun currentIds(): List<Long> = items.map { it.id }

    inner class VH(val b: ItemExerciseEditBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemExerciseEditBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        val holder = VH(b)

        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (binding) return
                val position = holder.bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return
                val current = items.getOrNull(position) ?: return
                val sets = (b.setsInput.intOrNull() ?: current.sets).coerceIn(1, 99)
                val reps = (b.repsInput.intOrNull() ?: current.reps).coerceIn(1, 999)
                val weightText = b.weightInput.textValue()
                val weight = (if (weightText.isBlank()) 0.0 else b.weightInput.doubleOrNull() ?: current.weight)
                    .coerceIn(0.0, 5000.0)
                val updated = current.copy(sets = sets, reps = reps, weight = weight)
                if (updated != current) {
                    items[position] = updated
                    onChanged(updated)
                }
            }
        }
        b.setsInput.addTextChangedListener(watcher)
        b.repsInput.addTextChangedListener(watcher)
        b.weightInput.addTextChangedListener(watcher)

        b.menuIcon.setOnClickListener {
            val position = holder.bindingAdapterPosition
            if (position != RecyclerView.NO_POSITION) items.getOrNull(position)?.let { onMenu(it, b.menuIcon) }
        }

        b.dragHandle.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) itemTouchHelper?.startDrag(holder)
            false
        }
        return holder
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        binding = true
        holder.b.name.text = item.name
        holder.b.setsInput.setText(item.sets.toString())
        holder.b.repsInput.setText(item.reps.toString())
        holder.b.weightInput.setText(if (item.weight > 0.0) Fmt.weight(item.weight) else "")
        binding = false
    }

    override fun getItemCount(): Int = items.size
}
