package com.set.app.ui.cardio

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import com.set.app.data.CardioEntry
import com.set.app.databinding.FragmentCardioBinding
import com.set.app.domain.Fmt
import com.set.app.domain.Week
import com.set.app.ui.BaseFragment
import com.set.app.ui.showIf

class CardioFragment : BaseFragment() {

    private var _binding: FragmentCardioBinding? = null
    private val binding get() = _binding!!
    private val adapter = CardioAdapter { entry -> host.push(CardioFormFragment.newInstance(entry.id)) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentCardioBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.newCardio.setOnClickListener { host.push(CardioFormFragment.newInstance(null)) }
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) load()
    }

    private fun load() {
        bg({
            val range = Week.range()
            repo.cardioBetween(range.first, range.last + 1) to repo.cardioEntries(300)
        }) { (week, all) ->
            render(week, all)
        }
    }

    private fun render(week: List<CardioEntry>, all: List<CardioEntry>) {
        val b = _binding ?: return
        b.weekKcal.text = Fmt.kcal(week.sumOf { it.calories })
        b.weekMinutes.text = week.sumOf { it.durationMin }.toInt().toString()
        b.weekCount.text = week.size.toString()
        adapter.submit(all)
        b.emptyText.showIf(all.isEmpty())
    }
}
