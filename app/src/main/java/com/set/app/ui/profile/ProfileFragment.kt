package com.set.app.ui.profile

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.PopupMenu
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.set.app.ActiveSessionService
import com.set.app.R
import com.set.app.data.CardioEntry
import com.set.app.data.HistorySet
import com.set.app.data.Profile
import com.set.app.data.Session
import com.set.app.data.SetRepository
import com.set.app.data.WeightEntry
import com.set.app.databinding.FragmentProfileBinding
import com.set.app.databinding.ItemRecordBinding
import com.set.app.databinding.ItemWeightBinding
import com.set.app.domain.Fmt
import com.set.app.domain.ProfileStats
import com.set.app.domain.Week
import com.set.app.domain.WeightPeriod
import com.set.app.ui.BaseFragment
import com.set.app.ui.Dialogs
import com.set.app.ui.bindChips
import com.set.app.ui.common.BarChartView
import com.set.app.ui.common.LineChartView
import com.set.app.ui.doubleOrNull
import com.set.app.ui.hideKeyboard
import com.set.app.ui.intOrNull
import com.set.app.ui.showIf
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

    private var selectedPeriod = WeightPeriod.D90
    private var showAllWeights = false
    private var allWeights: List<WeightEntry> = emptyList()

    /** Imagens já carregadas, para não decodificar de novo a cada retorno à aba. */
    private var loadedAvatarPath: String? = null
    private var loadedBannerPath: String? = null
    private var loadedAvatar: Bitmap? = null
    private var loadedBanner: Bitmap? = null

    private val pickAvatar = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) saveImage(uri, avatar = true)
    }

    private val pickBanner = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) saveImage(uri, avatar = false)
    }

    private data class ProfileData(
        val profile: Profile,
        val weights: List<WeightEntry>,
        val sessions: List<Session>,
        val cardio: List<CardioEntry>,
        val history: List<HistorySet>,
        val avatarChanged: Boolean,
        val avatarBitmap: Bitmap?,
        val bannerChanged: Boolean,
        val bannerBitmap: Bitmap?
    )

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
        savedInstanceState?.let {
            selectedPeriod = WeightPeriod.entries.getOrElse(it.getInt(KEY_PERIOD, selectedPeriod.ordinal)) { selectedPeriod }
            showAllWeights = it.getBoolean(KEY_SHOW_ALL, false)
        }
        b.saveButton.setOnClickListener { saveProfile() }
        b.addWeight.setOnClickListener { addWeight() }
        b.clearData.setOnClickListener { confirmClear() }
        b.editButton.setOnClickListener { scrollToPersonalData() }
        b.avatarContainer.setOnClickListener { showImageMenu(avatar = true) }
        b.bannerButton.setOnClickListener { showImageMenu(avatar = false) }
        b.weightMore.setOnClickListener {
            showAllWeights = !showAllWeights
            renderWeights()
        }

        b.aboutVersion.text = "Set ${appVersionName()} · funciona 100% offline, sem conta e sem servidores. " +
            "Todos os dados ficam somente neste aparelho."
        b.streakLabel.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_fitness, 0, 0, 0)
        b.streakLabel.compoundDrawableTintList = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.text))
        b.streakLabel.compoundDrawablePadding = dp(6)

        trackDirty(b.nameInput)
        trackDirty(b.ageInput)
        trackDirty(b.heightInput)
        trackDirty(b.weightInput)

        b.sexChips.bindChips(sexOptions, selectedSex ?: "Não informar") { label ->
            selectedSex = if (label == "Não informar") null else label
            sexDirty = true
            updateChipsSelection(b.sexChips, label)
        }
        updateChipsSelection(b.sexChips, selectedSex ?: "Não informar")
        setupPeriodChips()

        b.strengthCaloriesSwitch.setOnCheckedChangeListener { _, checked ->
            if (!settingCaloriesSwitch) {
                caloriesTouched = true
                updateIncludeStrengthCalories(checked)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_PERIOD, selectedPeriod.ordinal)
        outState.putBoolean(KEY_SHOW_ALL, showAllWeights)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) load()
    }

    private fun appVersionName(): String = runCatching {
        val context = requireContext()
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty()

    private fun load() {
        val context = requireContext().applicationContext
        val cachedAvatarPath = loadedAvatarPath
        val cachedBannerPath = loadedBannerPath
        bg({
            val profile = repo.profile()
            val avatarChanged = profile.avatarPath != cachedAvatarPath
            val bannerChanged = profile.bannerPath != cachedBannerPath
            ProfileData(
                profile = profile,
                weights = repo.weightLog(10_000),
                sessions = repo.sessions(10_000),
                cardio = repo.cardioEntries(10_000),
                history = repo.historySets(),
                avatarChanged = avatarChanged,
                avatarBitmap = if (avatarChanged) ProfileImages.loadAvatar(profile.avatarPath) else null,
                bannerChanged = bannerChanged,
                bannerBitmap = if (bannerChanged) ProfileImages.loadBanner(profile.bannerPath) else null
            )
        }) { data -> render(data) }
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

    private fun render(data: ProfileData) {
        val b = _binding ?: return
        val profile = data.profile
        loadedProfile = profile
        if (!sexDirty) selectedSex = profile.sex

        b.nameInput.setIfClean(profile.name.orEmpty())
        b.ageInput.setIfClean(profile.age?.toString().orEmpty())
        b.heightInput.setIfClean(profile.heightCm?.let { Fmt.weight(it) }.orEmpty())
        b.weightInput.setIfClean(profile.weightKg?.let { Fmt.weight(it) }.orEmpty())
        b.weightUpdatedLabel.text = profile.weightUpdatedAt
            ?.let { "Última atualização do peso: ${Fmt.date(it)}" }
            ?: "Peso ainda não registrado"
        updateChipsSelection(b.sexChips, selectedSex ?: "Não informar")
        if (!caloriesTouched) setCaloriesSwitch(profile.includeStrengthCalories)

        if (data.avatarChanged) {
            loadedAvatarPath = profile.avatarPath
            loadedAvatar = data.avatarBitmap
            applyAvatar()
        }
        if (data.bannerChanged) {
            loadedBannerPath = profile.bannerPath
            loadedBanner = data.bannerBitmap
            applyBanner()
        }

        renderHeader(profile, data.sessions, data.cardio, data.weights)
        allWeights = data.weights
        renderWeights()
        renderVolume(data.sessions)
        renderRecords(data.history)
    }

    // ------------------------------------------------------------- cabeçalho

    private fun renderHeader(
        profile: Profile,
        sessions: List<Session>,
        cardio: List<CardioEntry>,
        weights: List<WeightEntry>
    ) {
        val b = _binding ?: return

        b.profileName.text = profile.name?.takeIf { it.isNotBlank() } ?: "Seu perfil"
        val details = buildList {
            profile.age?.let { add("$it anos") }
            profile.heightCm?.let { add("${Fmt.weight(it)} cm") }
            profile.sex?.let { add(it) }
        }
        b.profileSubtitle.text = if (details.isEmpty()) {
            "Complete seus dados para deixar o perfil com a sua cara"
        } else {
            details.joinToString(" · ")
        }

        val summary = ProfileStats.summary(sessions, cardio, weights)
        b.statWorkouts.text = summary.workoutCount.toString()
        b.statVolume.text = compactKg(summary.totalVolumeKg)
        b.statCardio.text = compactNumber(summary.cardioMinutes)
        b.statWeight.text = summary.currentWeightKg?.let { Fmt.weight(it) } ?: "—"
        b.statWeightLabel.text = summary.weightChangeKg
            ?.let { "kg · ${Fmt.signed(it)}" }
            ?: "peso kg"

        val streak = ProfileStats.weekStreak(sessions)
        b.streakLabel.text = when {
            streak <= 0 -> "Comece uma sequência esta semana"
            streak == 1 -> "1 semana seguida treinando"
            else -> "$streak semanas seguidas treinando"
        }
    }

    private fun compactKg(value: Double): String = when {
        value >= 1_000_000 -> Fmt.num(value / 1_000_000, 1) + "M"
        value >= 10_000 -> Fmt.num(value / 1_000, 1) + "k"
        else -> Fmt.kcal(value)
    }

    private fun compactNumber(value: Double): String = when {
        value >= 1_000_000 -> Fmt.num(value / 1_000_000, 1) + "M"
        value >= 10_000 -> Fmt.num(value / 1_000, 1) + "k"
        else -> Fmt.kcal(value)
    }

    // --------------------------------------------------------------- imagens

    private fun applyAvatar() {
        val b = _binding ?: return
        val bitmap = loadedAvatar
        if (bitmap != null) {
            b.avatarImage.setImageBitmap(bitmap)
            // Pequena margem para o anel de vidro do fundo continuar visível ao redor da foto.
            val ring = dp(3)
            b.avatarImage.setPadding(ring, ring, ring, ring)
            b.avatarImage.imageTintList = null
            b.avatarImage.scaleType = ImageView.ScaleType.CENTER_CROP
        } else {
            b.avatarImage.setImageResource(R.drawable.ic_person)
            b.avatarImage.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.textDim))
            val pad = dp(26)
            b.avatarImage.setPadding(pad, pad, pad, pad)
            b.avatarImage.scaleType = ImageView.ScaleType.CENTER_INSIDE
        }
    }

    private fun applyBanner() {
        val b = _binding ?: return
        val bitmap = loadedBanner
        // Sem imagem o background em degradê (@drawable/bg_banner_default) aparece.
        if (bitmap != null) b.bannerImage.setImageBitmap(bitmap) else b.bannerImage.setImageDrawable(null)
    }

    private fun showImageMenu(avatar: Boolean) {
        val anchor = if (avatar) binding.avatarContainer else binding.bannerButton
        val hasImage = if (avatar) loadedProfile.avatarPath != null else loadedProfile.bannerPath != null
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, if (avatar) "Escolher foto" else "Escolher imagem")
        if (hasImage) popup.menu.add(0, 2, 1, if (avatar) "Remover foto" else "Remover banner")
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> if (avatar) pickAvatar.launch("image/*") else pickBanner.launch("image/*")
                2 -> removeImage(avatar)
            }
            true
        }
        popup.show()
    }

    private fun saveImage(uri: Uri, avatar: Boolean) {
        val context = requireContext().applicationContext
        val oldPath = if (avatar) loadedProfile.avatarPath else loadedProfile.bannerPath
        bg({
            val path = if (avatar) ProfileImages.saveAvatar(context, uri) else ProfileImages.saveBanner(context, uri)
            checkNotNull(path) { "Não foi possível ler a imagem" }
            if (avatar) repo.setAvatarPath(path) else repo.setBannerPath(path)
            if (!oldPath.isNullOrBlank() && oldPath != path) ProfileImages.delete(oldPath)
            path
        }) { path ->
            loadedProfile = if (avatar) loadedProfile.copy(avatarPath = path) else loadedProfile.copy(bannerPath = path)
            toast(if (avatar) "Foto atualizada" else "Banner atualizado")
            load()
        }
    }

    private fun removeImage(avatar: Boolean) {
        val oldPath = if (avatar) loadedProfile.avatarPath else loadedProfile.bannerPath
        bg({
            if (avatar) repo.setAvatarPath(null) else repo.setBannerPath(null)
            ProfileImages.delete(oldPath)
        }) {
            loadedProfile = if (avatar) loadedProfile.copy(avatarPath = null) else loadedProfile.copy(bannerPath = null)
            toast(if (avatar) "Foto removida" else "Banner removido")
            load()
        }
    }

    // --------------------------------------------------------------- peso

    private fun setupPeriodChips() {
        val b = _binding ?: return
        val labels = WeightPeriod.entries.map { periodLabel(it) }
        b.weightPeriodChips.bindChips(labels, periodLabel(selectedPeriod)) { label ->
            selectedPeriod = WeightPeriod.entries.firstOrNull { periodLabel(it) == label } ?: selectedPeriod
            updateChipsSelection(b.weightPeriodChips, label)
            renderWeights()
        }
    }

    private fun periodLabel(period: WeightPeriod): String = when (period) {
        WeightPeriod.D30 -> "30 dias"
        WeightPeriod.D90 -> "3 meses"
        WeightPeriod.D180 -> "6 meses"
        WeightPeriod.D365 -> "1 ano"
        WeightPeriod.ALL -> "Tudo"
    }

    private fun renderWeights() {
        val b = _binding ?: return
        val filtered = ProfileStats.filterWeights(allWeights, selectedPeriod)

        b.weightChart.setEmptyText(
            if (allWeights.isEmpty()) "Registre seu peso para ver a evolução"
            else "Sem registros neste período"
        )
        b.weightChart.setPoints(filtered.map {
            LineChartView.Point(Fmt.shortDate(it.recordedAt), it.weightKg)
        })
        b.weightSummary.text = when {
            filtered.isEmpty() && allWeights.isEmpty() -> "Nenhum registro de peso"
            filtered.isEmpty() -> "Nenhum registro no período selecionado"
            else -> {
                val first = filtered.first()
                val last = filtered.last()
                "Atual: ${Fmt.weight(last.weightKg)} kg · ${Fmt.signed(last.weightKg - first.weightKg)} kg " +
                    "desde ${Fmt.date(first.recordedAt)}"
            }
        }

        val desc = filtered.sortedByDescending { it.recordedAt }
        val visible = if (showAllWeights) desc else desc.take(6)
        b.weightList.removeAllViews()
        visible.forEach { entry ->
            val item = ItemWeightBinding.inflate(layoutInflater, b.weightList, false)
            item.weight.text = "${Fmt.weight(entry.weightKg)} kg"
            item.date.text = Fmt.date(entry.recordedAt)
            item.menu.setOnClickListener { anchor -> showWeightMenu(entry, anchor) }
            item.root.setOnClickListener { editWeight(entry) }
            b.weightList.addView(item.root)
        }
        b.weightMore.showIf(desc.size > 6)
        b.weightMore.text = if (showAllWeights) "Mostrar menos" else "Ver todos os ${desc.size} registros"
    }

    private fun renderVolume(sessions: List<Session>) {
        val b = _binding ?: return
        val weeks = ProfileStats.weeklyVolume(sessions, 8)
        b.volumeChart.setEmptyText("Sem treinos nas últimas 8 semanas")
        b.volumeChart.setBars(weeks.map {
            BarChartView.Bar(Fmt.dayMonth(it.weekStart), it.volumeKg)
        })
        if (weeks.isEmpty()) {
            b.volumeSummary.text = "Nenhum treino registrado"
            return
        }
        val from = Week.startMillis(weeks.first().weekStart)
        val inRange = sessions.filter { it.finishedAt >= from }
        val totalVolume = weeks.sumOf { it.volumeKg }
        b.volumeSummary.text = if (inRange.isEmpty()) {
            "Nenhum treino nas últimas 8 semanas"
        } else {
            val count = inRange.size
            "$count ${if (count == 1) "treino" else "treinos"} · ${Fmt.kcal(totalVolume)} kg " +
                "nas últimas 8 semanas"
        }
    }

    private fun renderRecords(history: List<HistorySet>) {
        val b = _binding ?: return
        val records = ProfileStats.records(history, 5)
        b.recordsList.removeAllViews()
        b.recordsEmpty.showIf(records.isEmpty())
        val accent = ContextCompat.getColor(requireContext(), R.color.text)
        val muted = ContextCompat.getColor(requireContext(), R.color.textMuted)
        records.forEach { record ->
            val item = ItemRecordBinding.inflate(layoutInflater, b.recordsList, false)
            item.name.text = record.name
            item.detail.text = "Máx. ${Fmt.weight(record.maxWeightKg)} kg × ${record.repsAtMax} · " +
                "1RM ~${Fmt.weight(record.estimatedOneRmKg)} kg"
            val positive = record.gainKg > 0.001
            item.gain.text = when {
                record.gainKg > 0.001 -> "+${Fmt.weight(record.gainKg)} kg"
                record.gainKg < -0.001 -> "${Fmt.weight(record.gainKg)} kg"
                else -> "—"
            }
            item.gain.setTextColor(if (positive) accent else muted)
            b.recordsList.addView(item.root)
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
    private fun updateChipsSelection(container: ViewGroup, selectedLabel: String) {
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i)
            val label = (child as? TextView)?.text?.toString()
            child.isSelected = label == selectedLabel
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun scrollToPersonalData() {
        val b = _binding ?: return
        val content = b.personalCard.parent as? View ?: return
        val target = (content.top + b.personalCard.top - dp(12)).coerceAtLeast(0)
        b.profileScroll.post { b.profileScroll.smoothScrollTo(0, target) }
    }

    // ------------------------------------------------------------- dados pessoais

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
            includeStrengthCalories = b.strengthCaloriesSwitch.isChecked,
            avatarPath = previous.avatarPath,
            bannerPath = previous.bannerPath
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
            "Treinos, histórico, cardio, registros de peso, perfil, foto e banner serão removidos deste aparelho. Não é possível desfazer.",
            "Apagar tudo"
        ) {
            bg({ repo.clearAll() }) {
                ActiveSessionService.stop(requireContext())
                toast("Todos os dados foram apagados")
                clearDirty()
                loadedProfile = Profile()
                showAllWeights = false
                load()
            }
        }
    }

    companion object {
        private const val KEY_PERIOD = "weight_period"
        private const val KEY_SHOW_ALL = "show_all_weights"
    }
}
