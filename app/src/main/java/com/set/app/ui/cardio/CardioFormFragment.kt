package com.set.app.ui.cardio

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import com.google.android.material.datepicker.MaterialDatePicker
import com.set.app.R
import com.set.app.data.CardioEntry
import com.set.app.databinding.FragmentCardioFormBinding
import com.set.app.domain.Calories
import com.set.app.domain.Fmt
import com.set.app.domain.Week
import com.set.app.ui.BaseFragment
import com.set.app.ui.Dialogs
import com.set.app.ui.bindChips
import com.set.app.ui.doubleOrNull
import com.set.app.ui.intOrNull
import com.set.app.ui.onValueChanged
import com.set.app.ui.showIf
import com.set.app.ui.textValue
import java.time.Instant
import java.time.ZoneOffset

/** Registro e edição de atividades cardiovasculares, com estimativa de calorias ao vivo. */
class CardioFormFragment : BaseFragment() {

    private var _binding: FragmentCardioFormBinding? = null
    private val binding get() = _binding!!

    private var editingId: Long? = null
    private var selectedType: String = Calories.TYPE_TREADMILL
    private var selectedDate: Long = 0L
    private var bodyWeight: Double = 0.0

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentCardioFormBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        editingId = requireArguments().getLong(ARG_ID).takeIf { it > 0L }
        selectedDate = savedInstanceState?.getLong(KEY_DATE, 0L)?.takeIf { it > 0L } ?: Week.startMillis(Week.today())

        binding.backButton.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
        binding.dateButton.setOnClickListener { pickDate() }
        binding.saveButton.setOnClickListener { save() }
        binding.deleteButton.setOnClickListener { confirmDelete() }
        binding.deleteButton.showIf(editingId != null)

        binding.durationInput.onValueChanged { updatePreview() }
        binding.speedInput.onValueChanged { updatePreview() }
        binding.inclineInput.onValueChanged { updatePreview() }

        updateDateButton()
        renderChips()
        updatePreview()

        bg({
            val profile = repo.profile()
            val entry = editingId?.let { repo.cardio(it) }
            (profile.weightKg ?: 0.0) to entry
        }) { (weight, entry) ->
            bodyWeight = weight
            if (entry != null) {
                selectedType = entry.type
                selectedDate = entry.date
                binding.title.text = "Editar cardio"
                binding.durationInput.setText(Fmt.weight(entry.durationMin))
                entry.speedKmh?.let { binding.speedInput.setText(Fmt.weight(it)) }
                entry.inclinePct?.let { binding.inclineInput.setText(Fmt.weight(it)) }
                entry.distanceKm?.let { binding.distanceInput.setText(Fmt.weight(it)) }
                entry.avgHr?.let { binding.hrInput.setText(it.toString()) }
                entry.notes?.let { binding.notesInput.setText(it) }
                updateDateButton()
                renderChips()
            } else if (editingId != null) {
                toast("Atividade não encontrada")
                requireActivity().onBackPressedDispatcher.onBackPressed()
                return@bg
            }
            updatePreview()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong(KEY_DATE, selectedDate)
        super.onSaveInstanceState(outState)
    }

    private fun needsIncline(type: String): Boolean =
        type == Calories.TYPE_TREADMILL || type == Calories.TYPE_RUN || type == Calories.TYPE_WALK

    private fun renderChips() {
        val b = _binding ?: return
        b.typeChips.bindChips(Calories.TYPES, selectedType) { type ->
            selectedType = type
            b.inclineColumn.showIf(needsIncline(type))
            renderChips()
            updatePreview()
        }
        b.inclineColumn.showIf(needsIncline(selectedType))
    }

    private fun updateDateButton() {
        binding.dateButton.text = Fmt.fullDate(selectedDate)
    }

    private fun updatePreview() {
        val b = _binding ?: return
        val minutes = b.durationInput.doubleOrNull() ?: 0.0
        val speed = b.speedInput.doubleOrNull()
        val incline = b.inclineInput.doubleOrNull()
        val estimate = Calories.cardio(selectedType, minutes, bodyWeight, speed, incline)
        b.kcalPreview.text = if (estimate.valid) "${Fmt.kcal(estimate.kcal)} kcal" else "—"
        b.methodText.text = estimate.method
        b.weightHint.showIf(bodyWeight <= 0.0)
    }

    private fun pickDate() {
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText("Data da atividade")
            .setSelection(Week.dateOf(selectedDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            .build()
        picker.addOnPositiveButtonClickListener { selection ->
            val date = Instant.ofEpochMilli(selection).atZone(ZoneOffset.UTC).toLocalDate()
            selectedDate = Week.startMillis(date)
            updateDateButton()
        }
        picker.show(childFragmentManager, "date_picker")
    }

    private fun save() {
        val b = _binding ?: return
        val minutes = b.durationInput.doubleOrNull()
        if (minutes == null || minutes <= 0.0) {
            toast("Informe a duração em minutos")
            return
        }
        if (bodyWeight <= 0.0) {
            toast("Cadastre seu peso no perfil para estimar as calorias")
            return
        }
        val speed = b.speedInput.doubleOrNull()
        val incline = if (needsIncline(selectedType)) b.inclineInput.doubleOrNull() else null
        val estimate = Calories.cardio(selectedType, minutes, bodyWeight, speed, incline)
        if (!estimate.valid) {
            toast(estimate.method)
            return
        }
        val distance = b.distanceInput.doubleOrNull()
            ?: if (speed != null && speed > 0.0 && needsIncline(selectedType)) speed * minutes / 60.0 else null

        val entry = CardioEntry(
            id = editingId ?: 0L,
            type = selectedType,
            date = selectedDate,
            durationMin = minutes,
            speedKmh = speed,
            inclinePct = incline,
            distanceKm = distance,
            avgHr = b.hrInput.intOrNull(),
            calories = estimate.kcal,
            notes = b.notesInput.textValue().takeIf { it.isNotBlank() }
        )

        binding.saveButton.isEnabled = false
        bg({
            if (editingId == null) {
                repo.createCardio(entry)
            } else {
                repo.updateCardio(entry)
                entry.id
            }
        }) {
            toast(if (editingId == null) "Cardio registrado" else "Cardio atualizado")
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun confirmDelete() {
        val id = editingId ?: return
        Dialogs.confirm(requireContext(), "Excluir atividade", "Este registro de cardio será removido permanentemente.", "Excluir") {
            write({ repo.deleteCardio(id) }) {
                requireActivity().onBackPressedDispatcher.onBackPressed()
            }
        }
    }

    companion object {
        private const val ARG_ID = "cardio_id"
        private const val KEY_DATE = "selected_date"

        fun newInstance(entryId: Long?): CardioFormFragment = CardioFormFragment().apply {
            arguments = bundleOf(ARG_ID to (entryId ?: 0L))
        }
    }
}
