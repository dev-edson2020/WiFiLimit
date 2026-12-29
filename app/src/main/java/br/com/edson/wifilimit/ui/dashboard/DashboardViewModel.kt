package br.com.edson.wifilimit.ui.dashboard

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.edson.wifilimit.domain.DailyQuota
import br.com.edson.wifilimit.monitor.MonitorState
import br.com.edson.wifilimit.monitor.QuotaRuntime
import br.com.edson.wifilimit.monitor.WifiUsageService
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DashboardUiState(
    val quota: DailyQuota = DailyQuota(LocalDate.now()),
    val dark: Boolean = true,
    val monitor: MonitorState = MonitorState(),
)

class DashboardViewModel(app: Application) : AndroidViewModel(app) {
    private val preferences = app.getSharedPreferences("display", Context.MODE_PRIVATE)
    private val _ui = MutableStateFlow(DashboardUiState(dark = preferences.getBoolean("dark", true)))
    val ui: StateFlow<DashboardUiState> = _ui.asStateFlow()

    init {
        QuotaRuntime.initialize(app)
        viewModelScope.launch {
            QuotaRuntime.state.collect { state ->
                _ui.value = _ui.value.copy(quota = state.quota, monitor = state)
            }
        }
    }
    fun toggleTheme() {
        val dark = !_ui.value.dark
        preferences.edit().putBoolean("dark", dark).apply()
        _ui.value = _ui.value.copy(dark = dark)
    }
    fun refresh() { QuotaRuntime.refresh(getApplication(), false) }
    fun setLimit(minutes: Int) { QuotaRuntime.setLimit(minutes); recheck() }
    fun addExtra() { QuotaRuntime.addTime(15); recheck() }
    fun resetCounter() { QuotaRuntime.resetForTest(); recheck() }
    fun prepareOneMinute() { QuotaRuntime.resetForTest(oneMinute = true); recheck() }
    fun permissionDenied() { QuotaRuntime.note("Ative as notificações para manter a medição visível.") }
    fun vpnDenied() { QuotaRuntime.note("O controle não foi iniciado. A autorização de VPN é necessária.") }
    fun startMonitor(protection: Boolean) {
        val app = getApplication<Application>()
        if (!WifiUsageService.notificationsAvailable(app)) {
            permissionDenied()
            return
        }
        if (protection && VpnService.prepare(app) != null) { vpnDenied(); return }
        if (!QuotaRuntime.pendingStart()) return
        try {
            ContextCompat.startForegroundService(app, Intent(app, WifiUsageService::class.java).setAction(WifiUsageService.ACTION_START).putExtra(WifiUsageService.EXTRA_PROTECTION, protection))
        } catch (_: Exception) {
            QuotaRuntime.stopped("O Android não permitiu iniciar a medição.")
        }
    }
    private fun recheck() {
        val app = getApplication<Application>()
        if (!QuotaRuntime.state.value.running) return
        // The running foreground service also reconciles on its one-second watchdog.
        runCatching { app.startService(Intent(app, WifiUsageService::class.java).setAction(WifiUsageService.ACTION_RECHECK)) }
    }
    fun stopMonitor() {
        val app = getApplication<Application>()
        try {
            app.startService(Intent(app, WifiUsageService::class.java).setAction(WifiUsageService.ACTION_STOP))
        } catch (_: Exception) {
            val stopped = runCatching { app.stopService(Intent(app, WifiUsageService::class.java)) }.getOrDefault(false)
            if (!stopped) QuotaRuntime.note("Use Parar controle na notificação ou desconecte a VPN no Android.")
        }
    }
}
