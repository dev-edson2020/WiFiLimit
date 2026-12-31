package br.com.edson.wifilimit.staging

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import br.com.edson.wifilimit.BuildConfig
import java.net.Proxy
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*

/** Pin the entire run to one unmetered Wi-Fi Network. No process-level binding. */
internal fun wifiProbe(context: Context, origin: String): SpeedProbe {
    val cm = requireNotNull(context.getSystemService(ConnectivityManager::class.java))
    val network = requireNotNull(cm.activeNetwork)
    fun allowed(): Boolean {
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return cm.activeNetwork == network && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
    check(allowed())
    return SpeedProbe.https(origin, ::allowed) { url ->
        network.openConnection(url, Proxy.NO_PROXY) as HttpsURLConnection
    }
}

@Composable internal fun WifiSpeed(connection: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val origin = BuildConfig.SPEED_ORIGIN
    var reading by remember { mutableStateOf<SpeedReading?>(null) }
    var notice by remember { mutableStateOf("Teste estimado · 1,25 MiB mais protocolo. O servidor vê o IP da conexão.") }
    var job by remember { mutableStateOf<Job?>(null) }
    SpeedPage(connection, reading, if (origin.isEmpty()) null else notice, job != null) {
        val running = job
        if (running != null) {
            running.cancel()
            notice = "Teste cancelado."
        } else {
            reading = null
            notice = "Medindo nesta rede Wi-Fi…"
            job = scope.launch {
                try {
                    val result = withContext(Dispatchers.IO) {
                        val run = coroutineContext
                        wifiProbe(context, origin).measure { !run.isActive }
                    }
                    reading = result
                    notice = "Estimativa HTTP sem calibração · 1,25 MiB por teste mais protocolo."
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { notice = "Teste incompleto. Confira o Wi-Fi sem franquia e o servidor." }
                finally { job = null }
            }
        }
    }
}
