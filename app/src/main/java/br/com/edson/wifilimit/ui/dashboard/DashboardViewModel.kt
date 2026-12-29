package br.com.edson.wifilimit.ui.dashboard

import androidx.lifecycle.ViewModel
import br.com.edson.wifilimit.domain.DailyQuota
import br.com.edson.wifilimit.domain.QuotaEngine
import br.com.edson.wifilimit.domain.QuotaState
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DashboardUiState(
    val quota: DailyQuota,
    val dark: Boolean = true,
)

class DashboardViewModel : ViewModel() {
    // Fixed example, visibly identified in UI. No actual use is collected.
    private val initialQuota = DailyQuota(LocalDate.now(), 120, 78L * 60_000)
    private val _ui = MutableStateFlow(DashboardUiState(initialQuota))
    val ui: StateFlow<DashboardUiState> = _ui.asStateFlow()
    fun toggleTheme() { _ui.value = _ui.value.copy(dark = !_ui.value.dark) }
    fun setDemoLimit(minutes: Int) {
        val next = QuotaEngine.setLimit(QuotaState(_ui.value.quota), minutes).quota
        _ui.value = _ui.value.copy(quota = next)
    }
    fun resetDemo() { _ui.value = _ui.value.copy(quota = initialQuota) }
}
