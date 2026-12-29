package br.com.edson.wifilimit.monitor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import br.com.edson.wifilimit.MainActivity
import br.com.edson.wifilimit.R

/** User-started, visible monitoring only. No VPN, no traffic access, no automatic boot start. */
class WifiUsageService : Service() {
    companion object {
        const val CHANNEL = "wifi_usage_monitor"
        const val ACTION_START = "br.com.edson.wifilimit.START_MONITOR"
        const val ACTION_STOP = "br.com.edson.wifilimit.STOP_MONITOR"
        private const val ID = 410

        fun notificationsAvailable(context: Context): Boolean {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return false
            if (!manager.areNotificationsEnabled()) return false
            val channel = manager.getNotificationChannel(CHANNEL)
            return channel == null || channel.importance != NotificationManager.IMPORTANCE_NONE
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var active = false
    private var screenRegistered = false
    private var callbackRegistered = false
    private var lastNotify = 0L
    private var lastText = ""
    private val loop = object : Runnable {
        override fun run() {
            if (!active) return
            if (!notificationsAvailable(this@WifiUsageService)) {
                finishMonitoring("Medição interrompida: notificações desativadas.")
                return
            }
            QuotaRuntime.refresh(this@WifiUsageService, true)
            val state = QuotaRuntime.state.value
            val text = when {
                state.quota.exhausted -> "Limite atingido. Bloqueio ainda não ativo."
                state.counting -> "Contando uso ativo em Wi-Fi."
                else -> "Medição pausada. Wi-Fi ativo e tela desbloqueada são necessários."
            }
            val now = SystemClock.elapsedRealtime()
            if (text != lastText || now - lastNotify > 30_000) {
                lastNotify = now
                lastText = text
                getSystemService(NotificationManager::class.java)?.notify(ID, notification(text))
            }
            handler.postDelayed(this, 1_000)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!active) return
            QuotaRuntime.breakInterval()
            QuotaRuntime.refresh(this@WifiUsageService, true)
        }
    }
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = boundary()
        override fun onLost(network: Network) = boundary()
        private fun boundary() {
            handler.post {
                if (active) {
                    QuotaRuntime.breakInterval()
                    QuotaRuntime.refresh(this@WifiUsageService, true)
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            finishMonitoring("Medição interrompida. Seu tempo foi preservado.")
            return START_NOT_STICKY
        }
        if (intent?.action != ACTION_START) {
            finishMonitoring(null)
            return START_NOT_STICKY
        }
        if (active) return START_NOT_STICKY
        createChannel()
        if (!notificationsAvailable(this)) {
            // A foreground-service start must be promptly acknowledged even when its
            // notifications have been disabled; do not begin any observations.
            runCatching { promote(notification("Medição não iniciada.")) }
            finishMonitoring("Ative as notificações para iniciar a medição.")
            return START_NOT_STICKY
        }
        try {
            promote(notification("Preparando medição de Wi-Fi."))
            QuotaRuntime.started(this)
            active = true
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
            getSystemService(ConnectivityManager::class.java)?.let {
                it.registerDefaultNetworkCallback(networkCallback)
                callbackRegistered = true
            }
            handler.post(loop)
        } catch (_: Exception) {
            finishMonitoring("Não foi possível iniciar a medição neste aparelho.")
        }
        return START_NOT_STICKY
    }

    private fun promote(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ID, notification)
        }
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(
            CHANNEL, "Medição de Wi-Fi", NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Aviso permanente da medição e opção de parar." })
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 1,
            Intent(this, WifiUsageService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_monitor_notice)
            .setContentTitle("WiFi Limit · Medição")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(Notification.Action.Builder(null, "Parar medição", stop).build())
            .build()
    }

    private fun cleanup() {
        active = false
        handler.removeCallbacksAndMessages(null)
        if (screenRegistered) {
            runCatching { unregisterReceiver(receiver) }
            screenRegistered = false
        }
        if (callbackRegistered) {
            runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(networkCallback) }
            callbackRegistered = false
        }
    }

    private fun finishMonitoring(message: String?) {
        cleanup()
        QuotaRuntime.stopped(message)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        cleanup()
        if (QuotaRuntime.state.value.running || QuotaRuntime.state.value.pending) {
            QuotaRuntime.stopped("Medição encerrada pelo Android. Inicie novamente se necessário.")
        }
        super.onDestroy()
    }
}
