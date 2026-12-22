package com.set.app.ui.history

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import com.set.app.R
import com.set.app.data.Session
import com.set.app.data.SessionSet
import com.set.app.databinding.FragmentSessionDetailBinding
import com.set.app.databinding.ItemComparisonBinding
import com.set.app.databinding.ItemSessionExerciseBinding
import com.set.app.domain.Fmt
import com.set.app.ui.BaseFragment
import com.set.app.ui.Dialogs
import com.set.app.ui.showIf

class SessionDetailFragment : BaseFragment() {

    private var _binding: FragmentSessionDetailBinding? = null
    private val binding get() = _binding!!
    private val sessionId by lazy { requireArguments().getLong(ARG_ID) }
    private var current: Session? = null

    private data class Detail(
        val session: Session?,
        val sets: List<SessionSet>,
        val previous: Session?,
        val previousSets: List<SessionSet>
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSessionDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.backButton.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
        binding.deleteButton.setOnClickListener { confirmDelete() }
        binding.moreButton.setOnClickListener { anchor ->
            val popup = PopupMenu(requireContext(), anchor)
            popup.menu.add(0, 1, 0, "Excluir sessão")
            popup.setOnMenuItemClickListener {
                confirmDelete()
                true
            }
            popup.show()
        }
        load()
    }

    private fun load() {
        bg({
            val session = repo.session(sessionId)
            val sets = if (session != null) repo.sessionSets(sessionId) else emptyList()
            val previous = session?.let { repo.lastSessionFor(it.workoutName, it.finishedAt) }
            val previousSets = previous?.let { repo.sessionSets(it.id) } ?: emptyList()
            Detail(session, sets, previous, previousSets)
        }) { detail ->
            val session = detail.session
            if (session == null) {
                toast("Sessão não encontrada")
                requireActivity().onBackPressedDispatcher.onBackPressed()
                return@bg
            }
            current = session
            render(session, detail)
        }
    }

    private fun render(session: Session, detail: Detail) {
        val b = _binding ?: return
        b.title.text = session.workoutName
        b.dateLine.text = "${Fmt.fullDate(session.finishedAt)} · ${Fmt.time(session.startedAt)} – ${Fmt.time(session.finishedAt)}"
        b.volumeValue.text = "${Fmt.kcal(session.totalVolume)} kg"
        b.setsValue.text = session.totalSets.toString()
        b.durationValue.text = Fmt.duration(session.durationMin)
        b.kcalValue.text = Fmt.kcal(session.calories)

        b.exerciseContainer.removeAllViews()
        val grouped = detail.sets.groupBy { it.exerciseName }
        grouped.forEach { (name, sets) ->
            val item = ItemSessionExerciseBinding.inflate(layoutInflater, b.exerciseContainer, false)
            item.name.text = name
            item.setsText.text = sets.joinToString(" · ") { "${Fmt.weight(it.weight)} kg × ${it.reps}" }
            item.volumeText.text = "Volume ${Fmt.kcal(sets.sumOf { it.reps * it.weight })} kg"
            b.exerciseContainer.addView(item.root)
        }

        renderComparison(detail, grouped)
    }

    private fun renderComparison(
        detail: Detail,
        grouped: Map<String, List<SessionSet>>
    ) {
        val b = _binding ?: return
        val previous = detail.previous
        if (previous == null || detail.previousSets.isEmpty()) {
            b.comparisonSection.showIf(false)
            return
        }

        val previousByName = detail.previousSets.groupBy { it.exerciseName.lowercase() }
        b.comparisonContainer.removeAllViews()
        var rows = 0

        grouped.forEach { (name, sets) ->
            val previousSets = previousByName[name.lowercase()] ?: return@forEach
            val currentMax = sets.maxOf { it.weight }
            val previousMax = previousSets.maxOf { it.weight }
            val delta = currentMax - previousMax

            val item = ItemComparisonBinding.inflate(layoutInflater, b.comparisonContainer, false)
            item.name.text = name
            item.delta.text = when {
                delta > 0.001 -> "+${Fmt.weight(delta)} kg"
                delta < -0.001 -> "-${Fmt.weight(-delta)} kg"
                else -> "= ${Fmt.weight(currentMax)} kg"
            }
            item.delta.setTextColor(
                ContextCompat.getColor(requireContext(), if (delta > 0.001) R.color.text else R.color.textMuted)
            )
            b.comparisonContainer.addView(item.root)
            rows++
        }

        b.comparisonSection.showIf(rows > 0)
        b.comparisonHint.text = "Sessão anterior: ${Fmt.fullDate(previous.finishedAt)}"
    }

    private fun confirmDelete() {
        val session = current ?: return
        Dialogs.confirm(
            requireContext(),
            "Excluir sessão",
            "O registro de ${Fmt.fullDate(session.finishedAt)} será removido permanentemente.",
            "Excluir"
        ) {
            write({ repo.deleteSession(session.id) }) {
                requireActivity().onBackPressedDispatcher.onBackPressed()
            }
        }
    }

    companion object {
        private const val ARG_ID = "session_id"

        fun newInstance(sessionId: Long): SessionDetailFragment = SessionDetailFragment().apply {
            arguments = bundleOf(ARG_ID to sessionId)
        }
    }
}
