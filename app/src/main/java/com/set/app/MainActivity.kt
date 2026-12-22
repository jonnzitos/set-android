package com.set.app

import android.os.Bundle
import android.view.View
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.set.app.databinding.ActivityMainBinding
import com.set.app.ui.cardio.CardioFragment
import com.set.app.ui.dashboard.DashboardFragment
import com.set.app.ui.profile.ProfileFragment
import com.set.app.ui.progress.ProgressFragment
import com.set.app.ui.workouts.WorkoutsFragment

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var currentTab = R.id.tab_home

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            insets
        }

        currentTab = savedInstanceState?.getInt(KEY_TAB, R.id.tab_home) ?: R.id.tab_home

        binding.bottomNav.setOnItemSelectedListener { item ->
            if (currentTab == item.itemId && supportFragmentManager.backStackEntryCount == 0) {
                return@setOnItemSelectedListener true
            }
            openTab(item.itemId)
            true
        }

        supportFragmentManager.addOnBackStackChangedListener { syncChrome() }

        onBackPressedDispatcher.addCallback(this) {
            when {
                supportFragmentManager.backStackEntryCount > 0 -> supportFragmentManager.popBackStack()
                currentTab != R.id.tab_home -> binding.bottomNav.selectedItemId = R.id.tab_home
                else -> finish()
            }
        }

        if (savedInstanceState == null) {
            binding.bottomNav.selectedItemId = R.id.tab_home
        } else {
            syncChrome()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_TAB, currentTab)
        super.onSaveInstanceState(outState)
    }

    private fun openTab(tabId: Int) {
        currentTab = tabId
        supportFragmentManager.popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        val fragment: Fragment = when (tabId) {
            R.id.tab_workouts -> WorkoutsFragment()
            R.id.tab_cardio -> CardioFragment()
            R.id.tab_progress -> ProgressFragment()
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
        supportFragmentManager.beginTransaction()
            .replace(R.id.container, fragment)
            .addToBackStack("detail")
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
        binding.bottomNav.visibility = if (root) View.VISIBLE else View.GONE
        if (!root) return

        val id = when (supportFragmentManager.findFragmentById(R.id.container)) {
            is DashboardFragment -> R.id.tab_home
            is WorkoutsFragment -> R.id.tab_workouts
            is CardioFragment -> R.id.tab_cardio
            is ProgressFragment -> R.id.tab_progress
            is ProfileFragment -> R.id.tab_profile
            else -> currentTab
        }
        currentTab = id
        binding.bottomNav.menu.findItem(id)?.isChecked = true
    }

    companion object {
        private const val KEY_TAB = "tab"
    }
}
