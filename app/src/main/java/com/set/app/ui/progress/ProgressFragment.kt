package com.set.app.ui.progress

import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.set.app.R
import com.set.app.data.SetPoint
import com.set.app.data.WeightEntry
import com.set.app.databinding.FragmentProgressBinding
import com.set.app.domain.Fmt
import com.set.app.domain.OneRm
import com.set.app.domain.Week
import com.set.app.ui.BaseFragment
import com.set.app.ui.common.BarChartView
import com.set.app.ui.common.LineChartView
import com.set.app.ui.dp

class ProgressFragment : BaseFragment() {

    private var _binding: FragmentProgressBinding? = null
    private val binding get() = _binding!!
    private var selectedExercise: String? = null
    private var exerciseNames: List<String> = emptyList()

    private data class ProgressData(
        val names: List<String>,
        val selected: String?,
        val points: List<SetPoint>,
        val weightLog: List<WeightEntry>,
        val weekVolume: List<Pair<String, Double>>,
        val weekCardio: List<Pair<String, Double>>,
        val cardioTotal: Double
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentProgressBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.backButton.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
        binding.exerciseButton.setOnClickListener { pickExercise() }
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) load()
    }

    private fun load() {
        bg({
            val names = repo.exerciseNames()
            val selected = selectedExercise?.let { current -> names.firstOrNull { it.equals(current, true) } }
                ?: names.firstOrNull()
            val points = selected?.let { repo.exercisePoints(it) } ?: emptyList()
            val weightLog = repo.weightLog().sortedBy { it.recordedAt }

            val currentWeek = Week.startOfWeek()
            val weeks = (7 downTo 0).map { currentWeek.minusWeeks(it.toLong()) }
            val from = Week.startMillis(weeks.first())
            val to = Week.startMillis(currentWeek.plusDays(7))
            val sessions = repo.sessionsBetween(from, to)
            val cardio = repo.cardioBetween(from, to)

            val weekVolume = weeks.map { week ->
                val start = Week.startMillis(week)
                val end = Week.startMillis(week.plusDays(7))
                Fmt.dayMonth(week) to sessions.filter { it.finishedAt in start until end }.sumOf { it.totalVolume }
            }
            val weekCardio = weeks.map { week ->
                val start = Week.startMillis(week)
                val end = Week.startMillis(week.plusDays(7))
                Fmt.dayMonth(week) to cardio.filter { it.date in start until end }.sumOf { it.calories }
            }

            ProgressData(
                names = names,
                selected = selected,
                points = points,
                weightLog = weightLog,
                weekVolume = weekVolume,
                weekCardio = weekCardio,
                cardioTotal = cardio.sumOf { it.calories }
            )
        }) { render(it) }
    }

    private fun render(data: ProgressData) {
        val b = _binding ?: return
        exerciseNames = data.names
        selectedExercise = data.selected
        b.exerciseButton.text = data.selected ?: "Nenhum exercício registrado"

        // Carga por exercício
        val bySession = data.points.groupBy { it.sessionId }.values.sortedBy { it.first().finishedAt }
        b.loadChart.setPoints(bySession.map { list ->
            LineChartView.Point(Fmt.shortDate(list.first().finishedAt), list.maxOf { it.weight })
        })
        b.loadChart.setEmptyText("Registre sessões deste exercício para ver a evolução")

        if (bySession.isEmpty()) {
            b.prWeight.text = "—"
            b.prOneRm.text = "—"
            b.prVolume.text = "—"
        } else {
            b.prWeight.text = "${Fmt.weight(bySession.maxOf { s -> s.maxOf { it.weight } })} kg"
            b.prOneRm.text = "${Fmt.weight(bySession.maxOf { s -> s.maxOf { OneRm.epley(it.weight, it.reps) } })} kg"
            b.prVolume.text = "${Fmt.kcal(bySession.maxOf { s -> s.sumOf { it.reps * it.weight } })} kg"
        }

        b.loadHistory.removeAllViews()
        val dim = ContextCompat.getColor(requireContext(), R.color.textDim)
        bySession.reversed().take(5).forEach { list ->
            val line = TextView(requireContext())
            val maxWeight = list.maxOf { it.weight }
            line.text = "${Fmt.fullDate(list.first().finishedAt)} · máx. ${Fmt.weight(maxWeight)} kg · " +
                "${list.size} séries · volume ${Fmt.kcal(list.sumOf { it.reps * it.weight })} kg"
            line.setTextColor(dim)
            line.textSize = 12f
            line.setTypeface(Typeface.DEFAULT)
            line.setPadding(0, requireContext().dp(5), 0, requireContext().dp(5))
            b.loadHistory.addView(line)
        }

        // Peso corporal
        b.weightChart.setEmptyText("Registre seu peso no perfil")
        b.weightChart.setPoints(data.weightLog.map {
            LineChartView.Point(Fmt.shortDate(it.recordedAt), it.weightKg)
        })
        b.weightInfo.text = if (data.weightLog.isEmpty()) {
            "Nenhum peso registrado"
        } else {
            val first = data.weightLog.first().weightKg
            val last = data.weightLog.last().weightKg
            "Atual: ${Fmt.weight(last)} kg · ${Fmt.signed(last - first)} kg desde o primeiro registro"
        }

        // Volume semanal e cardio
        b.volumeChart.setBars(data.weekVolume.map { BarChartView.Bar(it.first, it.second) })
        b.volumeChart.setEmptyText("Conclua treinos para ver o volume semanal")
        b.cardioChart.setBars(data.weekCardio.map { BarChartView.Bar(it.first, it.second) })
        b.cardioChart.setEmptyText("Registre cardios para ver as calorias semanais")
        b.cardioInfo.text = "Total nas últimas 8 semanas: ${Fmt.kcal(data.cardioTotal)} kcal estimadas"
    }

    private fun pickExercise() {
        if (exerciseNames.isEmpty()) {
            toast("Conclua um treino para acompanhar a evolução das cargas")
            return
        }
        val names = exerciseNames
        val checked = names.indexOfFirst { it.equals(selectedExercise, true) }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Escolha o exercício")
            .setSingleChoiceItems(names.toTypedArray(), checked) { dialog, which ->
                selectedExercise = names[which]
                dialog.dismiss()
                load()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}
