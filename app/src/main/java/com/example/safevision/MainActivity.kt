package com.example.safevision

import android.os.Bundle
import android.util.Log
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.navOptions
import com.example.safevision.data.FirebaseTelemetryRepository
import com.example.safevision.databinding.ActivityMainBinding
import com.example.safevision.location.PhoneLocationTracker
import com.example.safevision.ui.AppViewModel
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    lateinit var appViewModel: AppViewModel
        private set

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.WHITE,
                android.graphics.Color.WHITE
            )
        )

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val locationTracker = PhoneLocationTracker(applicationContext)
        val factory = AppViewModel.Factory({ FirebaseTelemetryRepository() }, locationTracker)
        appViewModel = ViewModelProvider(this, factory)[AppViewModel::class.java]
        val navHost = supportFragmentManager.findFragmentById(R.id.nav_host) as NavHostFragment
        val navController = navHost.navController
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            if (navController.currentDestination?.id == item.itemId) {
                return@setOnItemSelectedListener true
            }
            val options = navOptions {
                launchSingleTop = true
                restoreState = true
                popUpTo(R.id.dashboardFragment) {
                    inclusive = false
                    saveState = true
                }
            }
            try {
                navController.navigate(item.itemId, null, options)
                true
            } catch (error: IllegalArgumentException) {
                Log.w(TAG, "Unable to navigate to bottom item id=${item.itemId}", error)
                false
            }
        }
        var isDashboardVisible = false
        var isSosActive = false

        fun updateStatusBarBackground() {
            binding.statusBarBackground.setBackgroundColor(
                if (isDashboardVisible && isSosActive) {
                    getColor(R.color.critical)
                } else {
                    getColor(R.color.navy)
                }
            )
        }

        navController.addOnDestinationChangedListener { _, destination, _ ->
            isDashboardVisible = destination.id == R.id.dashboardFragment
            binding.bottomNavigation.menu.findItem(destination.id)?.isChecked = true
            binding.bottomNavigation.isVisible = destination.id in setOf(
                R.id.dashboardFragment,
                R.id.sensorDetailFragment,
                R.id.historyFragment
            )
            updateStatusBarBackground()
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.mainContent.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                systemBars.bottom
            )
            binding.statusBarBackground.layoutParams =
                binding.statusBarBackground.layoutParams.apply {
                    height = systemBars.top
                }
            insets
        }

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = true
        }
        lifecycleScope.launch {
            appViewModel.dashboardState.collect { state ->
                isSosActive = state.telemetry.sosStatus?.isActive == true
                updateStatusBarBackground()
            }
        }

    }

    private companion object {
        const val TAG = "MainActivity"
    }
}
