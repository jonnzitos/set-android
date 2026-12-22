package com.set.app.ui

import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.set.app.MainActivity
import com.set.app.data.SetRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

abstract class BaseFragment : Fragment() {

    protected val repo: SetRepository by lazy { SetRepository.get(requireContext()) }
    protected val host: MainActivity get() = requireActivity() as MainActivity

    /** Executa trabalho de banco fora da main thread e devolve o resultado na main. */
    protected fun <T> bg(work: () -> T, done: (T) -> Unit) {
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching(work) }
            result.onSuccess { done(it) }.onFailure {
                it.printStackTrace()
                toast("Erro: ${it.message ?: "falha inesperada"}")
            }
        }
    }

    protected fun write(work: () -> Unit, done: () -> Unit = {}) {
        bg({ work() }, { done() })
    }

    protected fun toast(message: String) {
        if (isAdded) Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }
}
