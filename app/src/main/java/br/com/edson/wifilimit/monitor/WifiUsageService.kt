package br.com.edson.wifilimit.monitor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import br.com.edson.wifilimit.MainActivity
import br.com.edson.wifilimit.BuildConfig
import br.com.edson.wifilimit.family.RemoteMonitorSession
import br.com.edson.wifilimit.family.SyncOutcome
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import br.com.edson.wifilimit.R
import br.com.edson.wifilimit.domain.BlockPolicy
import br.com.edson.wifilimit.domain.RestrictionReason
import br.com.edson.wifilimit.domain.TimeNotice
import br.com.edson.wifilimit.security.ParentPinStore
import br.com.edson.wifilimit.security.StagingStopAuthorization

/**
 * Explicitly user-started quota control. A local VPN interface exists only
 * while enforcement is armed, quota exhausted and physical Wi-Fi verified.
 * It has no remote endpoint, Internet permission, packet reader or traffic log.
 */
class WifiUsageService : VpnService() {
    companion object {
        const val CHANNEL = "wifi_usage_monitor"
        const val ACTION_START = "br.com.edson.wifilimit.START_MONITOR"
        const val ACTION_STOP = "br.com.edson.wifilimit.STOP_MONITOR"
        const val ACTION_RECHECK = "br.com.edson.wifilimit.RECHECK_MONITOR"
        const val EXTRA_PROTECTION = "protection"
        const val EXTRA_AUTHORIZED_STOP = "authorized_stop"
        const val EXTRA_STOP_GRANT = "verified_stop_grant"
        private const val ID = 410

        fun notificationsAvailable(context: Context): Boolean {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return false
            if (!manager.areNotificationsEnabled()) return false
            val channel = manager.getNotificationChannel(CHANNEL)
            return channel == null || channel.importance != NotificationManager.IMPORTANCE_NONE
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val tunnelLock = Any()
    private var tunnel: ParcelFileDescriptor? = null // guarded by tunnelLock
    private var blockedNetwork: Network? = null // guarded by tunnelLock
    @Volatile private var revoked = false
    private var active = false
    private var screenRegistered = false
    private var callbackRegistered = false
    private var lastNotify = 0L
    private var lastText = ""
    private var lastPinRequired = false
    // Owner-only local diagnostic. An independent watchdog closes the VPN even if
    // the UI/Phone Link connection has disappeared. Never enabled in commercial builds.
    private val physicalWatchdog = if (BuildConfig.PHYSICAL_QA) Executors.newSingleThreadScheduledExecutor() else null
    private var physicalDeadlineArmed = false
    private fun armPhysicalRelease(delayMs: Long) {
        physicalWatchdog?.schedule({
            revoked = true
            val released = closeTunnel()
            handler.post {
                if (active) finishMonitoring(if (released) "Teste encerrado automaticamente. Wi-Fi liberado." else "Desconecte a VPN nas configurações do Android.")
            }
        }, delayMs, java.util.concurrent.TimeUnit.MILLISECONDS)
    }
    private val remoteWorker = if (BuildConfig.FAMILY_REMOTE_ENABLED) Executors.newSingleThreadExecutor() else null
    private val remoteBusy = AtomicBoolean(false)
    private var lastRemotePoll: Long? = null

    private fun syncFamily() {
        if (!BuildConfig.FAMILY_REMOTE_ENABLED || !active) return
        val session = RemoteMonitorSession.get() ?: return
        RemoteMonitorSession.observe(QuotaRuntime.state.value)
        val now = SystemClock.elapsedRealtime()
        if (lastRemotePoll?.let { now - it < 15_000L } == true || !remoteBusy.compareAndSet(false, true)) return
        lastRemotePoll = now
        remoteWorker?.execute {
            try {
                val result = RemoteMonitorSession.poll(session)
                if (result == SyncOutcome.REVOKED) handler.post {
                    if (active && RemoteMonitorSession.isCurrent(session)) finishMonitoring("Vínculo revogado. Controle encerrado.")
                }
            } catch (_: Exception) {
                // Fail without sending fabricated acknowledgments or exposing secrets.
            } finally { remoteBusy.set(false) }
        }
    }

    private val loop = object : Runnable {
        override fun run() {
            if (!active) return
            refreshAndReconcile()
            if (active) handler.postDelayed(this, 1_000)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!active) return
            QuotaRuntime.breakInterval()
            refreshAndReconcile()
        }
    }

    // WiFi Limit is excluded from its OWN VPN, so this is its physical
    // application-default network. Any ambiguous/other VPN state fails open.
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = boundary(true)
        override fun onLost(network: Network) {
            // Stop using a tunnel tied to a lost physical interface immediately.
            val closed = synchronized(tunnelLock) {
                if (blockedNetwork == network) closeTunnelLocked() else true
            }
            handler.post {
                if (active) {
                    if (!closed) {
                        finishMonitoring("Não foi possível confirmar a liberação. Desconecte a VPN nas configurações.")
                        return@post
                    }
                    QuotaRuntime.blockApplied(hasTunnel())
                    QuotaRuntime.breakInterval()
                    // Do not reopen against a stale lost default; the next valid
                    // network event or watchdog reconciles using a fresh sample.
                    QuotaRuntime.refresh(this@WifiUsageService, true)
                    updateNotice()
                }
            }
        }
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
                !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                val closed = synchronized(tunnelLock) {
                    if (blockedNetwork == network) closeTunnelLocked() else true
                }
                if (!closed) handler.post {
                    if (active) finishMonitoring("Não foi possível confirmar a liberação. Desconecte a VPN nas configurações.")
                }
            }
            boundary(false)
        }
        private fun boundary(newNetwork: Boolean) {
            handler.post {
                if (active) {
                    if (newNetwork) QuotaRuntime.breakInterval()
                    refreshAndReconcile()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                val pinRequired = ParentPinStore.hasPin(this)
                val verified = if (!pinRequired) true else if (BuildConfig.FAMILY_REMOTE_ENABLED) {
                    StagingStopAuthorization.consume(intent?.getStringExtra(EXTRA_STOP_GRANT), ParentPinStore(this)::matchesRecord)
                } else intent?.getBooleanExtra(EXTRA_AUTHORIZED_STOP, false) == true
                if (!verified) {
                    QuotaRuntime.note("Abra o WiFi Limit e confirme o PIN para parar.")
                    if (active) updateNotice()
                    return START_NOT_STICKY
                }
                finishMonitoring("Controle parado. Seu tempo foi preservado.")
                return START_NOT_STICKY
            }
            ACTION_RECHECK -> {
                if (active) refreshAndReconcile()
                else stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> Unit
            else -> {
                finishMonitoring(null)
                return START_NOT_STICKY
            }
        }
        if (active) return START_NOT_STICKY
        if (BuildConfig.FAMILY_REMOTE_ENABLED && RemoteMonitorSession.get() == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        if (!notificationsAvailable(this)) {
            runCatching { promote(notification("Controle não iniciado.")) }
            finishMonitoring("Ative as notificações para iniciar o controle.")
            return START_NOT_STICKY
        }
        try {
            promote(notification("Preparando controle de Wi-Fi."))
            val protection = intent?.getBooleanExtra(EXTRA_PROTECTION, false) == true
            if (protection && VpnService.prepare(this) != null) {
                finishMonitoring("A autorização de VPN é necessária para aplicar o limite.")
                return START_NOT_STICKY
            }
            revoked = false
            QuotaRuntime.started(this, protection)
            active = true
            if (BuildConfig.PHYSICAL_QA) armPhysicalRelease(90_000L)
            val screenFilter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(receiver, screenFilter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(receiver, screenFilter)
            }
            screenRegistered = true
            val cm = getSystemService(ConnectivityManager::class.java)
                ?: throw IllegalStateException("Connectivity unavailable")
            cm.registerDefaultNetworkCallback(networkCallback)
            callbackRegistered = true
            handler.post(loop)
        } catch (_: Exception) {
            finishMonitoring("Não foi possível iniciar o controle neste aparelho.")
        }
        return START_NOT_STICKY
    }

    private fun refreshAndReconcile() {
        if (!active) return
        if (revoked || !notificationsAvailable(this)) {
            finishMonitoring("Controle interrompido. Inicie novamente se necessário.")
            return
        }
        try {
            QuotaRuntime.refresh(this, true)
            reconcile()
            if (active) { updateNotice(); syncFamily() }
        } catch (_: Exception) {
            finishMonitoring("Controle interrompido por segurança.")
        }
    }

    private fun eligible(state: MonitorState, snapshot: NetworkSnapshot): Boolean =
        (!BuildConfig.FAMILY_REMOTE_ENABLED || RemoteMonitorSession.mayEnforce()) &&
        BlockPolicy.shouldEnforce(state.protectionArmed, state.running, state.restriction != null,
            snapshot.connection, snapshot.validated, snapshot.vpn) && snapshot.activeNetwork != null

    private fun reconcile() {
        val state = QuotaRuntime.state.value
        val current = NetworkReader.read(this)
        // In doubt, close before attempting anything new.
        val currentNetwork = current.activeNetwork
        val allowed = !revoked && eligible(state, current)
        val closeOk = synchronized(tunnelLock) {
            if (tunnel != null && (!allowed || blockedNetwork != currentNetwork)) closeTunnelLocked() else true
        }
        if (!closeOk) {
            finishMonitoring("Não foi possível confirmar a liberação. Desconecte a VPN nas configurações.")
            return
        }
        QuotaRuntime.blockApplied(hasTunnel())
        if (!allowed || hasTunnel() || currentNetwork == null) return

        if (VpnService.prepare(this) != null) {
            finishMonitoring("Permissão de VPN revogada. Pare e inicie o controle novamente.")
            return
        }
        // Recheck immediately before establishment so a stale Wi-Fi snapshot
        // cannot intentionally start a tunnel on another default network.
        val before = NetworkReader.read(this)
        if (before.activeNetwork != currentNetwork || !eligible(QuotaRuntime.state.value, before) || revoked) return
        val opened = synchronized(tunnelLock) {
            if (revoked) false else {
                val fd = runCatching {
                    Builder()
                        .setSession("WiFi Limit · Bloqueio local")
                        .addDisallowedApplication(packageName)
                        .addAddress("198.18.0.1", 32)
                        .addRoute("0.0.0.0", 0)
                        .addAddress("fd00:574c:1::1", 128)
                        .addRoute("::", 0)
                        .addDnsServer("198.18.0.2")
                        .setUnderlyingNetworks(emptyArray<Network>())
                        .establish()
                }.getOrNull()
                tunnel = fd
                blockedNetwork = if (fd != null) currentNetwork else null
                fd != null
            }
        }
        if (!opened) {
            finishMonitoring("Não foi possível aplicar a VPN local. Internet não bloqueada.")
            return
        }
        if (BuildConfig.PHYSICAL_QA && !physicalDeadlineArmed) {
            physicalDeadlineArmed = true
            armPhysicalRelease(15_000L)
        }
        // OEM-specific network behavior: if our excluded UID cannot still prove
        // the same physical Wi-Fi immediately after establish, release and disarm.
        val after = NetworkReader.read(this)
        if (revoked || after.activeNetwork != currentNetwork || !eligible(QuotaRuntime.state.value, after)) {
            if (!closeTunnel()) {
                finishMonitoring("Não foi possível confirmar a liberação. Desconecte a VPN nas configurações.")
                return
            }
            finishMonitoring("Rede mudou ou não pôde ser verificada. Bloqueio liberado por segurança.")
            return
        }
        QuotaRuntime.blockApplied(hasTunnel())
    }

    private fun hasTunnel(): Boolean = synchronized(tunnelLock) { tunnel != null }

    private fun closeTunnel(): Boolean = synchronized(tunnelLock) { closeTunnelLocked() }

    // Call under tunnelLock. No read or forwarding of packets is performed.
    private fun closeTunnelLocked(): Boolean {
        val fd = tunnel ?: return true
        val closed = runCatching { fd.close(); true }.getOrDefault(false) || !fd.fileDescriptor.valid()
        if (closed) {
            tunnel = null
            blockedNetwork = null
        }
        return closed
    }

    override fun onRevoke() {
        revoked = true
        closeTunnel()
        handler.post { finishMonitoring("VPN desativada pelo Android. Controle encerrado.") }
    }

    private fun updateNotice() {
        val state = QuotaRuntime.state.value
        val text = when {
            state.blocking -> when (state.restriction) {
                RestrictionReason.MANUAL -> "Wi-Fi bloqueado: pausa manual."
                RestrictionReason.SCHEDULE -> "Wi-Fi bloqueado: horário restrito."
                RestrictionReason.QUOTA -> "Wi-Fi bloqueado: limite diário atingido."
                null -> "Confirmando liberação do Wi-Fi."
            }
            state.blockError != null -> state.blockError
            BuildConfig.FAMILY_REMOTE_ENABLED && RemoteMonitorSession.leaseExpired() ->
                "Sem conexão com o servidor. Wi-Fi temporariamente liberado."
            state.restriction != null && state.protectionArmed -> "Restrição ativa; aguardando Wi-Fi verificável."
            state.restriction != null -> "Há uma restrição; bloqueio desativado."
            TimeNotice.lowTime(state.running, state.blocking, state.quota.remainingMs) ->
                "Atenção: " + TimeNotice.remainingText(state.quota.remainingMs) + " de Wi-Fi."
            state.counting -> "Wi-Fi em uso • " + TimeNotice.remainingText(state.quota.remainingMs) + "."
            else -> "Medição pausada • " + TimeNotice.remainingText(state.quota.remainingMs) + " de Wi-Fi."
        }
        val now = SystemClock.elapsedRealtime()
        val pinRequired = ParentPinStore.hasPin(this)
        if (text != lastText || pinRequired != lastPinRequired || now - lastNotify > 30_000) {
            lastNotify = now
            lastText = text
            lastPinRequired = pinRequired
            getSystemService(NotificationManager::class.java)?.notify(ID, notification(text))
        }
    }

    private fun promote(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else startForeground(ID, notification)
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(
            CHANNEL, "Controle de Wi-Fi", NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Aviso permanente de controle e opção de parar." })
    }

    private fun notification(text: String): Notification {
        val openIntent = if (BuildConfig.FAMILY_REMOTE_ENABLED) requireNotNull(packageManager.getLaunchIntentForPackage(packageName)) else Intent(this, MainActivity::class.java)
        val open = PendingIntent.getActivity(this, 0, openIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val pinRequired = ParentPinStore.hasPin(this)
        val stop = if (pinRequired) open else PendingIntent.getService(this, 1,
            Intent(this, WifiUsageService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_monitor_notice)
            .setContentTitle("WiFi Limit · Controle")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(Notification.Action.Builder(null, if (pinRequired) "Abrir para parar" else "Parar controle", stop).build())
            .build()
    }

    private fun cleanup(): Boolean {
        active = false
        // Release first, before the remote session can persist quota changes.
        val released = closeTunnel()
        if (BuildConfig.FAMILY_REMOTE_ENABLED) RemoteMonitorSession.end()
        remoteWorker?.shutdownNow()
        physicalWatchdog?.shutdownNow()
        handler.removeCallbacksAndMessages(null)
        if (screenRegistered) {
            runCatching { unregisterReceiver(receiver) }
            screenRegistered = false
        }
        if (callbackRegistered) {
            runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(networkCallback) }
            callbackRegistered = false
        }
        return released
    }

    private fun finishMonitoring(message: String?) {
        val released = cleanup()
        QuotaRuntime.stopped(if (released) message else "Pare a VPN nas configurações do Android; liberação não confirmada.")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        val released = cleanup()
        if (QuotaRuntime.state.value.running || QuotaRuntime.state.value.pending) {
            QuotaRuntime.stopped(if (released) "Controle encerrado pelo Android." else "Desconecte a VPN nas configurações do Android.")
        }
        super.onDestroy()
    }
}
