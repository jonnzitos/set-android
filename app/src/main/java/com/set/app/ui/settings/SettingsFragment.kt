package com.set.app.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import com.set.app.ActiveSessionService
import com.set.app.data.Profile
import com.set.app.data.SetRepository
import com.set.app.databinding.FragmentSettingsBinding
import com.set.app.ui.BaseFragment
import com.set.app.ui.Dialogs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Configurações: preferência de calorias da musculação e apagar todos os dados. */
class SettingsFragment : BaseFragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private var settingCaloriesSwitch = false
    private var loadedIncludeStrengthCalories = Profile().includeStrengthCalories

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.backButton.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
        binding.clearData.setOnClickListener { confirmClear() }
        binding.strengthCaloriesSwitch.setOnCheckedChangeListener { _, checked ->
            if (!settingCaloriesSwitch) updateIncludeStrengthCalories(checked)
        }
        binding.aboutVersion.text = "Set ${appVersionName()} · funciona 100% offline, sem conta e sem servidores. " +
            "Todos os dados ficam somente neste aparelho."
    }

    private fun appVersionName(): String = runCatching {
        val context = requireContext()
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty()

    override fun onResume() {
        super.onResume()
        if (_binding != null) load()
    }

    private fun load() {
        bg({ repo.profile().includeStrengthCalories }) { enabled ->
            loadedIncludeStrengthCalories = enabled
            setCaloriesSwitch(enabled)
        }
    }

    private fun setCaloriesSwitch(checked: Boolean) {
        settingCaloriesSwitch = true
        binding.strengthCaloriesSwitch.isChecked = checked
        settingCaloriesSwitch = false
    }

    /** Salva a preferência de calorias da musculação imediatamente. */
    private fun updateIncludeStrengthCalories(enabled: Boolean) {
        // Escopo da Activity: a gravação não pode ser cancelada ao sair da tela.
        val appContext = requireContext().applicationContext
        requireActivity().lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { SetRepository.get(appContext).setIncludeStrengthCalories(enabled) }
            }
            result.onSuccess {
                loadedIncludeStrengthCalories = enabled
            }.onFailure {
                it.printStackTrace()
                if (_binding != null) {
                    toast("Erro ao salvar a preferência")
                    setCaloriesSwitch(loadedIncludeStrengthCalories)
                }
            }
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
                loadedIncludeStrengthCalories = Profile().includeStrengthCalories
                setCaloriesSwitch(loadedIncludeStrengthCalories)
            }
        }
    }
}
