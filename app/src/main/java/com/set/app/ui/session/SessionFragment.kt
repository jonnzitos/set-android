package com.set.app.ui.session

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.set.app.ActiveSessionService
import com.set.app.data.ActiveExercise
import com.set.app.data.ActiveSession
import com.set.app.data.ActiveSet
import com.set.app.data.NewSet
import com.set.app.data.SessionSet
import com.set.app.data.Workout
import com.set.app.databinding.FragmentSessionBinding
import com.set.app.domain.Calories
import com.set.app.domain.Fmt
import com.set.app.ui.BaseFragment
import com.set.app.ui.Dialogs
import com.set.app.ui.showIf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Execução de um treino: pré-preenche com a última sessão (ou alvos da rotina),
 * grava o rascunho no banco a cada alteração e mantém o treino ativo até ser
 * concluído ou explicitamente descartado.
 */
class SessionFragment : BaseFragment() {

    private var _binding: FragmentSessionBinding? = null
    private val binding get() = _binding!!
    private val requestedWorkoutId by lazy { requireArguments().getLong(ARG_ID) }

    private val draft = mutableListOf<DraftExercise>()
    private lateinit var adapter: SessionAdapter
    private var sessionWorkoutId = 0L
    private var startedAt = 0L
    private var workoutName = ""
    private var bodyWeight = 0.0
    private var finished = false
    private var saving = false
    private var restored = false
    private var pendingServiceStart = false
    private var askedNotification = false

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* negado: o treino continua salvo e retomável pelo Início */ }

    private data class ExerciseSeed(
        val name: String,
        val position: Int,
        val targetSets: Int,
        val targetReps: Int,
        val targetWeight: Double,
        val lastSets: List<SessionSet>
    )

    private data class NewSessionData(
        val workout: Workout,
        val exercises: List<ExerciseSeed>,
        val bodyWeight: Double
    )

    private sealed interface LoadResult {
        data class StartNew(val data: NewSessionData?) : LoadResult
        data class UseActive(
            val session: ActiveSession,
            val history: Map<String, String?>,
            val conflictNew: NewSessionData?
        ) : LoadResult
    }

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

    override fun onResume() {
        super.onResume()
        if (pendingServiceStart) {
            pendingServiceStart = false
            startActiveService()
        }
    }

    override fun onStop() {
        super.onStop()
        if (restored && !finished && sessionWorkoutId > 0) {
            repo.saveActiveSessionAsync(buildActiveSession())
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        startedAt = savedInstanceState?.getLong(STARTED_AT, 0L)?.takeIf { it > 0L } ?: System.currentTimeMillis()

        adapter = SessionAdapter(
            onReps = { exercise, set, reps ->
                draft.getOrNull(exercise)?.sets?.getOrNull(set)?.let {
                    it.reps = reps
                    autosave()
                    updateSummary()
                }
            },
            onWeight = { exercise, set, weight ->
                draft.getOrNull(exercise)?.sets?.getOrNull(set)?.let {
                    it.weight = weight
                    autosave()
                    updateSummary()
                }
            },
            onToggle = { exercise, set ->
                draft.getOrNull(exercise)?.sets?.getOrNull(set)?.let {
                    it.done = !it.done
                    autosave()
                    updateSummary()
                }
            },
            onAddSet = { exercise ->
                draft.getOrNull(exercise)?.let { item ->
                    val last = item.sets.lastOrNull()
                    item.sets.add(DraftSet(last?.reps ?: 8, last?.weight ?: 0.0, false))
                    autosave()
                    rebuild()
                }
            }
        )

        binding.setList.layoutManager = LinearLayoutManager(requireContext())
        binding.setList.adapter = adapter
        binding.setList.itemAnimator = null
        binding.backButton.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
        binding.finishButton.setOnClickListener { finishSession() }
        binding.discardButton.setOnClickListener { confirmDiscard() }

        // Voltar apenas minimiza o treino: ele continua ativo e pode ser retomado.
        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (saving) return
                isEnabled = false
                if (!finished && restored && draft.isNotEmpty()) {
                    toast("Treino em andamento — retome pela notificação ou pelo Início")
                }
                requireActivity().onBackPressedDispatcher.onBackPressed()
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
            val active = repo.activeSession()
            if (active != null) {
                val history = active.exercises.associate { exercise ->
                    exercise.name.lowercase() to lastInfoText(
                        repo.lastSetsForExercise(exercise.name, active.startedAt)
                    )
                }
                if (active.workoutId == requestedWorkoutId) {
                    LoadResult.UseActive(active, history, null)
                } else {
                    LoadResult.UseActive(active, history, buildNew(requestedWorkoutId))
                }
            } else {
                LoadResult.StartNew(buildNew(requestedWorkoutId))
            }
        }) { result ->
            when (result) {
                is LoadResult.StartNew -> startNew(result.data)
                is LoadResult.UseActive -> {
                    if (result.conflictNew != null) {
                        showConflictDialog(result)
                    } else {
                        applyActive(result.session, result.history)
                    }
                }
            }
        }
    }

    private fun buildNew(workoutId: Long): NewSessionData? {
        val workout = repo.workout(workoutId) ?: return null
        val exercises = repo.exercises(workoutId)
        val seeds = exercises.map { exercise ->
            ExerciseSeed(
                name = exercise.name,
                position = exercise.position,
                targetSets = exercise.sets,
                targetReps = exercise.reps,
                targetWeight = exercise.weight,
                lastSets = repo.lastSetsForExercise(exercise.name, startedAt)
            )
        }
        return NewSessionData(workout, seeds, repo.profile().weightKg ?: 0.0)
    }

    private fun startNew(data: NewSessionData?) {
        if (data == null) {
            toast("Treino não encontrado")
            leaveScreen()
            return
        }
        sessionWorkoutId = data.workout.id
        workoutName = data.workout.name
        bodyWeight = data.bodyWeight
        draft.clear()
        data.exercises.forEach { seed ->
            val sets = SessionPrefill.initialSets(
                targetSets = seed.targetSets,
                targetReps = seed.targetReps,
                targetWeight = seed.targetWeight,
                lastSets = seed.lastSets.map { it.reps to it.weight }
            )
            draft.add(DraftExercise(seed.name, seed.position, sets, lastInfoText(seed.lastSets)))
        }
        restored = true
        renderHeader()
        rebuild()

        // Grava o treino ativo imediatamente para que o serviço e o app possam restaurá-lo.
        repo.saveActiveSession(buildActiveSession())
        startActiveService()
    }

    private fun applyActive(active: ActiveSession, history: Map<String, String?>) {
        sessionWorkoutId = active.workoutId
        workoutName = active.workoutName
        startedAt = active.startedAt
        bodyWeight = active.bodyWeightKg
        draft.clear()
        active.exercises.sortedBy { it.position }.forEach { exercise ->
            draft.add(
                DraftExercise(
                    name = exercise.name,
                    position = exercise.position,
                    sets = exercise.sets.map { DraftSet(it.reps, it.weight, it.done) }.toMutableList(),
                    lastInfo = history[exercise.name.lowercase()]
                )
            )
        }
        restored = true
        renderHeader()
        rebuild()
        startActiveService()
    }

    private fun showConflictDialog(result: LoadResult.UseActive) {
        val active = result.session
        val newData = result.conflictNew ?: return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Treino em andamento")
            .setMessage("Você já tem o treino \"${active.workoutName}\" em andamento. O que deseja fazer?")
            .setCancelable(false)
            .setPositiveButton("Retomar treino") { _, _ ->
                applyActive(active, result.history)
            }
            .setNeutralButton("Descartar e iniciar novo") { _, _ ->
                repo.clearActiveSessionAndWait()
                ActiveSessionService.stop(requireContext())
                startNew(newData)
            }
            .setNegativeButton("Cancelar") { _, _ ->
                leaveScreen()
            }
            .show()
    }

    private fun renderHeader() {
        val b = _binding ?: return
        b.title.text = workoutName
        b.subtitle.text = "Iniciado às ${Fmt.time(startedAt)}"
        b.emptyText.showIf(draft.isEmpty())
    }

    private fun leaveScreen() {
        requireActivity().onBackPressedDispatcher.onBackPressed()
    }

    private fun buildActiveSession(): ActiveSession = ActiveSession(
        workoutId = sessionWorkoutId,
        workoutName = workoutName,
        startedAt = startedAt,
        bodyWeightKg = bodyWeight,
        exercises = draft.map { exercise ->
            ActiveExercise(
                name = exercise.name,
                position = exercise.position,
                sets = exercise.sets.map { ActiveSet(it.reps, it.weight, it.done) }
            )
        }
    )

    private fun autosave() {
        if (!restored || finished || sessionWorkoutId <= 0) return
        repo.saveActiveSessionAsync(buildActiveSession())
    }

    private fun startActiveService() {
        if (sessionWorkoutId <= 0) return
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            pendingServiceStart = true
            return
        }
        ensureNotificationPermission()
        runCatching { ActiveSessionService.start(requireContext(), workoutName, startedAt) }
    }

    private fun ensureNotificationPermission() {
        if (askedNotification) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) return
        askedNotification = true
        runCatching { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }

    private fun lastInfoText(sets: List<SessionSet>): String? {
        if (sets.isEmpty()) return null
        return "última vez: " + sets.joinToString(" · ") {
            "${it.reps}×${Fmt.weight(it.weight)} kg"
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

    private fun confirmDiscard() {
        if (finished) return
        Dialogs.confirm(
            requireContext(),
            "Descartar treino?",
            "Todo o progresso deste treino será perdido. Para continuar depois, use o botão voltar.",
            "Descartar"
        ) {
            finished = true
            repo.clearActiveSessionAsync()
            ActiveSessionService.stop(requireContext())
            toast("Treino descartado")
            leaveScreen()
        }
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
        finished = true
        saving = true
        binding.finishButton.isEnabled = false
        binding.discardButton.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val id = repo.createSession(sessionWorkoutId, workoutName, startedAt, endedAt, sets, null, bodyWeight)
                    if (id > 0) {
                        repo.clearActiveSessionAndWait()
                    }
                    id
                }
            }
            saving = false
            result.onSuccess { id ->
                if (id > 0) {
                    ActiveSessionService.stop(requireContext())
                    toast("Treino concluído")
                    leaveScreen()
                } else {
                    finished = false
                    binding.finishButton.isEnabled = true
                    binding.discardButton.isEnabled = true
                }
            }.onFailure {
                it.printStackTrace()
                finished = false
                toast("Erro: ${it.message ?: "falha inesperada"}")
                binding.finishButton.isEnabled = true
                binding.discardButton.isEnabled = true
            }
        }
    }

    companion object {
        const val TAG = "active_session"
        private const val ARG_ID = "workout_id"
        private const val STARTED_AT = "started_at"

        fun newInstance(workoutId: Long): SessionFragment = SessionFragment().apply {
            arguments = bundleOf(ARG_ID to workoutId)
        }
    }
}
