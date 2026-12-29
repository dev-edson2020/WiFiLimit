package br.com.edson.wifilimit.ui.dashboard

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.edson.wifilimit.domain.DailyQuota
import br.com.edson.wifilimit.domain.WeeklySchedule
import br.com.edson.wifilimit.domain.ParentTab
import br.com.edson.wifilimit.domain.ParentNavigation
import br.com.edson.wifilimit.domain.ParentBack
import br.com.edson.wifilimit.domain.EntrySurface
import br.com.edson.wifilimit.monitor.MonitorState
import br.com.edson.wifilimit.monitor.QuotaRuntime
import br.com.edson.wifilimit.monitor.WifiUsageService
import br.com.edson.wifilimit.security.ParentPinStore
import br.com.edson.wifilimit.security.PinPolicy
import br.com.edson.wifilimit.security.PinResult
import java.time.LocalDate
import android.os.SystemClock
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class ParentAction(val label: String) {
    data class SetLimit(val minutes: Int) : ParentAction("Alterar limite diário")
    data class Start(val protection: Boolean) : ParentAction("Iniciar controle")
    data class SetSchedule(val schedule: WeeklySchedule) : ParentAction("Alterar agendamento")
    data class ManualPause(val paused: Boolean) : ParentAction(if (paused) "Pausar Wi-Fi" else "Retirar pausa manual")
    data object Stop : ParentAction("Parar controle")
    data class AddExtra(val minutes: Int) : ParentAction("Adicionar tempo")
    data object ClearExtra : ParentAction("Retirar tempo extra")
    data object Reset : ParentAction("Zerar contador")
    data object OneMinute : ParentAction("Preparar teste de um minuto")
    data object ConfigurePin : ParentAction("Configurar PIN")
    data object ChangePin : ParentAction("Alterar PIN")
    data object RemovePin : ParentAction("Remover PIN")
    data object ClearHistory : ParentAction("Limpar histórico dos dias anteriores")
    data object OpenParent : ParentAction("Acessar área do responsável")
    data object LockParent : ParentAction("Bloquear área do responsável")
    data class SetSupervisedMode(val enabled: Boolean) : ParentAction(if (enabled) "Ativar modo supervisionado" else "Desativar modo supervisionado")
}
enum class PinPromptMode { VERIFY, CREATE, CHANGE }
data class PinPrompt(
    val mode: PinPromptMode,
    val label: String,
    val busy: Boolean = false,
    val error: String? = null,
)
data class DashboardUiState(
    val quota: DailyQuota = DailyQuota(LocalDate.now()),
    val dark: Boolean = true,
    val monitor: MonitorState = MonitorState(),
    val pinConfigured: Boolean = false,
    val parentLocked: Boolean = false,
    val supervisedMode: Boolean = false,
    val activeTab: ParentTab = ParentTab.HOME,
    val entryRevision: Long = 0L,
    val pinPrompt: PinPrompt? = null,
    val vpnDisclosureAccepted: Boolean = false,
) {
    val entrySurface: EntrySurface get() = ParentNavigation.surface(pinConfigured, !parentLocked, supervisedMode)
}

class DashboardViewModel(app: Application) : AndroidViewModel(app) {
    private val preferences = app.getSharedPreferences("display", Context.MODE_PRIVATE)
    private val pins = ParentPinStore(app)
    // New key on purpose: 0.8/0.9 treated every locked PIN as supervised.
    // Do not migrate that ambiguous state into a deliberate child-device choice.
    private val supervisionKey = "supervision_enabled_v2"
    private val initiallyConfigured = pins.configured()
    private val initiallySupervised = initiallyConfigured && preferences.getBoolean(supervisionKey, false)
    private val _ui = MutableStateFlow(DashboardUiState(
        dark = preferences.getBoolean("dark", true),
        pinConfigured = initiallyConfigured, parentLocked = initiallyConfigured,
        supervisedMode = initiallySupervised,
        vpnDisclosureAccepted = preferences.getBoolean("vpn_disclosure_accepted_v1", false),
        pinPrompt = if (initiallyConfigured && !initiallySupervised) PinPrompt(PinPromptMode.VERIFY, ParentAction.OpenParent.label) else null
    ))
    val ui: StateFlow<DashboardUiState> = _ui.asStateFlow()
    private var authenticatedRecord: String? = null
    private var sessionEpoch = 0L
    private var backgroundAt: Long? = null
    private var backgroundLock: Job? = null
    private var expectedChangeRecord: String? = null
    private val startChannel = Channel<Boolean>(Channel.BUFFERED)
    val startRequests = startChannel.receiveAsFlow()
    private var authorizedStart: Boolean? = null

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

