package com.set.app.ui.session

import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.set.app.databinding.ItemSessionHeaderBinding
import com.set.app.databinding.ItemSessionSetBinding
import com.set.app.domain.Fmt
import com.set.app.ui.doubleOrNull
import com.set.app.ui.intOrNull
import com.set.app.ui.textValue

/** Lista achatada de cabeçalhos de exercício e séries editáveis. */
class SessionAdapter(
    private val onReps: (exercise: Int, set: Int, reps: Int) -> Unit,
    private val onWeight: (exercise: Int, set: Int, weight: Double) -> Unit,
    private val onToggle: (exercise: Int, set: Int) -> Unit,
    private val onAddSet: (exercise: Int) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    sealed class Row {
        data class Header(val exercise: Int, val name: String, val lastInfo: String?) : Row()
        data class SetRow(val exercise: Int, val set: Int) : Row()
    }

    private var rows: List<Row> = emptyList()
    private var draft: List<DraftExercise> = emptyList()
    private var binding = false

    fun submit(newRows: List<Row>, newDraft: List<DraftExercise>) {
        rows = newRows
        draft = newDraft
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int =
        if (rows[position] is Row.Header) TYPE_HEADER else TYPE_SET

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            HeaderVH(ItemSessionHeaderBinding.inflate(inflater, parent, false))
        } else {
            val b = ItemSessionSetBinding.inflate(inflater, parent, false)
            val holder = SetVH(b)
            val watcher = object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    if (binding) return
                    val position = holder.bindingAdapterPosition
                    val row = rows.getOrNull(position) as? Row.SetRow ?: return
                    val exercise = draft.getOrNull(row.exercise) ?: return
                    val set = exercise.sets.getOrNull(row.set) ?: return

                    val reps = b.repsInput.intOrNull()
                    if (reps != null && reps != set.reps) {
                        onReps(row.exercise, row.set, reps.coerceIn(1, 999))
                    }
                    val weightText = b.weightInput.textValue()
                    val weight = if (weightText.isBlank()) 0.0 else b.weightInput.doubleOrNull()
                    if (weight != null && weight != set.weight) {
                        onWeight(row.exercise, row.set, weight.coerceIn(0.0, 5000.0))
                    }
                }
            }
            b.repsInput.addTextChangedListener(watcher)
            b.weightInput.addTextChangedListener(watcher)
            holder
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is Row.Header -> {
                holder as HeaderVH
                holder.b.name.text = row.name
                holder.b.lastInfo.text = row.lastInfo ?: "Sem histórico anterior"
                holder.b.addSet.setOnClickListener { onAddSet(row.exercise) }
            }

            is Row.SetRow -> {
                holder as SetVH
                val exercise = draft.getOrNull(row.exercise) ?: return
                val set = exercise.sets.getOrNull(row.set) ?: return
                binding = true
                holder.b.setNumber.text = (row.set + 1).toString()
                holder.b.repsInput.setText(set.reps.toString())
                holder.b.weightInput.setText(if (set.weight > 0.0) Fmt.weight(set.weight) else "")
                binding = false
                holder.b.checkIcon.isSelected = set.done
                holder.b.checkIcon.setOnClickListener {
                    val current = holder.bindingAdapterPosition
                    val target = rows.getOrNull(current) as? Row.SetRow ?: return@setOnClickListener
                    onToggle(target.exercise, target.set)
                    holder.b.checkIcon.isSelected = !holder.b.checkIcon.isSelected
                }
            }
        }
    }

    override fun getItemCount(): Int = rows.size

    inner class HeaderVH(val b: ItemSessionHeaderBinding) : RecyclerView.ViewHolder(b.root)
    inner class SetVH(val b: ItemSessionSetBinding) : RecyclerView.ViewHolder(b.root)

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_SET = 1
    }
}
