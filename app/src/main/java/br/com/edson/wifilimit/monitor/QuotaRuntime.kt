package br.com.edson.wifilimit.monitor

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import br.com.edson.wifilimit.BuildConfig
import br.com.edson.wifilimit.domain.DailyQuota
import br.com.edson.wifilimit.domain.QuotaEngine
import br.com.edson.wifilimit.domain.QuotaState
import br.com.edson.wifilimit.domain.UsageSample
import br.com.edson.wifilimit.domain.WeeklySchedule
import br.com.edson.wifilimit.domain.RestrictionPolicy
import br.com.edson.wifilimit.domain.RestrictionReason
import br.com.edson.wifilimit.domain.UsageDay
import br.com.edson.wifilimit.domain.UsageHistory
import br.com.edson.wifilimit.family.TrustedFamilyCalendar
import java.time.Instant
import java.time.ZoneId
import java.time.LocalDate
import java.time.LocalDateTime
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
    val schedule: WeeklySchedule = WeeklySchedule(),
    val scheduleActive: Boolean = false,
    val manualPaused: Boolean = false,
    val history: List<UsageDay> = emptyList(),
    val message: String? = null,
) {
    val counting: Boolean get() = RestrictionPolicy.measurementEnabled(running, blocking) && !quota.exhausted &&
        network.quotaConnection == br.com.edson.wifilimit.domain.Connection.WIFI &&
        network.screenInteractive && network.unlocked
    val restriction: RestrictionReason? get() = RestrictionPolicy.reason(manualPaused, scheduleActive, quota.exhausted)
}

