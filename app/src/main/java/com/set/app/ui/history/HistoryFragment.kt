package com.set.app.ui.history

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import com.set.app.data.Session
import com.set.app.databinding.FragmentHistoryBinding
import com.set.app.databinding.ItemSessionBinding
import com.set.app.domain.Fmt
import com.set.app.ui.BaseFragment
import com.set.app.ui.showIf

class HistoryFragment : BaseFragment() {

    private var _binding: FragmentHistoryBinding? = null
    private val binding get() = _binding!!
    private val adapter = SessionListAdapter { session ->
        host.push(SessionDetailFragment.newInstance(session.id))
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.backButton.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) load()
    }

    private fun load() {
        bg({ repo.sessions(300) }) { sessions ->
            adapter.submit(sessions)
            binding.subtitle.text = when (sessions.size) {
                0 -> "Nenhuma sessão registrada"
                1 -> "1 sessão registrada"
                else -> "${sessions.size} sessões registradas"
            }
            binding.emptyText.showIf(sessions.isEmpty())
        }
    }

    companion object {
        fun newInstance(): HistoryFragment = HistoryFragment()
    }
}

class SessionListAdapter(
    private val onClick: (Session) -> Unit
) : androidx.recyclerview.widget.RecyclerView.Adapter<SessionListAdapter.VH>() {

    private val items = ArrayList<Session>()

    fun submit(list: List<Session>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    inner class VH(val b: ItemSessionBinding) : androidx.recyclerview.widget.RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemSessionBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val session = items[position]
        holder.b.dateLabel.text = Fmt.fullDate(session.finishedAt)
        holder.b.duration.text = Fmt.duration(session.durationMin)
        holder.b.name.text = session.workoutName
        holder.b.stats.text = "${session.totalSets} séries · ${Fmt.kcal(session.totalVolume)} kg · ${Fmt.kcal(session.calories)} kcal"
        holder.b.root.setOnClickListener { onClick(session) }
    }

    override fun getItemCount(): Int = items.size
}