    /** A PIN unlocks the responsible-adult area, never an individual action. */
    fun request(action: ParentAction) {
        if (_ui.value.pinPrompt != null) return
        val configured = pins.configured()
        _ui.value = _ui.value.copy(pinConfigured = configured)
        if (configured && !pins.matchesRecord(authenticatedRecord)) {
            lockSession()
            if (action == ParentAction.OpenParent)
                _ui.value = _ui.value.copy(pinPrompt = PinPrompt(PinPromptMode.VERIFY, action.label))
            return
        }
        when (action) {
            ParentAction.ConfigurePin -> if (!configured)
                _ui.value = _ui.value.copy(pinPrompt = PinPrompt(PinPromptMode.CREATE, action.label))
            ParentAction.ChangePin -> if (configured) {
                expectedChangeRecord = authenticatedRecord
                _ui.value = _ui.value.copy(pinPrompt = PinPrompt(PinPromptMode.CHANGE, "Definir novo PIN"))
            }
            ParentAction.RemovePin -> if (configured) {
                val record = authenticatedRecord ?: return
                val removed = pins.remove(record)
                if (removed) {
                    authenticatedRecord = null
                    preferences.edit().putBoolean(supervisionKey, false).commit()
                }
                _ui.value = _ui.value.copy(pinConfigured = pins.configured(), parentLocked = false,
                    supervisedMode = if (removed) false else _ui.value.supervisedMode)
                QuotaRuntime.note(if (removed) "PIN removido." else "Não foi possível confirmar a remoção do PIN.")
                recheck()
            }
            ParentAction.LockParent -> if (configured) lockSession()
            ParentAction.OpenParent -> Unit
            is ParentAction.SetSupervisedMode -> if (configured) {
                if (preferences.edit().putBoolean(supervisionKey, action.enabled).commit()) {
                    _ui.value = _ui.value.copy(supervisedMode = action.enabled)
                    if (action.enabled) {
                        lockSession()
                        QuotaRuntime.note("Modo supervisionado ativo neste aparelho.")
                    } else QuotaRuntime.note("Modo responsável ativo neste aparelho.")
                } else QuotaRuntime.note("Não foi possível salvar o modo de uso.")
            }
            else -> execute(action)
        }
    }

    fun lockSession() {
        sessionEpoch++
        authenticatedRecord = null
        expectedChangeRecord = null
        val configured = pins.configured()
        _ui.value = _ui.value.copy(pinConfigured = configured, parentLocked = configured,
            supervisedMode = configured && _ui.value.supervisedMode, activeTab = ParentTab.HOME, pinPrompt = null)
    }

    fun onBackground() {
        backgroundAt = SystemClock.elapsedRealtime()
        backgroundLock?.cancel()
        // A normal parent's open session remains unlocked while switching apps.
        // On a child's device, lock after the grace period, except for the
        // system permission round-trip for an action already authorized.
        if (_ui.value.supervisedMode && authorizedStart == null)
            backgroundLock = viewModelScope.launch {
                delay(30_000)
                if (authorizedStart == null) lockSession()
            }
    }

    fun navigate(tab: ParentTab) {
        val state = _ui.value
        _ui.value = state.copy(activeTab = ParentNavigation.select(state.activeTab, tab, state.entrySurface))
    }

