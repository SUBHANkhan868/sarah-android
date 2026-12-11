package com.subhan.sarah

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.subhan.sarah.services.ServiceController
import com.subhan.sarah.ui.MainViewModel
import com.subhan.sarah.ui.components.SarahBackground
import com.subhan.sarah.ui.screens.AboutScreen
import com.subhan.sarah.ui.screens.MainScreen
import com.subhan.sarah.ui.screens.MemoryScreen
import com.subhan.sarah.ui.screens.OnboardingScreen
import com.subhan.sarah.ui.screens.SettingsScreen
import com.subhan.sarah.ui.theme.SarahTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by vm.settings.collectAsState()
            val s = settings
            SarahTheme(dark = s?.darkMode ?: true) {
                if (s == null) {
                    SarahBackground { }   // DataStore still loading
                } else {
                    SarahNav(vm, startOnboarding = !s.onboardingDone)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Re-evaluate foreground services now that the app is visible (allowed to start them).
        lifecycleScope.launch { ServiceController.sync(this@MainActivity, SarahApp.instance.settings.current()) }
    }
}

@Composable
private fun SarahNav(vm: MainViewModel, startOnboarding: Boolean) {
    val nav = rememberNavController()
    val start = remember { if (startOnboarding) "onboarding" else "main" }

    NavHost(navController = nav, startDestination = start) {
        composable("onboarding") {
            OnboardingScreen(vm) {
                nav.navigate("main") { popUpTo("onboarding") { inclusive = true } }
            }
        }
        composable("main") {
            MainScreen(vm, onOpenSettings = { nav.navigate("settings") })
        }
        composable("settings") {
            SettingsScreen(
                vm,
                onBack = { nav.popBackStack() },
                onOpenMemory = { nav.navigate("memory") },
                onOpenAbout = { nav.navigate("about") }
            )
        }
        composable("memory") { MemoryScreen(vm) { nav.popBackStack() } }
        composable("about") { AboutScreen { nav.popBackStack() } }
    }
}