/** App-private durable quota; no network identifiers are saved. Service runs in the main process. */
object QuotaRuntime {
    private lateinit var prefs: SharedPreferences
    private var engine = QuotaState(DailyQuota(LocalDate.now()))
    private var lastCheckpointMs = 0L
    private var remoteBonus: br.com.edson.wifilimit.family.DailyBonus? = null
    private var bonusDeadline = 0L
    private var saved: DailyQuota? = null
    private var history: List<UsageDay> = emptyList()
    private var familyCalendar: TrustedFamilyCalendar? = null
    private var familyZone: ZoneId? = null
    private var awaitingFamilyClock = false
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
        history = UsageHistory.decode(prefs.getString("history_v1", null), storedDay)
        val schedule = runCatching {
            WeeklySchedule(
                enabled = prefs.getBoolean("schedule_enabled", false),
                daysMask = prefs.getInt("schedule_days", 127),
                startMinute = prefs.getInt("schedule_start", 22 * 60),
                endMinute = prefs.getInt("schedule_end", 7 * 60),
            )
        }.getOrDefault(WeeklySchedule())
        _state.value = _state.value.copy(schedule = schedule, history = history)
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
        _state.value = _state.value.copy(running = true, pending = false, message = null, protectionArmed = protection, blocking = false, blockError = null, manualPaused = false)
        observeInternal(NetworkReader.read(context), true)
    }

    @Synchronized fun stopped(message: String? = null) {
        val stored = !::prefs.isInitialized || checkpoint(true)
        engine = engine.copy(previous = null)
        _state.value = _state.value.copy(running = false, pending = false, protectionArmed = false, blocking = false, blockError = null, manualPaused = false,
            message = if (stored) message else "Medição parada; não foi possível confirmar a gravação.")
    }

    @Synchronized fun blockApplied(on: Boolean) {
        if (_state.value.blocking == on) return
        // Do not retroactively charge a partly blocked interval when the
        // tunnel closes or when it first applies.
        engine = engine.copy(previous = null)
        _state.value = _state.value.copy(blocking = on)
    }

    @Synchronized fun disarmProtection(message: String) {
        _state.value = _state.value.copy(protectionArmed = false, blocking = false, manualPaused = false, blockError = message)
    }

    @Synchronized fun note(message: String) {
        _state.value = _state.value.copy(message = message)
    }

    @Synchronized fun breakInterval() { engine = engine.copy(previous = null) }

    @Synchronized fun beginFamilyCalendar() {
        familyCalendar = null
        familyZone = ZoneId.systemDefault()
        awaitingFamilyClock = true
    }

    @Synchronized fun acceptFamilyCalendar(serverTime: Instant?, nowMs: Long) {
        val zone = familyZone ?: return
        awaitingFamilyClock = false
        if (serverTime == null) return // old authenticated servers remain compatible
        val prior = familyCalendar
        val next = if (prior == null) TrustedFamilyCalendar.start(serverTime, nowMs, zone)
            else prior.renew(serverTime, nowMs)
        if (next != null) familyCalendar = next
    }

    @Synchronized fun endFamilyCalendar() {
        familyCalendar = null
        familyZone = null
        awaitingFamilyClock = false
    }

    @Synchronized fun refresh(context: Context, fromService: Boolean) {
        initialize(context)
        val running = _state.value.running
        if (fromService != running) return
        observeInternal(NetworkReader.read(context), running)
    }

    @Synchronized fun clearHistory() {
        if (!::prefs.isInitialized) return
        if (!prefs.edit().remove("history_v1").commit()) {
            _state.value = _state.value.copy(message = "Não foi possível confirmar a limpeza do histórico.")
            return
        }
        history = emptyList()
        _state.value = _state.value.copy(history = history, message = "Histórico dos dias anteriores limpo. A cota de hoje foi mantida.")
    }

    @Synchronized fun setManualPause(paused: Boolean) {
        val current = _state.value
        if (!current.running || !current.protectionArmed) {
            _state.value = current.copy(message = "Inicie o controle com autorização de VPN antes de pausar.")
            return
        }
        _state.value = current.copy(manualPaused = paused, message =
            if (paused) "Pausa manual solicitada. Aguarde a confirmação do bloqueio."
            else "Pausa manual retirada. Os demais limites continuam valendo.")
    }

    /** Closed staging only. Apply all remote rule fields together, preserving
     * today's consumption. No local bonus may silently exceed a remote limit. */
    @Synchronized fun applyStagingPolicy(policy: br.com.edson.wifilimit.family.DevicePolicy, verifiedClock: Boolean = false): Boolean {
        val current = _state.value
        if (!BuildConfig.FAMILY_REMOTE_ENABLED || !::prefs.isInitialized || !current.running || !current.protectionArmed) return false
        val instant = java.time.Instant.now()
        val bonus = policy.bonus?.takeIf { verifiedClock && it.deviceMinutes(instant) > 0 && it.day == engine.quota.day }
        val candidate = engine.quota.copy(limitMinutes = policy.limitMinutes, extraMinutes = bonus?.minutes ?: 0)
        val schedule = policy.schedule
        if (!prefs.edit().putInt("limit", candidate.limitMinutes).putInt("extra", 0)
                .putString("day", candidate.day.toString()).putLong("used", candidate.usedMs)
                .putString("history_v1", UsageHistory.encode(history))
                .putBoolean("schedule_enabled", schedule.enabled).putInt("schedule_days", schedule.daysMask)
                .putInt("schedule_start", schedule.startMinute).putInt("schedule_end", schedule.endMinute)
                .commit()) return false
        remoteBonus = bonus
        bonusDeadline = if (bonus == null) 0L else SystemClock.elapsedRealtime() +
            java.time.Duration.between(instant, bonus.until).toMillis()
        engine = QuotaState(candidate)
        saved = candidate
        lastCheckpointMs = SystemClock.elapsedRealtime()
        _state.value = current.copy(quota = candidate, schedule = schedule, manualPaused = policy.manualPause,
            scheduleActive = schedule.blocks(familyCalendar?.localAt(SystemClock.elapsedRealtime()) ?: LocalDateTime.now()),
            message = "Regra familiar recebida; verificação local em andamento.")
        return true
    }

    @Synchronized fun setSchedule(schedule: WeeklySchedule) {
        if (!::prefs.isInitialized) return
        val stored = prefs.edit()
            .putBoolean("schedule_enabled", schedule.enabled)
            .putInt("schedule_days", schedule.daysMask)
            .putInt("schedule_start", schedule.startMinute)
            .putInt("schedule_end", schedule.endMinute)
            .commit()
        if (!stored) {
            _state.value = _state.value.copy(message = "Não foi possível confirmar a gravação do agendamento.")
            return
        }
        _state.value = _state.value.copy(schedule = schedule,
            scheduleActive = schedule.blocks(LocalDateTime.now()),
            message = "Agendamento salvo neste aparelho.")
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

    @Synchronized fun clearExtra() {
        if (!::prefs.isInitialized) return
        remoteBonus = null
        engine = QuotaEngine.clearExtra(engine)
        val stored = checkpoint(true)
        _state.value = _state.value.copy(quota = engine.quota, message = if (stored) "Tempo extra retirado. Consumo de hoje preservado." else "Não foi possível confirmar a retirada do tempo.")
    }

    private fun observeInternal(snapshot: NetworkSnapshot, running: Boolean) {
        val before = engine.quota
        val now = SystemClock.elapsedRealtime()
        val trustedNow = familyCalendar?.localAt(now)
        val localNow = trustedNow ?: LocalDateTime.now()
        // Do not reset a supervised quota based on wall time before an
        // authenticated response, or after its calendar lease has expired.
        val freezeDay = awaitingFamilyClock || (familyCalendar != null && trustedNow == null) ||
            (BuildConfig.FAMILY_REMOTE_ENABLED && !running && familyCalendar == null)
        if (trustedNow != null && engine.quota.day.isAfter(trustedNow.toLocalDate())) {
            engine = QuotaEngine.correctFutureDay(engine, trustedNow.toLocalDate())
            history = UsageHistory.prune(history, engine.quota.day)
            remoteBonus = null
        }
        if (remoteBonus != null && (now >= bonusDeadline || remoteBonus?.deviceMinutes() == 0)) {
            remoteBonus = null
            engine = QuotaEngine.clearExtra(engine)
        }
        engine = QuotaEngine.observe(engine, UsageSample(
            date = if (freezeDay) engine.quota.day else localNow.toLocalDate(), elapsedRealtimeMs = now,
            connection = snapshot.quotaConnection, screenInteractive = snapshot.screenInteractive,
            unlocked = snapshot.unlocked, enabled = RestrictionPolicy.measurementEnabled(running, _state.value.blocking),
        ))
        val rolled = engine.quota.day != before.day
        if (engine.quota.day.isAfter(before.day)) history = UsageHistory.rollover(history, before, engine.quota.day)
        if (rolled || now - lastCheckpointMs >= 5_000L) {
            if (!checkpoint(rolled)) _state.value = _state.value.copy(message = "Não foi possível confirmar a gravação da cota.")
        }
        _state.value = _state.value.copy(quota = engine.quota, network = snapshot, history = history, scheduleActive = _state.value.schedule.blocks(localNow))
    }

    private fun checkpoint(force: Boolean): Boolean {
        val q = engine.quota
        if (saved == q && !force) return true
        val edit = prefs.edit().putString("day", q.day.toString()).putInt("limit", q.limitMinutes)
            .putLong("used", q.usedMs).putInt("extra", if (remoteBonus == null) q.extraMinutes else 0)
            .putString("history_v1", UsageHistory.encode(history))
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
