package br.com.edson.wifilimit.staging

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import br.com.edson.wifilimit.domain.WeeklySchedule
import br.com.edson.wifilimit.family.*
import br.com.edson.wifilimit.monitor.NetworkReader
import br.com.edson.wifilimit.monitor.QuotaRuntime
import br.com.edson.wifilimit.monitor.WifiUsageService
import br.com.edson.wifilimit.ui.components.PureToggle
import br.com.edson.wifilimit.ui.theme.WiFiLimitTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URI
import java.time.Instant
import java.util.UUID

private val origin = URI("https://br-quiet-band-blj5q9n0-wifilimitstaging.compute.c-17.us-east-1.aws.neon.tech")

/** Volatile identity only, issued to consenting adult testers outside the APK. */
private object LabIdentity {
    var client: FamilyClient? = null
    var role: FamilyRole? = null
    fun clear() { client = null; role = null }
}

class StagingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) // test tokens/invitations
        QuotaRuntime.initialize(this)
        setContent {
            var dark by remember { mutableStateOf(true) }
            WiFiLimitTheme(dark) {
                Surface(Modifier.fillMaxSize()) {
                    LabScreen(dark, { dark = !dark })
                }
            }
        }
    }

    @Composable
    private fun LabScreen(dark: Boolean, toggleTheme: () -> Unit) {
        var role by remember { mutableStateOf(LabIdentity.role) }
        var token by remember { mutableStateOf("") }
        var consent by remember { mutableStateOf(false) }
        var pairingConsent by remember { mutableStateOf(false) }
        var code by remember { mutableStateOf("") }
        var ticket by remember { mutableStateOf<PairingTicket?>(null) }
        var children by remember { mutableStateOf(emptyList<ChildProfile>()) }
        var links by remember { mutableStateOf(emptyList<LinkedDevice>()) }
        var selectedChild by remember { mutableStateOf<UUID?>(null) }
        var selectedLink by remember { mutableStateOf<UUID?>(null) }
        var busy by remember { mutableStateOf(false) }
        var notice by remember { mutableStateOf("Ambiente fechado: use apenas dados fictícios.") }
        var startLink by remember { mutableStateOf<UUID?>(null) }
        var lastRefresh by remember { mutableStateOf<Instant?>(null) }
        var now by remember { mutableStateOf(Instant.now()) }
        val monitor by QuotaRuntime.state.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()
        fun api(block: suspend () -> Unit) {
            if (busy) return
            busy = true
            scope.launch {
                try { block() }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) {
                    lastRefresh = null
                    notice = "Operação não confirmada. Verifique a conexão, sessão ou estado do convite."
                } finally { busy = false }
            }
        }
        suspend fun refresh() {
            val client = requireNotNull(LabIdentity.client)
            val result = withContext(Dispatchers.IO) {
                (if (LabIdentity.role == FamilyRole.PARENT) client.children() else emptyList()) to client.links()
            }
            children = result.first
            links = result.second
            now = Instant.now()
            lastRefresh = now
        }
        suspend fun command(success: String, action: (FamilyClient) -> Unit) {
            val client = requireNotNull(LabIdentity.client)
            withContext(Dispatchers.IO) { action(client) }
            notice = success
            refresh()
        }
        fun startAuthorized() {
            val id = startLink ?: return
            lifecycleScope.launch {
                lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                val client = LabIdentity.client
                if (client == null || LabIdentity.role != FamilyRole.DEVICE || QuotaRuntime.state.value.running) { startLink = null; return@launch }
                try {
                    // Recheck the approved link after the OS dialogs; no implicit enrollment.
                    val activeLinks = withContext(Dispatchers.IO) { client.links() }
                    require(activeLinks.any { it.id == id && it.role == FamilyRole.DEVICE })
                    require(VpnService.prepare(this@StagingActivity) == null)
                    val checkpoint = DeviceCheckpointStore(this@StagingActivity)
                    val previous = checkpoint.read()
                    // A new approved link may replace the revoked one only by
                    // explicit adult action, and never discard a live checkpoint.
                    if (previous != null && previous.linkId != id) {
                        require(activeLinks.none { it.id == previous.linkId })
                        require(checkpoint.clear(previous))
                    }
                    RemoteMonitorSession.begin(client, checkpoint, id)
                    require(QuotaRuntime.pendingStart())
                    ContextCompat.startForegroundService(this@StagingActivity,
                        Intent(this@StagingActivity, WifiUsageService::class.java)
                            .setAction(WifiUsageService.ACTION_START).putExtra(WifiUsageService.EXTRA_PROTECTION, true))
                    notice = "Controle iniciado; aguardando regra e confirmação."
                } catch (_: Exception) {
                    RemoteMonitorSession.end()
                    if (QuotaRuntime.state.value.pending) QuotaRuntime.stopped("Inicialização não confirmada.")
                    notice = "Não foi possível iniciar o controle autorizado."
                } finally { startLink = null }
            }
        }
        val vpn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) startAuthorized()
            else { startLink = null; notice = "Autorização cancelada. Controle desligado." }
        }
        fun requestVpn() {
            if (NetworkReader.read(this@StagingActivity).vpn) {
                startLink = null; notice = "Desconecte a outra VPN antes de iniciar."; return
            }
            val intent = VpnService.prepare(this@StagingActivity)
            if (intent == null) startAuthorized() else vpn.launch(intent)
        }
        val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) requestVpn()
            else { startLink = null; notice = "Notificações obrigatórias para controle visível." }
        }
        LaunchedEffect(role) {
            while (role != null) {
                if (!busy) api { refresh() }
                delay(15_000)
            }
        }
        LaunchedEffect(Unit) {
            while (true) { now = Instant.now(); delay(5_000) }
        }

        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("WiFi Limit", style = MaterialTheme.typography.headlineMedium)
                TextButton(onClick = toggleTheme) { Text(if (dark) "☀" else "☾") }
            }
            Text("Laboratório fechado • Android", color = MaterialTheme.colorScheme.secondary)
            Text(notice, style = MaterialTheme.typography.bodyMedium)
            if (role == null) {
                Text("Acesso de teste", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(token, { token = it }, Modifier.fillMaxWidth(), label = { Text("Credencial temporária") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation())
                Row { Checkbox(consent, { consent = it }); Text("Aceito testar com perfis fictícios; apenas regras, consumo e estado serão enviados.") }
                Button(enabled = consent && token.isNotBlank() && !busy, onClick = {
                    val supplied = token.trim()
                    token = ""
                    api {
                        val client = FamilyClient(HttpsFamilyTransport(origin)) { supplied }
                        val verified = withContext(Dispatchers.IO) { client.register(true) }
                        LabIdentity.client = client; LabIdentity.role = verified
                        role = verified; notice = "Acesso confirmado."
                        refresh()
                    }
                }) { Text("Entrar") }
            } else {
                val fresh = lastRefresh?.let { !now.isBefore(it) && now.epochSecond - it.epochSecond <= 120 } == true
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (role == FamilyRole.PARENT) "Responsável" else "Aparelho de teste",
                        style = MaterialTheme.typography.titleLarge)
                    TextButton(enabled = !monitor.running && !monitor.pending && startLink == null && !busy, onClick = {
                        LabIdentity.clear(); role = null; links = emptyList(); children = emptyList()
                        selectedLink = null; selectedChild = null; ticket = null; code = ""; consent = false; pairingConsent = false
                        lastRefresh = null; notice = "Sessão encerrada."
                    }) { Text("Sair") }
                }
                OutlinedButton(enabled = !busy, onClick = { api { refresh(); notice = "Dados consultados." } }) { Text("Atualizar") }
                if (!fresh) Text("Aguardando consulta atualizada.")
                if (role == FamilyRole.PARENT) {
                    Text("Perfis fictícios", style = MaterialTheme.typography.titleMedium)
                    if (children.isEmpty()) Text("Nenhum perfil cadastrado.")
                    children.forEach { child ->
                        FilterChip(selected = selectedChild == child.id, onClick = { selectedChild = child.id },
                            label = { Text(child.name) })
                    }
                    Button(enabled = fresh && !busy && children.size < 10, onClick = {
                        val names = children.map { it.name }.toSet()
                        val n = (1..50).first { "Filho teste $it" !in names }
                        api { command("Perfil fictício criado.") { it.createChild("Filho teste $n") } }
                    }) { Text("Adicionar perfil de teste") }
                    Button(enabled = fresh && !busy, onClick = {
                        api {
                            ticket = withContext(Dispatchers.IO) { requireNotNull(LabIdentity.client).issueInvite() }
                            notice = "Convite gerado. Válido por cinco minutos."
                        }
                    }) { Text("Vincular aparelho") }
                    ticket?.let { t ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("No outro celular, entre como aparelho e cole o convite.")
                                OutlinedButton(onClick = {
                                    val clip = ClipData.newPlainText("Convite WiFi Limit", "${t.id}:${t.secretForTransfer()}")
                                    if (Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply {
                                        putBoolean("android.content.extra.IS_SENSITIVE", true)
                                    }
                                    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
                                    notice = "Convite copiado. Transfira apenas ao aparelho de teste."
                                }) { Text("Copiar convite") }
                                Button(enabled = !busy, onClick = {
                                    api { command("Vínculo aprovado.") { it.approveInvite(t.id) }; ticket = null }
                                }) { Text("Confirmar após aceite no aparelho") }
                                TextButton(enabled = !busy, onClick = {
                                    api { command("Convite revogado.") { it.revokeInvite(t.id) }; ticket = null }
                                }) { Text("Cancelar convite") }
                            }
                        }
                    }
                    Text("Aparelhos", style = MaterialTheme.typography.titleMedium)
                    val overview = FamilyOverview.parent(children, links, now)
                    (overview.children.flatMap { it.devices } + overview.unassigned).forEach { entry ->
                        val device = entry.device
                        key(device.id) {
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(children.firstOrNull { it.id == device.childId }?.name ?: "Sem perfil")
                                    Text("Aparelho · " + device.id.toString().takeLast(6))
                                    Text(if (!fresh) "Sem confirmação atual" else when (entry.confirmation.kind) {
                                        ConfirmationKind.NOT_CONFIGURED -> "Limite não definido"
                                        ConfirmationKind.WAITING -> "Aguardando aparelho"
                                        ConfirmationKind.OFFLINE_OR_STALE -> "Sem confirmação recente"
                                        ConfirmationKind.CONFIRMED -> when (entry.confirmation.status) {
                                            DeviceStatus.BLOCKED -> "Wi-Fi bloqueado · confirmado"
                                            DeviceStatus.COUNTING -> "Contando tempo · confirmado"
                                            DeviceStatus.PAUSED -> "Sem contagem · confirmado"
                                            DeviceStatus.INACTIVE -> "Inativo"
                                            else -> "Erro no aparelho"
                                        }
                                    })
                                    var minutes by remember(device.policy?.revision) { mutableStateOf((device.policy?.limitMinutes ?: 120).toString()) }
                                    var pause by remember(device.policy?.revision) { mutableStateOf(device.policy?.manualPause ?: false) }
                                    OutlinedTextField(minutes, { minutes = it.take(4).filter(Char::isDigit) }, label = { Text("Limite diário (minutos)") },
                                        modifier = Modifier.fillMaxWidth(), singleLine = true)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Bloqueio manual")
                                        PureToggle(checked = pause, onCheckedChange = { pause = it }, enabled = fresh && !busy)
                                    }
                                    Button(enabled = fresh && !busy && (minutes.toIntOrNull() ?: 0) in 1..1440, onClick = {
                                        api {
                                            command("Regra enviada; aguardando aparelho.") {
                                                it.publishPolicy(device.id, device.policy?.revision ?: 0L, minutes.toInt(),
                                                    device.policy?.schedule ?: WeeklySchedule(), pause)
                                            }
                                        }
                                    }) { Text("Enviar regra") }
                                    OutlinedButton(enabled = fresh && !busy && selectedChild != null, onClick = {
                                        api { command("Perfil associado.") { it.assignChild(requireNotNull(selectedChild), device.id) } }
                                    }) { Text("Associar ao perfil selecionado") }
                                    TextButton(enabled = fresh && !busy, onClick = {
                                        selectedLink = device.id
                                    }) { Text("Desvincular") }
                                }
                            }
                        }
                    }
                    if (links.isEmpty()) Text("Nenhum aparelho vinculado.")
                } else {
                    if (!monitor.running && !monitor.pending) {
                        OutlinedTextField(code, { code = it }, Modifier.fillMaxWidth(), label = { Text("Convite do responsável") }, singleLine = true)
                        Row { Checkbox(pairingConsent, { pairingConsent = it }); Text("Aceito receber regras de Wi-Fi deste responsável. Posso parar pelo app ou Android.") }
                        Button(enabled = fresh && !busy && pairingConsent && code.contains(":") && !busy, onClick = {
                            val supplied = code.trim()
                            code = ""
                            api { command("Convite aceito. Aguarde aprovação do responsável.") {
                                it.claimInvite(UUID.fromString(supplied.substringBefore(':')), supplied.substringAfter(':'), true)
                            } }
                        }) { Text("Aceitar convite") }
                    }
                    links.forEach { link ->
                        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) {
                            Text("Vínculo aprovado · " + link.id.toString().takeLast(6))
                            Text(link.policy?.let { "Limite recebido: ${it.limitMinutes} min" } ?: "Aguardando regra")
                            Button(enabled = fresh && !busy && !monitor.running && !monitor.pending && startLink == null, onClick = {
                                startLink = link.id
                                if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this@StagingActivity,
                                        Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                                    notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                                else requestVpn()
                            }) { Text("Autorizar controle neste aparelho") }
                            TextButton(enabled = fresh && !busy && !monitor.running && !monitor.pending, onClick = { selectedLink = link.id }) {
                                Text("Desvincular")
                            }
                        } }
                    }
                    Text(when {
                        monitor.pending -> "Aguardando início"
                        monitor.blocking -> "Wi-Fi bloqueado localmente"
                        monitor.counting -> "Medição ativa"
                        monitor.running -> "Controle ativo, aguardando rede/regra"
                        else -> "Controle desligado"
                    })
                    Text("Uso local: ${monitor.quota.usedMs / 60_000} min")
                    if (monitor.running || monitor.pending) {
                        OutlinedButton(onClick = {
                            RemoteMonitorSession.end()
                            startService(Intent(this@StagingActivity, WifiUsageService::class.java)
                                .setAction(WifiUsageService.ACTION_STOP)
                                .putExtra(WifiUsageService.EXTRA_AUTHORIZED_STOP, true))
                        }) { Text("Parar controle e liberar Wi-Fi") }
                    }
                }
            }
        }
        selectedLink?.let { id ->
            AlertDialog(onDismissRequest = { selectedLink = null }, title = { Text("Desvincular aparelho?") },
                text = { Text("As regras remotas deixam de valer após o aparelho receber a revogação.") },
                confirmButton = { TextButton(enabled = !busy, onClick = {
                    selectedLink = null
                    api { command("Vínculo revogado.") { it.revokeLink(id) } }
                }) { Text("Desvincular") } },
                dismissButton = { TextButton(onClick = { selectedLink = null }) { Text("Cancelar") } })
        }
    }
}
