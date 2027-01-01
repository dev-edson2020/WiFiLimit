package br.com.edson.wifilimit.staging

import android.net.Network
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import br.com.edson.wifilimit.BuildConfig
import java.net.Proxy
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*

private fun ConnectivityManager.eligible(network: Network): Boolean {
    val caps = getNetworkCapabilities(network) ?: return false
    return activeNetwork == network && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
        !caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
        !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

private data class SpeedRoute(val network: Network?, val description: String)

@Composable internal fun WifiSpeed() {
    val cm = LocalContext.current.getSystemService(ConnectivityManager::class.java)
    fun current(): SpeedRoute = try {
        val network = cm?.activeNetwork
        when {
            network == null -> SpeedRoute(null, "Sem conexão")
            cm?.eligible(network) == true -> SpeedRoute(network, "Wi-Fi com internet")
            else -> SpeedRoute(null, "Use Wi-Fi com internet, sem franquia e sem VPN.")
        }
    } catch (_: SecurityException) {
        SpeedRoute(null, "Não foi possível verificar a rede.")
    }
    val initial = remember(cm) { current() }
    val route = produceState(initial, cm) {
        while (true) {
            delay(1000)
            value = current()
        }
    }.value
    // Changing networks disposes the previous result and cancels its scope.
    key(route) {
        SpeedSession(route.description, route.network != null, probe = { origin ->
            val network = requireNotNull(route.network)
            SpeedProbe.https(origin, { cm?.eligible(network) == true }) { url ->
                network.openConnection(url, Proxy.NO_PROXY) as HttpsURLConnection
            }
        })
    }
}

@Composable internal fun SpeedSession(connection: String, eligible: Boolean, probe: (String) -> SpeedProbe,
    origin: String = BuildConfig.SPEED_ORIGIN) {
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf<SpeedReading?>(null) }
    var notice by remember { mutableStateOf("Teste estimado · 1,25 MiB mais protocolo. O servidor vê o IP da conexão.") }
    var job by remember { mutableStateOf<Job?>(null) }
    val message = when {
        origin.isEmpty() -> null
        !eligible -> "Teste indisponível nesta conexão."
        else -> notice
    }
    SpeedPage(connection, reading, message, job != null, eligible && origin.isNotEmpty()) {
        val running = job
        if (running != null) {
            job = null
            running.cancel()
            notice = "Teste cancelado."
        } else {
            reading = null
            notice = "Medindo nesta rede Wi-Fi…"
            val next = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    val result = withContext(Dispatchers.IO) {
                        val run = coroutineContext
                        probe(origin).measure { !run.isActive }
                    }
                    reading = result
                    notice = "Estimativa HTTP sem calibração · 1,25 MiB por teste mais protocolo."
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) {
                    coroutineContext.ensureActive()
                    notice = "Teste incompleto. Confira o Wi-Fi sem franquia e o servidor."
                }
                finally { if (job === coroutineContext[Job]) job = null }
            }
            job = next
            next.start()
        }
    }
}
