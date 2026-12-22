package com.set.app.ui.workouts

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import com.set.app.R
import com.set.app.data.SeedData
import com.set.app.data.Session
import com.set.app.data.Workout
import com.set.app.databinding.FragmentWorkoutsBinding
import com.set.app.databinding.ItemActivityBinding
import com.set.app.databinding.ItemWeekdayBinding
import com.set.app.databinding.ItemWorkoutBinding
import com.set.app.domain.Fmt
import com.set.app.domain.Week
import com.set.app.ui.BaseFragment
import com.set.app.ui.Dialogs
import com.set.app.ui.history.HistoryFragment
import com.set.app.ui.history.SessionDetailFragment
import com.set.app.ui.showIf

class WorkoutsFragment : BaseFragment() {

    private var _binding: FragmentWorkoutsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentWorkoutsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.historyLink.setOnClickListener { host.push(HistoryFragment.newInstance()) }

        binding.newWorkout.setOnClickListener {
            Dialogs.workout(requireContext(), null) { name, description, day ->
                write({ repo.createWorkout(name, description, day) }) { load() }
            }
        }

        binding.seedRoutine.setOnClickListener {
            Dialogs.confirm(
                requireContext(),
                "Carregar rotina de exemplo",
                "Serão criados os treinos Push, Pull, Legs e Upper com exercícios sugeridos. Você pode editar tudo depois.",
                "Carregar"
            ) {
                write({ SeedData.load(repo) }) { load() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) load()
    }

    private fun load() {
        bg({
            Triple(repo.workouts(), repo.sessions(5), repo.hasData())
        }) { (workouts, sessions, hasData) -> render(workouts, sessions, hasData) }
    }

    private fun render(workouts: List<Workout>, sessions: List<Session>, hasData: Boolean) {
        val b = _binding ?: return
        val todayIndex = Week.dayIndex(Week.today())

        // Faixa da semana: cada dia mostra o treino associado.
        b.weekdayContainer.removeAllViews()
        for (day in 0..6) {
            val item = ItemWeekdayBinding.inflate(layoutInflater, b.weekdayContainer, false)
            val workout = workouts.firstOrNull { it.dayOfWeek == day }
            item.dayLabel.text = Week.dayShortNames[day]
            item.dayWorkout.text = workout?.name ?: "—"
            item.root.isSelected = day == todayIndex
            item.root.setOnClickListener {
                if (workout != null) {
                    host.push(WorkoutDetailFragment.newInstance(workout.id))
                } else {
                    Dialogs.workout(requireContext(), null, day) { name, description, chosenDay ->
                        write({ repo.createWorkout(name, description, chosenDay) }) { load() }
                    }
                }
            }
            b.weekdayContainer.addView(item.root)
        }

        // Lista de treinos.
        b.workoutsContainer.removeAllViews()
        workouts.forEach { workout ->
            val item = ItemWorkoutBinding.inflate(layoutInflater, b.workoutsContainer, false)
            item.name.text = workout.name
            item.description.text = workout.description?.takeIf { it.isNotBlank() } ?: "Sem descrição"
            item.dayLabel.text = workout.dayOfWeek?.let { Week.dayShortNames[it] } ?: "Livre"
            item.root.setOnClickListener { host.push(WorkoutDetailFragment.newInstance(workout.id)) }
            b.workoutsContainer.addView(item.root)
        }
        b.emptyText.showIf(workouts.isEmpty())
        b.seedRoutine.showIf(workouts.isEmpty())

        // Últimas sessões.
        b.recentContainer.removeAllViews()
        b.recentEmpty.showIf(sessions.isEmpty())
        val tint = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.textDim))
        sessions.forEach { session ->
            val item = ItemActivityBinding.inflate(layoutInflater, b.recentContainer, false)
            item.title.text = session.workoutName
            item.subtitle.text = "${Fmt.fullDate(session.finishedAt)} · ${Fmt.duration(session.durationMin)} · ${Fmt.kcal(session.totalVolume)} kg"
            item.value.text = "${Fmt.kcal(session.calories)} kcal"
            item.icon.setImageResource(R.drawable.ic_fitness)
            ImageViewCompat.setImageTintList(item.icon, tint)
            item.root.setOnClickListener { host.push(SessionDetailFragment.newInstance(session.id)) }
            b.recentContainer.addView(item.root)
        }
    }
}
