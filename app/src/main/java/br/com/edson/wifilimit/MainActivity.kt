package br.com.edson.wifilimit

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.edson.wifilimit.domain.MeasurementPolicy
import br.com.edson.wifilimit.ui.dashboard.DashboardScreen
import br.com.edson.wifilimit.ui.dashboard.DashboardViewModel
import br.com.edson.wifilimit.ui.theme.WiFiLimitTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: DashboardViewModel = viewModel()
            val state by vm.ui.collectAsStateWithLifecycle()
            val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) vm.startMonitor() else vm.permissionDenied()
            }
            LaunchedEffect(vm) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (isActive) { vm.refresh(); delay(2_000) }
                }
            }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !state.dark
                    isAppearanceLightNavigationBars = !state.dark
                }
            }
            WiFiLimitTheme(state.dark) {
                DashboardScreen(
                    state = state, toggleTheme = vm::toggleTheme, onLimit = vm::setLimit,
                    onExtra = vm::addExtra, onStop = vm::stopMonitor,
                    onReset = vm::resetCounter, onOneMinute = vm::prepareOneMinute,
                    onStart = {
                        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                                this, Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        ) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.startMonitor()
                    },
                    onOpenRouter = { ip ->
                        if (MeasurementPolicy.privateRouterIpv4(ip)) {
                            try {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("http://"+ip+"/")))
                            } catch (_: Exception) {
                                Toast.makeText(this, "Não foi possível abrir o navegador.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                )
            }
        }
    }
}