    /** Consult the current state, not a potentially stale composable callback. */
    fun backPressed(): Boolean {
        val state = _ui.value
        if (state.entrySurface != EntrySurface.DASHBOARD) return false
        return when (ParentNavigation.back(state.activeTab, state.supervisedMode && pins.configured())) {
            ParentBack.HOME -> { navigate(ParentTab.HOME); true }
            ParentBack.LOCK -> { request(ParentAction.LockParent); true }
            ParentBack.EXIT -> false
        }
    }

    fun openHome() {
        val state = _ui.value
        val prompt = when {
            state.entrySurface == EntrySurface.PARENT_ACCESS && state.pinPrompt == null ->
                PinPrompt(PinPromptMode.VERIFY, ParentAction.OpenParent.label)
            state.entrySurface == EntrySurface.DASHBOARD && state.pinPrompt?.busy != true -> {
                expectedChangeRecord = null
                null
            }
            else -> state.pinPrompt
        }
        _ui.value = state.copy(activeTab = ParentNavigation.onEntry(state.activeTab, true),
            entryRevision = state.entryRevision + 1L, pinPrompt = prompt)
    }

    fun onForeground() {
        backgroundAt?.let {
            if (_ui.value.supervisedMode && authorizedStart == null &&
                SystemClock.elapsedRealtime() - it >= 30_000) lockSession()
            if (authorizedStart == null && !_ui.value.monitor.pending) openHome()
        }
        backgroundAt = null
        backgroundLock?.cancel()
        backgroundLock = null
    }

    fun cancelPin() {
        if (_ui.value.pinPrompt?.busy == true) return
        expectedChangeRecord = null
        _ui.value = _ui.value.copy(pinPrompt = null)
    }

    fun submitPin(pin: String, repeated: String) {
        val prompt = _ui.value.pinPrompt ?: return
        if (prompt.busy) return
        if (!PinPolicy.validFormat(pin)) {
            _ui.value = _ui.value.copy(pinPrompt = prompt.copy(error = "Informe exatamente 6 números."))
            return
        }
        if (prompt.mode != PinPromptMode.VERIFY) {
            if (!PinPolicy.acceptableNew(pin)) {
                _ui.value = _ui.value.copy(pinPrompt = prompt.copy(error = "Evite números iguais e sequências óbvias."))
                return
            }
            if (pin != repeated) {
                _ui.value = _ui.value.copy(pinPrompt = prompt.copy(error = "Os dois PINs precisam ser iguais."))
                return
            }
        }
        _ui.value = _ui.value.copy(pinPrompt = prompt.copy(busy = true, error = null))
        val epoch = sessionEpoch
        viewModelScope.launch {
            if (prompt.mode == PinPromptMode.VERIFY) {
                val result = withContext(Dispatchers.IO) { pins.verify(pin) }
                if (epoch != sessionEpoch) return@launch
                when (result) {
                    is PinResult.Success -> {
                        authenticatedRecord = result.recordId
                        _ui.value = _ui.value.copy(pinPrompt = null, parentLocked = false, activeTab = ParentTab.HOME)
                        QuotaRuntime.note("Área do responsável aberta.")
                    }
                    is PinResult.Incorrect -> retry(prompt, "PIN incorreto. Restam " + result.attemptsLeft + " tentativas.")
                    is PinResult.Locked -> retry(prompt, "Aguarde " + result.seconds + " segundos e tente novamente.")
                    PinResult.Unavailable -> retry(prompt, "Não foi possível verificar o PIN. A ação não foi executada.")
                }
            } else {
                val expected = if (prompt.mode == PinPromptMode.CHANGE) expectedChangeRecord else null
                val saved = withContext(Dispatchers.IO) { pins.save(pin, expected) }
                if (epoch != sessionEpoch) { lockSession(); return@launch }
                if (saved != null) {
                    authenticatedRecord = saved
                    expectedChangeRecord = null
                    if (prompt.mode == PinPromptMode.CREATE) preferences.edit().putBoolean(supervisionKey, false).commit()
                    _ui.value = _ui.value.copy(pinConfigured = true, parentLocked = false,
                        supervisedMode = if (prompt.mode == PinPromptMode.CREATE) false else _ui.value.supervisedMode, pinPrompt = null)
                    QuotaRuntime.note("PIN do responsável protegido neste aparelho.")
                    recheck()
                } else retry(prompt, "Não foi possível confirmar a gravação do PIN.")
            }
        }
    }

