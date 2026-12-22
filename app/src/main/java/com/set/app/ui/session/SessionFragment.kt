package com.set.app.ui.session

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.core.os.bundleOf
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.set.app.data.Exercise
import com.set.app.data.NewSet
import com.set.app.data.SessionSet
import com.set.app.data.Workout
import com.set.app.databinding.FragmentSessionBinding
import com.set.app.domain.Calories
import com.set.app.domain.Fmt
import com.set.app.ui.BaseFragment
import com.set.app.ui.Dialogs
import com.set.app.ui.showIf
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/** Execução de um treino: pré-preenche os alvos da rotina e grava o histórico ao concluir. */
class SessionFragment : BaseFragment() {

    private var _binding: FragmentSessionBinding? = null
    private val binding get() = _binding!!
    private val workoutId by lazy { requireArguments().getLong(ARG_ID) }

    private val draft = mutableListOf<DraftExercise>()
    private lateinit var adapter: SessionAdapter
    private var startedAt = 0L
    private var workoutName = ""
    private var bodyWeight = 0.0
    private var finished = false

    private data class Source(
        val workout: Workout,
        val exercises: List<Exercise>,
        val lastSets: List<SessionSet>,
        val bodyWeight: Double
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSessionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong(STARTED_AT, startedAt)
        super.onSaveInstanceState(outState)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        startedAt = savedInstanceState?.getLong(STARTED_AT, 0L)?.takeIf { it > 0L } ?: System.currentTimeMillis()

        adapter = SessionAdapter(
            onReps = { exercise, set, reps ->
                draft.getOrNull(exercise)?.sets?.getOrNull(set)?.let {
                    it.reps = reps
                    updateSummary()
                }
            },
            onWeight = { exercise, set, weight ->
                draft.getOrNull(exercise)?.sets?.getOrNull(set)?.let {
                    it.weight = weight
                    updateSummary()
                }
            },
            onToggle = { exercise, set ->
                draft.getOrNull(exercise)?.sets?.getOrNull(set)?.let {
                    it.done = !it.done
                    updateSummary()
                }
            },
            onAddSet = { exercise ->
                draft.getOrNull(exercise)?.let { item ->
                    val last = item.sets.lastOrNull()
                    item.sets.add(DraftSet(last?.reps ?: 8, last?.weight ?: 0.0, false))
                    rebuild()
                }
            }
        )

        binding.setList.layoutManager = LinearLayoutManager(requireContext())
        binding.setList.adapter = adapter
        binding.setList.itemAnimator = null
        binding.backButton.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
        binding.finishButton.setOnClickListener { finishSession() }

        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!finished && draft.any { exercise -> exercise.sets.any { it.done } }) {
                    Dialogs.confirm(
                        requireContext(),
                        "Descartar treino?",
                        "As séries marcadas não serão registradas.",
                        "Descartar"
                    ) {
                        isEnabled = false
                        requireActivity().onBackPressedDispatcher.onBackPressed()
                    }
                } else {
                    isEnabled = false
                    requireActivity().onBackPressedDispatcher.onBackPressed()
                }
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, callback)

        viewLifecycleOwner.lifecycleScope.launch {
            while (isActive) {
                val b = _binding ?: break
                val seconds = ((System.currentTimeMillis() - startedAt) / 1000L).toInt().coerceAtLeast(0)
                b.elapsed.text = String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
                updateSummary()
                delay(1000)
            }
        }

        load()
    }

    private fun load() {
        bg({
            val workout = repo.workout(workoutId) ?: return@bg null
            val exercises = repo.exercises(workoutId)
            val lastSession = repo.lastSessionFor(workout.name, System.currentTimeMillis())
            val lastSets = lastSession?.let { repo.sessionSets(it.id) } ?: emptyList()
            Source(workout, exercises, lastSets, repo.profile().weightKg ?: 0.0)
        }) { source ->
            if (source == null) {
                toast("Treino não encontrado")
                requireActivity().onBackPressedDispatcher.onBackPressed()
                return@bg
            }
            workoutName = source.workout.name
            bodyWeight = source.bodyWeight
            binding.title.text = source.workout.name
            binding.subtitle.text = "Iniciado às ${Fmt.time(startedAt)}"
            binding.emptyText.showIf(source.exercises.isEmpty())

            // Ao recriar a tela (ex.: rotação) mantém o rascunho já preenchido.
            if (draft.isNotEmpty()) {
                rebuild()
                return@bg
            }

            draft.clear()
            source.exercises.forEach { exercise ->
                val last = source.lastSets.filter { it.exerciseName.equals(exercise.name, ignoreCase = true) }
                val lastInfo = if (last.isNotEmpty()) {
                    "última vez: " + last.joinToString(" · ") { "${it.reps}×${Fmt.weight(it.weight)} kg" }
                } else null
                val sets = (0 until exercise.sets.coerceAtLeast(1))
                    .map { DraftSet(exercise.reps, exercise.weight, false) }
                    .toMutableList()
                draft.add(DraftExercise(exercise.name, exercise.position, sets, lastInfo))
            }
            rebuild()
        }
    }

    private fun rebuild() {
        val rows = ArrayList<SessionAdapter.Row>()
        draft.forEachIndexed { exerciseIndex, exercise ->
            rows.add(SessionAdapter.Row.Header(exerciseIndex, exercise.name, exercise.lastInfo))
            exercise.sets.indices.forEach { setIndex ->
                rows.add(SessionAdapter.Row.SetRow(exerciseIndex, setIndex))
            }
        }
        adapter.submit(rows, draft)
        updateSummary()
    }

    private fun updateSummary() {
        val b = _binding ?: return
        val done = draft.flatMap { it.sets }.filter { it.done }
        if (done.isEmpty()) {
            b.summaryText.text = "Nenhuma série marcada"
            return
        }
        val volume = done.sumOf { it.reps * it.weight }
        val minutes = ((System.currentTimeMillis() - startedAt) / 60000.0).coerceAtLeast(1.0)
        val kcal = Calories.strength(minutes, done.size, bodyWeight)
        b.summaryText.text = "${done.size} séries · ${Fmt.kcal(volume)} kg · ~${Fmt.kcal(kcal)} kcal"
    }

    private fun finishSession() {
        if (finished) return
        val sets = draft.flatMapIndexed { _, exercise ->
            exercise.sets.mapIndexedNotNull { setIndex, set ->
                if (set.done) {
                    NewSet(exercise.name, exercise.position, setIndex + 1, set.reps, set.weight, true)
                } else {
                    null
                }
            }
        }
        if (sets.isEmpty()) {
            toast("Marque ao menos uma série")
            return
        }

        val endedAt = System.currentTimeMillis()
        binding.finishButton.isEnabled = false
        bg({
            repo.createSession(workoutId, workoutName, startedAt, endedAt, sets, null, bodyWeight)
        }) { id ->
            if (id > 0) {
                finished = true
                toast("Treino concluído")
                requireActivity().onBackPressedDispatcher.onBackPressed()
            } else {
                binding.finishButton.isEnabled = true
            }
        }
    }

    companion object {
        private const val ARG_ID = "workout_id"
        private const val STARTED_AT = "started_at"

        fun newInstance(workoutId: Long): SessionFragment = SessionFragment().apply {
            arguments = bundleOf(ARG_ID to workoutId)
        }
    }
}
