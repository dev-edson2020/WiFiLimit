package br.com.edson.wifilimit.monitor

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import br.com.edson.wifilimit.BuildConfig
import br.com.edson.wifilimit.domain.DailyQuota
import br.com.edson.wifilimit.domain.QuotaEngine
import br.com.edson.wifilimit.domain.QuotaState
import br.com.edson.wifilimit.domain.UsageSample
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MonitorState(
    val quota: DailyQuota = DailyQuota(LocalDate.now()),
    val network: NetworkSnapshot = NetworkSnapshot(),
    val running: Boolean = false,
    val pending: Boolean = false,
    val protectionArmed: Boolean = false,
    val blocking: Boolean = false,
    val blockError: String? = null,
    val message: String? = null,
) {
    val counting: Boolean get() = running && !quota.exhausted &&
        network.quotaConnection == br.com.edson.wifilimit.domain.Connection.WIFI &&
        network.screenInteractive && network.unlocked
}

/** App-private durable quota; no network identifiers are saved. Service runs in the main process. */
object QuotaRuntime {
    private lateinit var prefs: SharedPreferences
    private var engine = QuotaState(DailyQuota(LocalDate.now()))
    private var lastCheckpointMs = 0L
    private var saved: DailyQuota? = null
    private val _state = MutableStateFlow(MonitorState())
    val state: StateFlow<MonitorState> = _state.asStateFlow()

    @Synchronized fun initialize(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("quota_local_v1", Context.MODE_PRIVATE)
        val today = LocalDate.now()
        val storedDay = runCatching { LocalDate.parse(prefs.getString("day", today.toString())) }.getOrDefault(today)
        val quota = DailyQuota(
            day = storedDay,
            limitMinutes = prefs.getInt("limit", 120).coerceIn(1, 1440),
            usedMs = prefs.getLong("used", 0L).coerceIn(0L, 86_400_000L),
            extraMinutes = prefs.getInt("extra", 0).coerceIn(0, 1440),
        )
        engine = QuotaState(quota)
        saved = quota
        observeInternal(NetworkReader.read(context), false)
    }

    @Synchronized fun pendingStart(): Boolean {
        if (_state.value.running || _state.value.pending) return false
        _state.value = _state.value.copy(pending = true, message = null)
        return true
    }

    @Synchronized fun started(context: Context, protection: Boolean) {
        initialize(context)
        if (!_state.value.running) engine = engine.copy(previous = null)
        _state.value = _state.value.copy(running = true, pending = false, message = null, protectionArmed = protection, blocking = false, blockError = null)
        observeInternal(NetworkReader.read(context), true)
    }

    @Synchronized fun stopped(message: String? = null) {
        val stored = !::prefs.isInitialized || checkpoint(true)
        engine = engine.copy(previous = null)
        _state.value = _state.value.copy(running = false, pending = false, protectionArmed = false, blocking = false, blockError = null,
            message = if (stored) message else "Medição parada; não foi possível confirmar a gravação.")
    }

    @Synchronized fun blockApplied(on: Boolean) {
        _state.value = _state.value.copy(blocking = on)
    }

    @Synchronized fun disarmProtection(message: String) {
        _state.value = _state.value.copy(protectionArmed = false, blocking = false, blockError = message)
    }

    @Synchronized fun note(message: String) {
        _state.value = _state.value.copy(message = message)
    }

    @Synchronized fun breakInterval() { engine = engine.copy(previous = null) }

    @Synchronized fun refresh(context: Context, fromService: Boolean) {
        initialize(context)
        val running = _state.value.running
        if (fromService != running) return
        observeInternal(NetworkReader.read(context), running)
    }

    @Synchronized fun setLimit(minutes: Int) {
        if (!::prefs.isInitialized || minutes !in 1..1440) return
        engine = QuotaEngine.setLimit(engine, minutes)
        val stored = checkpoint(true)
        _state.value = _state.value.copy(quota = engine.quota, message = if (stored) "Limite salvo neste aparelho." else "Não foi possível confirmar a gravação do limite.")
    }

    @Synchronized fun resetForTest(oneMinute: Boolean = false) {
        if (!BuildConfig.DEBUG || !::prefs.isInitialized) return
        engine = QuotaEngine.resetForTest(engine, if (oneMinute) 1 else engine.quota.limitMinutes)
        val stored = checkpoint(true)
        _state.value = _state.value.copy(
            quota = engine.quota,
            message = if (!stored) "Não foi possível confirmar a gravação do contador."
                else if (oneMinute) "Teste de 1 minuto preparado. Contador zerado."
                else "Contador e tempo extra zerados. Limite mantido."
        )
    }

    @Synchronized fun addTime(minutes: Int) {
        if (!::prefs.isInitialized || minutes !in 1..1440) return
        engine = QuotaEngine.addExtra(engine, minutes)
        val stored = checkpoint(true)
        _state.value = _state.value.copy(quota = engine.quota, message = if (stored) "Tempo adicional salvo neste aparelho." else "Não foi possível confirmar a gravação do tempo.")
    }

    private fun observeInternal(snapshot: NetworkSnapshot, running: Boolean) {
        val before = engine.quota.day
        val now = SystemClock.elapsedRealtime()
        engine = QuotaEngine.observe(engine, UsageSample(
            date = LocalDate.now(), elapsedRealtimeMs = now,
            connection = snapshot.quotaConnection, screenInteractive = snapshot.screenInteractive,
            unlocked = snapshot.unlocked, enabled = running,
        ))
        if (engine.quota.day != before || now - lastCheckpointMs >= 5_000L) {
            if (!checkpoint(engine.quota.day != before)) _state.value = _state.value.copy(message = "Não foi possível confirmar a gravação da cota.")
        }
        _state.value = _state.value.copy(quota = engine.quota, network = snapshot)
    }

    private fun checkpoint(force: Boolean): Boolean {
        val q = engine.quota
        if (saved == q && !force) return true
        val edit = prefs.edit().putString("day", q.day.toString()).putInt("limit", q.limitMinutes)
            .putLong("used", q.usedMs).putInt("extra", q.extraMinutes)
        if (force) {
            if (!edit.commit()) return false
        } else {
            edit.apply()
        }
        saved = q
        lastCheckpointMs = SystemClock.elapsedRealtime()
        return true
    }
}
