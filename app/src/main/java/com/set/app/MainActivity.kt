package com.set.app

import android.content.Context
import android.content.Intent
import android.graphics.Outline
import android.graphics.Rect
import android.os.Bundle
import android.view.View
import android.view.ViewOutlineProvider
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnNextLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.set.app.data.SetRepository
import com.set.app.databinding.ActivityMainBinding
import com.set.app.ui.dashboard.DashboardFragment
import com.set.app.ui.profile.ProfileFragment
import com.set.app.ui.session.SessionFragment
import com.set.app.ui.training.TrainingFragment
import java.lang.ref.WeakReference

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var currentTab = R.id.tab_home
    private var imeVisible = false
    private var lastImeBottom = 0
    private var lastFocusedInput: WeakReference<EditText>? = null
    private var pendingFocusRestore: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Contorno arredondado para a sombra da cápsula de vidro da barra inferior.
        binding.bottomNav.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, 40f * resources.displayMetrics.density)
            }
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        setupInsets()
        setupKeyboardHandling()

        // Abas salvas por versões anteriores: Treinos/Cardio viram a aba Treinos e Evolução volta ao Início.
        val savedTab = savedInstanceState?.getInt(KEY_TAB, R.id.tab_home) ?: R.id.tab_home
        currentTab = when (savedTab) {
            R.id.tab_workouts, R.id.tab_cardio -> R.id.tab_training
            R.id.tab_progress -> R.id.tab_home
            else -> if (binding.bottomNav.menu.findItem(savedTab) != null) savedTab else R.id.tab_home
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            if (currentTab == item.itemId && supportFragmentManager.backStackEntryCount == 0 &&
                supportFragmentManager.findFragmentById(R.id.container) != null
            ) {
                return@setOnItemSelectedListener true
            }
            openTab(item.itemId)
            true
        }

        supportFragmentManager.addOnBackStackChangedListener { syncChrome() }

        onBackPressedDispatcher.addCallback(this) {
            when {
                supportFragmentManager.backStackEntryCount > 0 -> supportFragmentManager.popBackStack()
                currentTab == R.id.tab_training -> {
                    val current = supportFragmentManager.findFragmentById(R.id.container)
                    if (current is TrainingFragment && current.handleBack()) {
                        // Consumido: voltou de Cardio para Treinos.
                    } else {
                        binding.bottomNav.selectedItemId = R.id.tab_home
                    }
                }
                currentTab != R.id.tab_home -> binding.bottomNav.selectedItemId = R.id.tab_home
                else -> finish()
            }
        }

        val openRequested = consumeOpenSessionExtra(intent)
        if (savedInstanceState == null) {
            // Abre a aba Início explicitamente: não depende do listener do BottomNavigation.
            openTab(R.id.tab_home)
            if (openRequested || SetRepository.get(this).activeSession() != null) {
                openActiveSession()
            }
        } else {
            if (supportFragmentManager.findFragmentById(R.id.container) == null) {
                openTab(currentTab)
            } else {
                syncChrome()
            }
            if (openRequested) openActiveSession()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Voltar pelo ícone do launcher (ou pela notificação) com treino ativo abre a sessão.
        if (consumeOpenSessionExtra(intent) || isLauncherIntent(intent)) {
            openActiveSession()
        }
    }

    private fun isLauncherIntent(intent: Intent?): Boolean =
        intent?.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)

    /** Lê (e limpa) o extra que a notificação do treino ativo envia. */
    private fun consumeOpenSessionExtra(intent: Intent?): Boolean {
        if (intent?.getBooleanExtra(EXTRA_OPEN_ACTIVE_SESSION, false) != true) return false
        intent.removeExtra(EXTRA_OPEN_ACTIVE_SESSION)
        return true
    }

    /** Abre o treino persistido, se existir. Retorna false quando não há treino ativo. */
    fun openActiveSession(): Boolean {
        val active = SetRepository.get(this).activeSession() ?: return false
        val fm = supportFragmentManager
        val existing = fm.findFragmentByTag(SessionFragment.TAG)
        if (existing != null) {
            if (fm.backStackEntryCount > 0) {
                fm.popBackStack(SessionFragment.TAG, 0)
                fm.executePendingTransactions()
                syncChrome()
            }
            return true
        }
        push(SessionFragment.newInstance(active.workoutId))
        return true
    }

    /**
     * Aplica os insets do sistema e do teclado uma única vez no layout raiz.
     * Os insets são consumidos para que os filhos (ex.: BottomNavigationView) não
     * apliquem padding duplicado. Enquanto o teclado está aberto a barra inferior
     * some e o campo focado é rolado para continuar visível acima do teclado.
     */
    private fun setupInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val keyboardOpen = ime.bottom > 0
            val bottom = maxOf(bars.bottom, ime.bottom)

            if (view.paddingLeft != bars.left || view.paddingTop != bars.top ||
                view.paddingRight != bars.right || view.paddingBottom != bottom
            ) {
                view.setPadding(bars.left, bars.top, bars.right, bottom)
            }

            if (keyboardOpen != imeVisible) {
                imeVisible = keyboardOpen
                if (keyboardOpen) scheduleFocusRecovery() else cancelFocusRestore()
                syncChrome()
            }

            if (keyboardOpen && ime.bottom > lastImeBottom) {
                view.doOnNextLayout { revealFocusedField() }
            }
            lastImeBottom = ime.bottom

            WindowInsetsCompat.CONSUMED
        }
    }

    /**
     * Acompanha o campo de texto focado. Em alguns aparelhos o foco é perdido quando o
     * teclado abre e as teclas digitadas deixam de chegar ao campo. Se, logo após o
     * teclado aparecer, não houver nenhum campo focado, o foco é devolvido ao último
     * EditText e a conexão com o teclado é reiniciada.
     */
    private fun setupKeyboardHandling() {
        binding.root.viewTreeObserver.addOnGlobalFocusChangeListener { _, newFocus ->
            if (newFocus is EditText) {
                cancelFocusRestore()
                lastFocusedInput = WeakReference(newFocus)
            }
        }
    }

    private fun scheduleFocusRecovery() {
        cancelFocusRestore()
        val task = object : Runnable {
            private var attempt = 0

            override fun run() {
                pendingFocusRestore = null
                if (!imeVisible) return
                if (currentFocus !is EditText) {
                    val edit = lastFocusedInput?.get()
                    if (edit != null && edit.isAttachedToWindow && edit.isShown && edit.windowToken != null) {
                        edit.requestFocus()
                        val manager = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                        manager?.restartInput(edit)
                        binding.root.doOnNextLayout { revealFocusedField() }
                    }
                }
                if (attempt < FOCUS_RECOVERY_ATTEMPTS && imeVisible) {
                    attempt++
                    pendingFocusRestore = this
                    binding.root.postDelayed(this, FOCUS_RECOVERY_RETRY_MS)
                }
            }
        }
        pendingFocusRestore = task
        binding.root.postDelayed(task, FOCUS_RESTORE_DELAY_MS)
    }

    private fun cancelFocusRestore() {
        pendingFocusRestore?.let { binding.root.removeCallbacks(it) }
        pendingFocusRestore = null
    }

    /** Rola o campo focado para que fique inteiramente visível acima do teclado. */
    private fun revealFocusedField() {
        if (!imeVisible) return
        val focused = currentFocus
        if (focused !is EditText || !focused.isShown || focused.height == 0) return
        val margin = (FOCUS_SCROLL_MARGIN_DP * resources.displayMetrics.density).toInt()
        val rect = Rect(0, 0, focused.width, focused.height)
        rect.inset(-margin, -margin)
        focused.requestRectangleOnScreen(rect, true)
    }

    private fun hideIme() {
        cancelFocusRestore()
        val focused = currentFocus ?: return
        val manager = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        manager?.hideSoftInputFromWindow(focused.windowToken, 0)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_TAB, currentTab)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        cancelFocusRestore()
        super.onDestroy()
    }

    private fun openTab(tabId: Int) {
        currentTab = tabId
        hideIme()
        supportFragmentManager.popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        val fragment: Fragment = when (tabId) {
            R.id.tab_training -> TrainingFragment()
            R.id.tab_profile -> ProfileFragment()
            else -> DashboardFragment()
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.container, fragment)
            .commitNow()
        syncChrome()
    }

    /** Abre uma tela de detalhe mantendo o botão voltar. */
    fun push(fragment: Fragment) {
        hideIme()
        val tag = if (fragment is SessionFragment) SessionFragment.TAG else null
        supportFragmentManager.beginTransaction()
            .replace(R.id.container, fragment, tag)
            .addToBackStack(tag ?: "detail")
            .commit()
        supportFragmentManager.executePendingTransactions()
        syncChrome()
    }

    /** Troca de aba (usado por atalhos dentro das telas). */
    fun selectTab(tabId: Int) {
        binding.bottomNav.selectedItemId = tabId
    }

    private fun syncChrome() {
        val root = supportFragmentManager.backStackEntryCount == 0
        val showNav = root && !imeVisible
        binding.navBar.visibility = if (showNav) View.VISIBLE else View.GONE
        if (!root) return

        val id = when (supportFragmentManager.findFragmentById(R.id.container)) {
            is DashboardFragment -> R.id.tab_home
            is TrainingFragment -> R.id.tab_training
            is ProfileFragment -> R.id.tab_profile
            else -> currentTab
        }
        currentTab = id
        binding.bottomNav.menu.findItem(id)?.isChecked = true
    }

    companion object {
        const val EXTRA_OPEN_ACTIVE_SESSION = "open_active_session"
        private const val KEY_TAB = "tab"
        private const val FOCUS_RESTORE_DELAY_MS = 120L
        private const val FOCUS_RECOVERY_RETRY_MS = 300L
        private const val FOCUS_RECOVERY_ATTEMPTS = 2
        private const val FOCUS_SCROLL_MARGIN_DP = 16
    }
}
