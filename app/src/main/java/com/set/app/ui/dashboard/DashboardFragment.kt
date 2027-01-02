package com.set.app.ui.dashboard

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import com.set.app.R
import com.set.app.data.ActiveSession
import com.set.app.data.CardioEntry
import com.set.app.data.Session
import com.set.app.data.Workout
import com.set.app.databinding.FragmentDashboardBinding
import com.set.app.databinding.ItemActivityBinding
import com.set.app.domain.Calories
import com.set.app.domain.Fmt
import com.set.app.domain.Week
import com.set.app.ui.BaseFragment
import com.set.app.ui.cardio.CardioFormFragment
import com.set.app.ui.history.SessionDetailFragment
import com.set.app.ui.progress.ProgressFragment
import com.set.app.ui.session.SessionFragment
import com.set.app.ui.settings.SettingsFragment
import com.set.app.ui.showIf
import com.set.app.ui.workouts.WorkoutDetailFragment

class DashboardFragment : BaseFragment() {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!
    private var todayWorkout: Workout? = null

    private data class DashboardData(
        val todayWorkout: Workout?,
        val workouts: List<Workout>,
        val weekSessions: List<Session>,
        val weekCardio: List<CardioEntry>,
        val recentSessions: List<Session>,
        val recentCardio: List<CardioEntry>,
        val activeSession: ActiveSession?,
        val includeStrengthCalories: Boolean
    )

    private data class RecentRow(
        val title: String,
        val subtitle: String,
        val value: String,
        val icon: Int,
        val time: Long,
        val onClick: () -> Unit
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.dateLabel.text = Fmt.fullDate(System.currentTimeMillis())

        binding.todayStart.setOnClickListener {
            val workout = todayWorkout
            if (workout != null) {
                host.push(SessionFragment.newInstance(workout.id))
            } else {
                host.selectTab(R.id.tab_training)
            }
        }

        binding.todayOpen.setOnClickListener {
            todayWorkout?.let { host.push(WorkoutDetailFragment.newInstance(it.id)) }
        }

        binding.quickCardio.setOnClickListener {
            host.push(CardioFormFragment.newInstance(null))
        }

        binding.quickWorkout.setOnClickListener {
            host.selectTab(R.id.tab_training)
        }

        binding.progressLink.setOnClickListener {
            host.push(ProgressFragment())
        }

        binding.settingsButton.setOnClickListener {
            host.push(SettingsFragment())
        }

        binding.activeResume.setOnClickListener {
            if (!host.openActiveSession()) load()
        }
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) load()
    }

    private fun load() {
        bg({
            val workouts = repo.workouts()
            val todayIndex = Week.dayIndex(Week.today())
            val range = Week.range()
            DashboardData(
                todayWorkout = workouts.firstOrNull { it.dayOfWeek == todayIndex },
                workouts = workouts,
                weekSessions = repo.sessionsBetween(range.first, range.last + 1),
                weekCardio = repo.cardioBetween(range.first, range.last + 1),
                recentSessions = repo.sessions(6),
                recentCardio = repo.cardioEntries(6),
                activeSession = repo.activeSession(),
                includeStrengthCalories = repo.profile().includeStrengthCalories
            )
        }) { render(it) }
    }

    private fun render(data: DashboardData) {
        val b = _binding ?: return
        todayWorkout = data.todayWorkout

        val active = data.activeSession
        b.activeCard.showIf(active != null)
        if (active != null) {
            b.activeName.text = active.workoutName
            b.activeStarted.text = "Iniciado às ${Fmt.time(active.startedAt)}"
        }

        val workout = data.todayWorkout
        if (workout != null) {
            b.todayName.text = workout.name
            b.todayDesc.text = workout.description?.takeIf { it.isNotBlank() } ?: "Treino programado"
            b.todayStart.text = "Iniciar treino"
            b.todayOpen.showIf(true)
        } else {
            b.todayName.text = "Dia de descanso"
            b.todayDesc.text = "Nenhum treino programado para hoje"
            b.todayStart.text = "Ver treinos"
            b.todayOpen.showIf(false)
        }

        val kcal = Calories.totalExpenditure(
            strengthKcal = data.weekSessions.sumOf { it.calories },
            cardioKcal = data.weekCardio.sumOf { it.calories },
            includeStrength = data.includeStrengthCalories
        )
        b.kcalValue.text = Fmt.kcal(kcal)
        b.kcalHint.text = if (data.includeStrengthCalories) {
            "kcal na semana"
        } else {
            "kcal na semana · sem musculação"
        }

        val planned = data.workouts.count { it.dayOfWeek != null }
        val done = data.weekSessions.size
        b.sessionsValue.text = if (planned > 0) "$done/$planned" else "$done"
        b.sessionsHint.text = if (planned > 0) "treinos concluídos" else "treinos na semana"

        val weekStart = Week.startOfWeek()
        b.weekRangeLabel.text = "${Fmt.dayMonth(weekStart)} – ${Fmt.dayMonth(weekStart.plusDays(6))}"
        b.weekProgress.progress = if (planned > 0) ((done * 100) / planned).coerceIn(0, 100) else 0

        b.volumeValue.text = "${Fmt.kcal(data.weekSessions.sumOf { it.totalVolume })} kg"
        b.cardioValue.text = Fmt.duration(data.weekCardio.sumOf { it.durationMin }.toInt())
        b.setsValue.text = data.weekSessions.sumOf { it.totalSets }.toString()

        val rows = ArrayList<RecentRow>()
        data.recentSessions.forEach { session ->
            rows.add(
                RecentRow(
                    title = session.workoutName,
                    subtitle = "${Fmt.fullDate(session.finishedAt)} · ${Fmt.duration(session.durationMin)}",
                    value = "${Fmt.kcal(session.calories)} kcal",
                    icon = R.drawable.ic_fitness,
                    time = session.finishedAt
                ) { host.push(SessionDetailFragment.newInstance(session.id)) }
            )
        }
        data.recentCardio.forEach { cardio ->
            rows.add(
                RecentRow(
                    title = cardio.type,
                    subtitle = "${Fmt.fullDate(cardio.date)} · ${Fmt.duration(cardio.durationMin.toInt())}",
                    value = "${Fmt.kcal(cardio.calories)} kcal",
                    icon = R.drawable.ic_cardio,
                    time = cardio.date
                ) { host.push(CardioFormFragment.newInstance(cardio.id)) }
            )
        }

        b.recentContainer.removeAllViews()
        val recent = rows.sortedByDescending { it.time }.take(6)
        b.recentEmpty.showIf(recent.isEmpty())

        val tint = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.textDim))
        recent.forEach { row ->
            val item = ItemActivityBinding.inflate(layoutInflater, b.recentContainer, false)
            item.title.text = row.title
            item.subtitle.text = row.subtitle
            item.value.text = row.value
            item.icon.setImageResource(row.icon)
            ImageViewCompat.setImageTintList(item.icon, tint)
            item.root.setOnClickListener { row.onClick() }
            b.recentContainer.addView(item.root)
        }
    }
}