    private fun retry(prompt: PinPrompt, error: String) {
        _ui.value = _ui.value.copy(pinPrompt = prompt.copy(busy = false, error = error))
    }

    private fun execute(action: ParentAction) {
        when (action) {
            is ParentAction.SetLimit -> { QuotaRuntime.setLimit(action.minutes); recheck() }
            is ParentAction.SetSchedule -> { QuotaRuntime.setSchedule(action.schedule); recheck() }
            is ParentAction.ManualPause -> { QuotaRuntime.setManualPause(action.paused); recheck() }
            is ParentAction.AddExtra -> { QuotaRuntime.addTime(action.minutes); recheck() }
            ParentAction.ClearExtra -> { QuotaRuntime.clearExtra(); recheck() }
            ParentAction.ClearHistory -> QuotaRuntime.clearHistory()
            ParentAction.Reset -> { QuotaRuntime.resetForTest(); recheck() }
            ParentAction.OneMinute -> { QuotaRuntime.resetForTest(oneMinute = true); recheck() }
            ParentAction.Stop -> stopMonitor()
            is ParentAction.Start -> {
                if (authorizedStart == null && QuotaRuntime.pendingStart()) {
                    if (action.protection && !_ui.value.vpnDisclosureAccepted) {
                        preferences.edit().putBoolean("vpn_disclosure_accepted_v1", true).apply()
                        _ui.value = _ui.value.copy(vpnDisclosureAccepted = true)
                    }
                    authorizedStart = action.protection
                    if (!startChannel.trySend(action.protection).isSuccess) startFailed("Não foi possível iniciar. Tente novamente.")
                }
            }
            else -> Unit
        }
    }

    fun startFailed(message: String) {
        authorizedStart = null
        QuotaRuntime.stopped(message)
    }
    fun permissionDenied() = startFailed("Ative as notificações do WiFi Limit nas configurações para iniciar o controle.")
    fun vpnDenied() = startFailed("O controle não foi iniciado. Autorize a VPN do WiFi Limit e tente novamente.")

    fun startMonitor(protection: Boolean) {
        // The Android permission result consumes the one explicitly authorized start.
        if (authorizedStart != protection) return
        authorizedStart = null
        val app = getApplication<Application>()
        if (!WifiUsageService.notificationsAvailable(app)) { permissionDenied(); return }
        if (protection && VpnService.prepare(app) != null) { vpnDenied(); return }
        if (!QuotaRuntime.state.value.pending) return
        try {
            ContextCompat.startForegroundService(app, Intent(app, WifiUsageService::class.java)
                .setAction(WifiUsageService.ACTION_START).putExtra(WifiUsageService.EXTRA_PROTECTION, protection))
        } catch (_: Exception) {
            QuotaRuntime.stopped("O Android não permitiu iniciar a medição. Tente novamente.")
        }
    }

    private fun recheck() {
        val app = getApplication<Application>()
        if (!QuotaRuntime.state.value.running) return
        runCatching { app.startService(Intent(app, WifiUsageService::class.java).setAction(WifiUsageService.ACTION_RECHECK)) }
    }

    private fun stopMonitor() {
        val app = getApplication<Application>()
        try {
            app.startService(Intent(app, WifiUsageService::class.java).setAction(WifiUsageService.ACTION_STOP)
                .putExtra(WifiUsageService.EXTRA_AUTHORIZED_STOP, true))
        } catch (_: Exception) {
            val stopped = runCatching { app.stopService(Intent(app, WifiUsageService::class.java)) }.getOrDefault(false)
            if (!stopped) QuotaRuntime.note("Desconecte a VPN nas configurações do Android.")
        }
    }
}
