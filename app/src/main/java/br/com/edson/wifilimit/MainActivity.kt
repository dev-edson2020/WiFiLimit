package br.com.edson.wifilimit

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import br.com.edson.wifilimit.ui.dashboard.DashboardScreen
import br.com.edson.wifilimit.ui.dashboard.DashboardViewModel
import br.com.edson.wifilimit.ui.theme.WiFiLimitTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: DashboardViewModel = viewModel()
            val state by vm.ui.collectAsStateWithLifecycle()
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !state.dark
                    isAppearanceLightNavigationBars = !state.dark
                }
            }
            WiFiLimitTheme(state.dark) {
                DashboardScreen(state, vm::toggleTheme, vm::setDemoLimit, vm::resetDemo)
            }
        }
    }
}
