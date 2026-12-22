package com.set.app.ui.workouts

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.set.app.R
import com.set.app.data.Exercise
import com.set.app.data.Workout
import com.set.app.databinding.FragmentWorkoutDetailBinding
import com.set.app.domain.Week
import com.set.app.ui.BaseFragment
import com.set.app.ui.Dialogs
import com.set.app.ui.session.SessionFragment
import com.set.app.ui.showIf

class WorkoutDetailFragment : BaseFragment() {

    private var _binding: FragmentWorkoutDetailBinding? = null
    private val binding get() = _binding!!
    private val workoutId by lazy { requireArguments().getLong(ARG_ID) }
    private var current: Workout? = null
    private lateinit var adapter: ExerciseAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentWorkoutDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = ExerciseAdapter(
            onChanged = { exercise -> write({ repo.updateExercise(exercise) }) },
            onMenu = { exercise, anchor -> showExerciseMenu(exercise, anchor) }
        )
        binding.exerciseList.layoutManager = LinearLayoutManager(requireContext())
        binding.exerciseList.adapter = adapter
        binding.exerciseList.itemAnimator = null

        val touchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
                adapter.move(from, to)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun isLongPressDragEnabled(): Boolean = false

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                val ids = adapter.currentIds()
                write({ repo.saveExerciseOrder(ids) })
            }
        })
        touchHelper.attachToRecyclerView(binding.exerciseList)
        adapter.itemTouchHelper = touchHelper

        binding.backButton.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
        binding.moreButton.setOnClickListener { showWorkoutMenu() }

        binding.dayButton.setOnClickListener {
            val workout = current ?: return@setOnClickListener
            Dialogs.dayPicker(requireContext(), workout.dayOfWeek) { day ->
                write({ repo.updateWorkout(workout.copy(dayOfWeek = day)) }) { load() }
            }
        }

        binding.addExercise.setOnClickListener {
            Dialogs.exercise(requireContext(), null) { name, sets, reps, weight ->
                write({ repo.createExercise(workoutId, name, sets, reps, weight) }) { load() }
            }
        }

        binding.startWorkout.setOnClickListener {
            host.push(SessionFragment.newInstance(workoutId))
        }

        load()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) load()
    }

    private fun load() {
        bg({ repo.workout(workoutId) to repo.exercises(workoutId) }) { (workout, exercises) ->
            if (workout == null) {
                toast("Treino não encontrado")
                requireActivity().onBackPressedDispatcher.onBackPressed()
                return@bg
            }
            current = workout
            render(workout, exercises)
        }
    }

    private fun render(workout: Workout, exercises: List<Exercise>) {
        val b = _binding ?: return
        b.title.text = workout.name
        b.subtitle.text = workout.description?.takeIf { it.isNotBlank() } ?: "Sem descrição"
        b.dayButton.text = workout.dayOfWeek?.let { dayFull(it) } ?: "Sem dia fixo"
        adapter.submit(exercises)
        b.emptyText.showIf(exercises.isEmpty())
    }

    private fun dayFull(day: Int): String = listOf(
        "Segunda-feira", "Terça-feira", "Quarta-feira", "Quinta-feira",
        "Sexta-feira", "Sábado", "Domingo"
    )[day.coerceIn(0, 6)]

    private fun showWorkoutMenu() {
        val workout = current ?: return
        val popup = PopupMenu(requireContext(), binding.moreButton)
        popup.menu.add(0, 1, 0, "Editar nome e dia")
        popup.menu.add(0, 2, 1, "Duplicar treino")
        popup.menu.add(0, 3, 2, "Excluir treino")
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> Dialogs.workout(requireContext(), workout) { name, description, day ->
                    write({ repo.updateWorkout(workout.copy(name = name, description = description, dayOfWeek = day)) }) { load() }
                }

                2 -> bg({ repo.duplicateWorkout(workoutId) }) { newId ->
                    if (newId > 0) {
                        toast("Treino duplicado")
                        host.push(WorkoutDetailFragment.newInstance(newId))
                    }
                }

                3 -> Dialogs.confirm(
                    requireContext(),
                    "Excluir treino",
                    "“${workout.name}” será excluído da sua rotina. O histórico de sessões já registradas é mantido.",
                    "Excluir"
                ) {
                    write({ repo.deleteWorkout(workoutId) }) {
                        requireActivity().onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
            true
        }
        popup.show()
    }

    private fun showExerciseMenu(exercise: Exercise, anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, "Editar exercício")
        popup.menu.add(0, 2, 1, "Mover para cima")
        popup.menu.add(0, 3, 2, "Mover para baixo")
        popup.menu.add(0, 4, 3, "Excluir")
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> Dialogs.exercise(requireContext(), exercise) { name, sets, reps, weight ->
                    write({
                        repo.updateExercise(exercise.copy(name = name, sets = sets, reps = reps, weight = weight))
                    }) { load() }
                }

                2 -> write({ repo.moveExercise(exercise.id, true) }) { load() }
                3 -> write({ repo.moveExercise(exercise.id, false) }) { load() }
                4 -> Dialogs.confirm(
                    requireContext(),
                    "Excluir exercício",
                    "“${exercise.name}” será removido do treino. As sessões já registradas continuam no histórico.",
                    "Excluir"
                ) {
                    write({ repo.deleteExercise(exercise.id) }) { load() }
                }
            }
            true
        }
        popup.show()
    }

    companion object {
        private const val ARG_ID = "workout_id"

        fun newInstance(id: Long): WorkoutDetailFragment = WorkoutDetailFragment().apply {
            arguments = bundleOf(ARG_ID to id)
        }
    }
}
