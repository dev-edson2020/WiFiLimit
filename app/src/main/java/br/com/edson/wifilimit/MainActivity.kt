package br.com.edson.wifilimit

import android.Manifest
import android.app.Activity
import android.net.VpnService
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModelProvider
import br.com.edson.wifilimit.domain.MeasurementPolicy
import br.com.edson.wifilimit.monitor.NetworkReader
import br.com.edson.wifilimit.ui.dashboard.DashboardScreen
import br.com.edson.wifilimit.ui.dashboard.DashboardViewModel
import br.com.edson.wifilimit.ui.dashboard.ParentAction
import br.com.edson.wifilimit.ui.theme.WiFiLimitTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

class MainActivity : ComponentActivity() {
    private val dashboardVm: DashboardViewModel by lazy {
        ViewModelProvider(this)[DashboardViewModel::class.java]
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN) dashboardVm.openHome()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm = dashboardVm
            val state by vm.ui.collectAsStateWithLifecycle()
            var requestedProtection by rememberSaveable { mutableStateOf(false) }
            // Samsung and other OEMs may deliver permission results before
            // the Activity is resumed. Wait until foreground start is allowed.
            fun whenResumed(action: () -> Unit) {
                lifecycleScope.launch {
                    lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                    action()
                }
            }
            val vpnPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == Activity.RESULT_OK) whenResumed { vm.startMonitor(true) }
                else vm.vpnDenied()
            }
            fun continueStart(protection: Boolean) {
                if (!protection) { vm.startMonitor(false); return }
                if (NetworkReader.read(this@MainActivity).vpn) {
                    Toast.makeText(this@MainActivity, "Desconecte a outra VPN antes de iniciar o controle.", Toast.LENGTH_LONG).show()
                    vm.startFailed("Desconecte a outra VPN antes de iniciar o controle.")
                    return
                }
                try {
                    val request = VpnService.prepare(this@MainActivity)
                    if (request == null) vm.startMonitor(true) else vpnPermission.launch(request)
                } catch (_: Exception) { vm.vpnDenied() }
            }
            val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) whenResumed { continueStart(requestedProtection) } else vm.permissionDenied()
            }
            DisposableEffect(vm) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> vm.onForeground()
                        Lifecycle.Event.ON_STOP -> if (!isChangingConfigurations) vm.onBackground()
                        else -> Unit
                    }
                }
                lifecycle.addObserver(observer)
                onDispose { lifecycle.removeObserver(observer) }
            }
            LaunchedEffect(vm) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (isActive) { vm.refresh(); delay(2_000) }
                }
            }
            LaunchedEffect(vm) {
                vm.startRequests.collect { protection ->
                    requestedProtection = protection
                    whenResumed {
                        try {
                            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                                    this@MainActivity, Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            ) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else continueStart(protection)
                        } catch (_: Exception) {
                            vm.startFailed("Não foi possível abrir a autorização do Android. Tente novamente.")
                        }
                    }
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
                    state = state, toggleTheme = vm::toggleTheme,
                    onLimit = { vm.request(ParentAction.SetLimit(it)) },
                    onExtra = { vm.request(ParentAction.AddExtra(it)) },
                    onClearExtra = { vm.request(ParentAction.ClearExtra) },
                    onClearHistory = { vm.request(ParentAction.ClearHistory) },
                    onSupervisedMode = { vm.request(ParentAction.SetSupervisedMode(it)) },
                    onLockParent = { vm.request(ParentAction.LockParent) },
                    onUnlockParent = { vm.request(ParentAction.OpenParent) },
                    onNavigate = vm::navigate,
                    onBack = { if (!vm.backPressed()) finish() },
                    onSchedule = { vm.request(ParentAction.SetSchedule(it)) },
                    onManualPause = { vm.request(ParentAction.ManualPause(it)) },
                    onStop = { vm.request(ParentAction.Stop) },
                    onReset = { vm.request(ParentAction.Reset) },
                    onOneMinute = { vm.request(ParentAction.OneMinute) },
                    onStart = { vm.request(ParentAction.Start(it)) },
                    onConfigurePin = { vm.request(ParentAction.ConfigurePin) },
                    onChangePin = { vm.request(ParentAction.ChangePin) },
                    onRemovePin = { vm.request(ParentAction.RemovePin) },
                    onPinSubmit = vm::submitPin,
                    onPinCancel = vm::cancelPin,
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
