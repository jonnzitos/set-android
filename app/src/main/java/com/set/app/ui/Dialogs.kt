package com.set.app.ui

import android.content.Context
import android.view.LayoutInflater
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.set.app.data.Exercise
import com.set.app.data.WeightEntry
import com.set.app.data.Workout
import com.set.app.databinding.DialogExerciseBinding
import com.set.app.databinding.DialogWeightBinding
import com.set.app.databinding.DialogWorkoutBinding
import com.set.app.domain.Fmt

/** Diálogos de criação/edição usados em várias telas. */
object Dialogs {

    private val dayShort = listOf("Sem dia", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")

    fun workout(
        context: Context,
        existing: Workout?,
        presetDay: Int? = null,
        onSave: (name: String, description: String?, day: Int?) -> Unit
    ) {
        val b = DialogWorkoutBinding.inflate(LayoutInflater.from(context))
        b.nameInput.setText(existing?.name.orEmpty())
        b.descInput.setText(existing?.description.orEmpty())
        var selectedDay: Int? = existing?.dayOfWeek ?: presetDay

        fun refreshChips() {
            val current = selectedDay
            val selectedLabel = if (current == null) dayShort[0] else dayShort[current + 1]
            b.dayContainer.bindChips(dayShort, selectedLabel) { label ->
                selectedDay = if (label == dayShort[0]) null else dayShort.indexOf(label) - 1
                refreshChips()
            }
        }
        refreshChips()

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(if (existing == null) "Novo treino" else "Editar treino")
            .setView(b.root)
            .setPositiveButton("Salvar", null)
            .setNegativeButton("Cancelar", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = b.nameInput.textValue()
                if (name.isBlank()) {
                    b.nameInput.error = "Informe um nome"
                    return@setOnClickListener
                }
                onSave(name, b.descInput.textValue().takeIf { it.isNotBlank() }, selectedDay)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    fun exercise(
        context: Context,
        existing: Exercise?,
        onSave: (name: String, sets: Int, reps: Int, weight: Double) -> Unit
    ) {
        val b = DialogExerciseBinding.inflate(LayoutInflater.from(context))
        b.nameInput.setText(existing?.name.orEmpty())
        b.setsInput.setText((existing?.sets ?: 3).toString())
        b.repsInput.setText((existing?.reps ?: 10).toString())
        b.weightInput.setText(Fmt.weight(existing?.weight ?: 0.0))

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(if (existing == null) "Novo exercício" else "Editar exercício")
            .setView(b.root)
            .setPositiveButton("Salvar", null)
            .setNegativeButton("Cancelar", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = b.nameInput.textValue()
                if (name.isBlank()) {
                    b.nameInput.error = "Informe um nome"
                    return@setOnClickListener
                }
                val sets = (b.setsInput.intOrNull() ?: 3).coerceIn(1, 20)
                val reps = (b.repsInput.intOrNull() ?: 10).coerceIn(1, 200)
                val weight = (b.weightInput.doubleOrNull() ?: 0.0).coerceIn(0.0, 5000.0)
                onSave(name, sets, reps, weight)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    fun weight(
        context: Context,
        existing: WeightEntry?,
        dateLabel: String,
        onSave: (weightKg: Double) -> Unit
    ) {
        val b = DialogWeightBinding.inflate(LayoutInflater.from(context))
        b.weightInput.setText(existing?.let { Fmt.weight(it.weightKg) }.orEmpty())
        b.dateHint.text = dateLabel

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(if (existing == null) "Registrar peso" else "Editar peso")
            .setView(b.root)
            .setPositiveButton("Salvar", null)
            .setNegativeButton("Cancelar", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = b.weightInput.doubleOrNull()
                if (value == null || value !in 20.0..400.0) {
                    b.weightInput.error = "Informe um peso válido (kg)"
                    return@setOnClickListener
                }
                onSave(value)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    fun dayPicker(context: Context, current: Int?, onPick: (Int?) -> Unit) {
        val labels = arrayOf("Sem dia fixo", "Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo")
        val checked = if (current == null) 0 else current + 1
        MaterialAlertDialogBuilder(context)
            .setTitle("Dia da semana")
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                onPick(if (which == 0) null else which - 1)
                dialog.dismiss()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    fun confirm(
        context: Context,
        title: String,
        message: String,
        positive: String = "Excluir",
        onConfirm: () -> Unit
    ) {
        MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(positive) { _, _ -> onConfirm() }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}
