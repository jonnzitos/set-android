package com.set.app.ui.training

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.set.app.R
import com.set.app.databinding.FragmentTrainingBinding
import com.set.app.ui.BaseFragment
import com.set.app.ui.cardio.CardioFragment
import com.set.app.ui.workouts.WorkoutsFragment

/**
 * Aba do meio: reúne Treinos e Cardio sob um seletor de vidro no topo.
 */
class TrainingFragment : BaseFragment() {

    private var _binding: FragmentTrainingBinding? = null
    private val binding get() = _binding!!

    private var selectedSegment = SEGMENT_WORKOUTS

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentTrainingBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        selectedSegment = savedInstanceState?.getInt(KEY_SEGMENT, SEGMENT_WORKOUTS) ?: SEGMENT_WORKOUTS
        binding.segmentWorkouts.setOnClickListener { selectSegment(SEGMENT_WORKOUTS) }
        binding.segmentCardio.setOnClickListener { selectSegment(SEGMENT_CARDIO) }
        updateSegments()
        showSegment()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_SEGMENT, selectedSegment)
        super.onSaveInstanceState(outState)
    }

    /** Voltar em Cardio cai para Treinos; em Treinos deixa o Activity ir para o Início. */
    fun handleBack(): Boolean {
        if (selectedSegment == SEGMENT_CARDIO) {
            selectSegment(SEGMENT_WORKOUTS)
            return true
        }
        return false
    }

    private fun selectSegment(segment: Int) {
        if (selectedSegment == segment) return
        selectedSegment = segment
        updateSegments()
        showSegment()
    }

    private fun updateSegments() {
        val b = _binding ?: return
        b.segmentWorkouts.isSelected = selectedSegment == SEGMENT_WORKOUTS
        b.segmentCardio.isSelected = selectedSegment == SEGMENT_CARDIO
    }

    private fun showSegment() {
        val fm = childFragmentManager
        val showTag = if (selectedSegment == SEGMENT_CARDIO) TAG_CARDIO else TAG_WORKOUTS
        val hideTag = if (selectedSegment == SEGMENT_CARDIO) TAG_WORKOUTS else TAG_CARDIO
        val showFragment = fm.findFragmentByTag(showTag) ?: newFragment(selectedSegment)
        val hideFragment = fm.findFragmentByTag(hideTag)
        fm.beginTransaction().apply {
            if (showFragment.isAdded) show(showFragment) else add(R.id.trainingContent, showFragment, showTag)
            hideFragment?.let { if (it.isAdded) hide(it) }
        }.commitNow()
    }

    private fun newFragment(segment: Int): Fragment =
        if (segment == SEGMENT_CARDIO) CardioFragment() else WorkoutsFragment()

    companion object {
        const val SEGMENT_WORKOUTS = 0
        const val SEGMENT_CARDIO = 1
        private const val KEY_SEGMENT = "training_segment"
        private const val TAG_WORKOUTS = "training_workouts"
        private const val TAG_CARDIO = "training_cardio"
    }
}
