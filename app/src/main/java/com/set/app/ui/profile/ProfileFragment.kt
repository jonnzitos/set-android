package com.set.app.ui.profile

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.PopupMenu
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.set.app.ActiveSessionService
import com.set.app.R
import com.set.app.data.Profile
import com.set.app.data.SetRepository
import com.set.app.data.WeightEntry
import com.set.app.databinding.FragmentProfileBinding
import com.set.app.databinding.ItemWeightBinding
import com.set.app.domain.Fmt
import com.set.app.domain.Week
import com.set.app.ui.BaseFragment
import com.set.app.ui.Dialogs
import com.set.app.ui.bindChips
import com.set.app.ui.common.LineChartView
import com.set.app.ui.doubleOrNull
import com.set.app.ui.hideKeyboard
import com.set.app.ui.intOrNull
import com.set.app.ui.textValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

class ProfileFragment : BaseFragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val sexOptions = listOf("Masculino", "Feminino", "Outro", "Não informar")
    private var selectedSex: String? = null
    private var loadedProfile = Profile()

    /** Campos alterados pelo usuário e ainda não salvos; não são sobrescritos pela carga do banco. */
    private val dirtyFields = mutableSetOf<Int>()
    private var sexDirty = false
    private var settingText = false
    private var settingCaloriesSwitch = false
    private var caloriesTouched = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val b = binding
        b.saveButton.setOnClickListener { saveProfile() }
        b.addWeight.setOnClickListener { addWeight() }
        b.clearData.setOnClickListener { confirmClear() }

        trackDirty(b.nameInput)
        trackDirty(b.ageInput)
        trackDirty(b.heightInput)
        trackDirty(b.weightInput)

        b.sexChips.bindChips(sexOptions, selectedSex ?: "Não informar") { label ->
            selectedSex = if (label == "Não informar") null else label
            sexDirty = true
            updateSexChips()
        }
        updateSexChips()

        b.strengthCaloriesSwitch.setOnCheckedChangeListener { _, checked ->
            if (!settingCaloriesSwitch) {
                caloriesTouched = true
                updateIncludeStrengthCalories(checked)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) load()
    }

    private fun load() {
        bg({ repo.profile() to repo.weightLog(500) }) { (profile, weights) ->
            render(profile, weights)
        }
    }

    /** Marca o campo como editado pelo usuário (mudanças programáticas são ignoradas). */
    private fun trackDirty(input: EditText) {
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (!settingText) dirtyFields.add(input.id)
            }
        })
    }

    /** Preenche o campo apenas se o usuário ainda não o editou. */
    private fun EditText.setIfClean(value: String) {
        if (id in dirtyFields) return
        if (text?.toString() == value) return
        settingText = true
        try {
            setText(value)
        } finally {
            settingText = false
        }
    }

    private fun render(profile: Profile, weights: List<WeightEntry>) {
        val b = _binding ?: return
        loadedProfile = profile
        if (!sexDirty) selectedSex = profile.sex

        b.nameInput.setIfClean(profile.name.orEmpty())
        b.ageInput.setIfClean(profile.age?.toString().orEmpty())
        b.heightInput.setIfClean(profile.heightCm?.let { Fmt.weight(it) }.orEmpty())
        b.weightInput.setIfClean(profile.weightKg?.let { Fmt.weight(it) }.orEmpty())
        b.weightUpdatedLabel.text = profile.weightUpdatedAt
            ?.let { "Última atualização do peso: ${Fmt.date(it)}" }
            ?: "Peso ainda não registrado"
        updateSexChips()
        if (!caloriesTouched) setCaloriesSwitch(profile.includeStrengthCalories)

        // Gráfico e resumo (ordem cronológica)
        val ascending = weights.sortedBy { it.recordedAt }
        b.weightChart.setEmptyText("Registre seu peso para ver a evolução")
        b.weightChart.setPoints(ascending.map {
            LineChartView.Point(Fmt.shortDate(it.recordedAt), it.weightKg)
        })
        b.weightSummary.text = if (ascending.isEmpty()) {
            "Nenhum registro de peso"
        } else {
            val first = ascending.first().weightKg
            val last = ascending.last().weightKg
            "Atual: ${Fmt.weight(last)} kg · ${Fmt.signed(last - first)} kg desde ${Fmt.date(ascending.first().recordedAt)}"
        }

        // Lista (mais recentes primeiro)
        b.weightList.removeAllViews()
        val dim = ContextCompat.getColor(requireContext(), R.color.textDim)
        weights.take(30).forEach { entry ->
            val item = ItemWeightBinding.inflate(layoutInflater, b.weightList, false)
            item.weight.text = "${Fmt.weight(entry.weightKg)} kg"
            item.date.text = Fmt.date(entry.recordedAt)
            item.menu.setOnClickListener { anchor -> showWeightMenu(entry, anchor) }
            item.root.setOnClickListener { editWeight(entry) }
            b.weightList.addView(item.root)
        }
        if (weights.size > 30) {
            val more = TextView(requireContext())
            more.text = "+ ${weights.size - 30} registros anteriores"
            more.setTextColor(dim)
            more.textSize = 12f
            more.setPadding(0, dp(6), 0, 0)
            b.weightList.addView(more)
        }
    }

    private fun setCaloriesSwitch(checked: Boolean) {
        settingCaloriesSwitch = true
        binding.strengthCaloriesSwitch.isChecked = checked
        settingCaloriesSwitch = false
    }

    /** Salva a preferência de calorias da musculação imediatamente, sem tocar no resto do perfil. */
    private fun updateIncludeStrengthCalories(enabled: Boolean) {
        // Escopo da Activity: a gravação não pode ser cancelada ao trocar de aba.
        val appContext = requireContext().applicationContext
        requireActivity().lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { SetRepository.get(appContext).setIncludeStrengthCalories(enabled) }
            }
            result.onSuccess {
                loadedProfile = loadedProfile.copy(includeStrengthCalories = enabled)
            }.onFailure {
                it.printStackTrace()
                if (_binding != null) {
                    toast("Erro ao salvar a preferência")
                    setCaloriesSwitch(loadedProfile.includeStrengthCalories)
                }
            }
        }
    }

    /** Atualiza apenas o estado de seleção dos chips, sem recriar as views. */
    private fun updateSexChips() {
        val b = _binding ?: return
        val selected = selectedSex ?: "Não informar"
        for (i in 0 until b.sexChips.childCount) {
            val child = b.sexChips.getChildAt(i)
            val label = (child as? TextView)?.text?.toString()
            child.isSelected = label == selected
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun saveProfile() {
        val b = _binding ?: return
        val previous = loadedProfile

        val ageText = b.ageInput.textValue()
        val age = if (ageText.isBlank()) null else b.ageInput.intOrNull()
        if (ageText.isNotBlank() && (age == null || age !in 10..120)) {
            toast("Idade inválida")
            return
        }

        val heightText = b.heightInput.textValue()
        val height = if (heightText.isBlank()) null else b.heightInput.doubleOrNull()
        if (heightText.isNotBlank() && (height == null || height !in 80.0..250.0)) {
            toast("Altura inválida (use centímetros)")
            return
        }

        val weightText = b.weightInput.textValue()
        val weight = if (weightText.isBlank()) null else b.weightInput.doubleOrNull()
        if (weightText.isNotBlank() && (weight == null || weight !in 20.0..400.0)) {
            toast("Peso inválido (use kg)")
            return
        }

        b.root.hideKeyboard()
        val now = System.currentTimeMillis()
        val weightChanged = weight != null && (previous.weightKg == null || abs(previous.weightKg - weight) > 0.001)
        val updatedAt = when {
            weightChanged -> now
            weight != null -> previous.weightUpdatedAt ?: now
            else -> previous.weightUpdatedAt
        }

        val updated = Profile(
            name = b.nameInput.textValue().takeIf { it.isNotBlank() },
            age = age,
            sex = selectedSex,
            heightCm = height,
            weightKg = weight ?: previous.weightKg,
            weightUpdatedAt = updatedAt,
            includeStrengthCalories = b.strengthCaloriesSwitch.isChecked
        )

        bg({
            repo.saveProfile(updated)
            if (weightChanged) {
                upsertTodayWeight(weight, now)
            }
        }) {
            toast("Dados salvos")
            clearDirty()
            load()
        }
    }

    private fun clearDirty() {
        dirtyFields.clear()
        sexDirty = false
        caloriesTouched = false
    }

    /** Mantém um único registro de peso por dia. */
    private fun upsertTodayWeight(weightKg: Double, now: Long) {
        val dayStart = Week.startMillis(Week.today())
        val dayEnd = Week.startMillis(Week.today().plusDays(1))
        val todayEntry = repo.weightLog().firstOrNull { it.recordedAt in dayStart until dayEnd }
        if (todayEntry != null) {
            repo.updateWeight(todayEntry.copy(weightKg = weightKg))
        } else {
            repo.addWeight(weightKg, now)
        }
    }

    private fun addWeight() {
        val now = System.currentTimeMillis()
        Dialogs.weight(requireContext(), null, "Hoje, ${Fmt.fullDate(now)}") { value ->
            bg({
                repo.addWeight(value, now)
                repo.saveProfile(repo.profile().copy(weightKg = value, weightUpdatedAt = now))
            }) {
                toast("Peso registrado")
                load()
            }
        }
    }

    private fun editWeight(entry: WeightEntry) {
        Dialogs.weight(requireContext(), entry, "Registro de ${Fmt.date(entry.recordedAt)}") { value ->
            bg({
                repo.updateWeight(entry.copy(weightKg = value))
                syncLatestWeight()
            }) { load() }
        }
    }

    private fun showWeightMenu(entry: WeightEntry, anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, "Editar")
        popup.menu.add(0, 2, 1, "Excluir")
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> editWeight(entry)
                2 -> Dialogs.confirm(
                    requireContext(),
                    "Excluir registro",
                    "O registro de ${Fmt.weight(entry.weightKg)} kg em ${Fmt.date(entry.recordedAt)} será removido.",
                    "Excluir"
                ) {
                    bg({
                        repo.deleteWeight(entry.id)
                        syncLatestWeight()
                    }) { load() }
                }
            }
            true
        }
        popup.show()
    }

    /** O peso do perfil acompanha sempre o registro mais recente do histórico. */
    private fun syncLatestWeight() {
        val latest = repo.weightLog(1).firstOrNull()
        val profile = repo.profile()
        if (latest != null) {
            repo.saveProfile(profile.copy(weightKg = latest.weightKg, weightUpdatedAt = latest.recordedAt))
        } else {
            repo.saveProfile(profile.copy(weightKg = null, weightUpdatedAt = null))
        }
    }

    private fun confirmClear() {
        Dialogs.confirm(
            requireContext(),
            "Apagar todos os dados",
            "Treinos, histórico, cardio, registros de peso e perfil serão removidos deste aparelho. Não é possível desfazer.",
            "Apagar tudo"
        ) {
            bg({ repo.clearAll() }) {
                ActiveSessionService.stop(requireContext())
                toast("Todos os dados foram apagados")
                clearDirty()
                load()
            }
        }
    }
}
