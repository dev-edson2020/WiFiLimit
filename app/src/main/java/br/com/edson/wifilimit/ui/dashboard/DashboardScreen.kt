package br.com.edson.wifilimit.ui.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.edson.wifilimit.BuildConfig
import br.com.edson.wifilimit.domain.WeeklySchedule
import br.com.edson.wifilimit.domain.RestrictionReason
import br.com.edson.wifilimit.domain.UsageHistory
import br.com.edson.wifilimit.domain.TimeNotice
import br.com.edson.wifilimit.domain.DailyQuota
import br.com.edson.wifilimit.monitor.MonitorState
import androidx.compose.ui.unit.Dp
import java.time.format.DateTimeFormatter
import java.time.DayOfWeek
import br.com.edson.wifilimit.R
import java.util.Locale

private fun duration(ms: Long, roundUp: Boolean = false): String {
    val seconds = (ms + if (roundUp) 999L else 0L) / 1_000L
    return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, (seconds / 60) % 60, seconds % 60)
}

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    toggleTheme: () -> Unit,
    onLimit: (Int) -> Unit,
    onExtra: (Int) -> Unit,
    onClearExtra: () -> Unit,
    onClearHistory: () -> Unit,
    onSupervisedMode: (Boolean) -> Unit,
    onSchedule: (WeeklySchedule) -> Unit,
    onManualPause: (Boolean) -> Unit,
    onStart: (Boolean) -> Unit,
    onStop: () -> Unit,
    onReset: () -> Unit,
    onOneMinute: () -> Unit,
    onConfigurePin: () -> Unit,
    onChangePin: () -> Unit,
    onRemovePin: () -> Unit,
    onPinSubmit: (String, String) -> Unit,
    onPinCancel: () -> Unit,
    onOpenRouter: (String) -> Unit,
) {
    if (state.supervisedLocal) {
        SupervisedHome(state, toggleTheme, onParentPanel = { onSupervisedMode(false) })
        state.pinPrompt?.let { prompt ->
            ParentPinDialog(prompt = prompt, onSubmit = onPinSubmit, onCancel = onPinCancel)
        }
        return
    }
    val q = state.quota
    val monitor = state.monitor
    var sectionName by rememberSaveable { mutableStateOf(DashboardSection.HOME.name) }
    val section = DashboardSection.valueOf(sectionName)
    BackHandler(section != DashboardSection.HOME || state.pinConfigured) {
        if (section != DashboardSection.HOME) sectionName = DashboardSection.HOME.name
        else onSupervisedMode(true)
    }
    var clearHistoryDialog by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf(false) }
    var extraDialog by remember { mutableStateOf(false) }
    var disclosure by remember { mutableStateOf(false) }
    var scheduleDialog by remember { mutableStateOf(false) }
    var proposed by remember { mutableStateOf(q.limitMinutes.toString()) }
    val colors = MaterialTheme.colorScheme
    val status = when {
        monitor.pending -> "Iniciando controle"
        !monitor.running -> "Controle desativado"
        monitor.blocking -> when (monitor.restriction) {
            RestrictionReason.MANUAL -> "Wi-Fi bloqueado · pausa"
            RestrictionReason.SCHEDULE -> "Wi-Fi bloqueado · horário"
            RestrictionReason.QUOTA -> "Wi-Fi bloqueado · limite atingido"
            null -> "Confirmando liberação"
        }
        monitor.restriction == RestrictionReason.MANUAL -> "Pausa manual solicitada"
        monitor.restriction == RestrictionReason.SCHEDULE -> "Horário restrito"
        q.exhausted -> "Limite atingido"
        monitor.counting -> "Contando Wi-Fi ativo"
        else -> "Medição pausada"
    }
    Scaffold(
        containerColor = colors.background,
        bottomBar = {
            NavigationBar(containerColor = colors.surface) {
                DashboardSection.values().forEach { page ->
                    NavigationBarItem(
                        selected = section == page,
                        onClick = { sectionName = page.name },
                        icon = { Icon(painterResource(page.icon), contentDescription = null, modifier = Modifier.size(24.dp)) },
                        label = { Text(page.label, maxLines = 1) },
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.ic_wifilimit), contentDescription = null, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("WiFi Limit", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("Rede e família • " + BuildConfig.VERSION_NAME, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    if (state.pinConfigured) {
                        FilledTonalIconButton(
                            onClick = { onSupervisedMode(true) },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(painterResource(R.drawable.ic_parent_lock),
                                contentDescription = "Bloquear área do responsável", modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    FilledTonalIconButton(
                        onClick = toggleTheme,
                        modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer,
                        ),
                    ) {
                        Icon(
                            painterResource(if (state.dark) R.drawable.ic_theme_sun else R.drawable.ic_theme_moon),
                            contentDescription = if (state.dark) "Ativar tema claro" else "Ativar tema escuro",
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
            if (section != DashboardSection.HOME && (monitor.message != null || monitor.blockError != null)) {
                Surface(color = colors.surfaceContainer, shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
                    Column(Modifier.padding(10.dp)) {
                        monitor.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        monitor.blockError?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
            key(section) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (section) {
                        DashboardSection.HOME -> {
                            Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Text("CONTROLE NESTE APARELHO • ALFA", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = colors.tertiary)
                                    Text("Limite de Wi-Fi local. Não é necessário acessar o roteador.", style = MaterialTheme.typography.bodyMedium)
                                    monitor.message?.let { Text(it, color = colors.primary, style = MaterialTheme.typography.bodySmall) }
                                    monitor.blockError?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) }
                                }
                            }
                            Text("Meu tempo de Wi-Fi", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(status, fontWeight = FontWeight.Bold, color = if(monitor.blocking || monitor.restriction != null) colors.error else colors.primary)
                                    QuotaRing(q, 174.dp)
                                    if (TimeNotice.lowTime(monitor.running, monitor.blocking, q.remainingMs)) {
                                        Text(TimeNotice.remainingText(q.remainingMs) + " de Wi-Fi.", color = colors.error, fontWeight = FontWeight.Medium)
                                    }
                                    Text("Usado: " + duration(q.usedMs) + " de " + duration(q.budgetMs), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                                    Button(
                                        onClick = { if (monitor.running) onStop() else disclosure = true },
                                        enabled = !monitor.pending,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(16.dp)
                                    ) { Text(if (monitor.running) "Parar controle" else if (monitor.pending) "Iniciando..." else "Iniciar controle") }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { proposed = q.limitMinutes.toString(); dialog = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Limite diário") }
                                        OutlinedButton(onClick = { extraDialog = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Tempo extra") }
                                    }
                                    OutlinedButton(onClick = { onManualPause(!monitor.manualPaused) },
                                        enabled = monitor.running && monitor.protectionArmed,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                        Text(if (monitor.manualPaused) "Retirar pausa manual" else "Pausar Wi-Fi agora")
                                    }
                                    Text("Ao retirar a pausa, o limite diário e os horários ainda podem manter o Wi-Fi bloqueado.",
                                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                    if (BuildConfig.DEBUG) {
                                        Text("Ferramentas de teste", color = colors.onSurfaceVariant, fontSize = 12.sp)
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = onReset, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Zerar contador") }
                                            OutlinedButton(onClick = onOneMinute, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Teste 1 min") }
                                        }
                                        Text("Uso interno: zera também os minutos extras. Teste 1 min altera a cota para 1 minuto.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (monitor.blocking) Text("VPN local ativa. A contagem fica pausada durante o bloqueio. Pare o controle para liberar todas as restrições.", color = colors.error, fontSize = 13.sp)
                                    else if (monitor.restriction != null && monitor.protectionArmed) Text("Restrição solicitada. Bloqueio depende de Wi-Fi validado.", color = colors.error, fontSize = 13.sp)
                                    else if (monitor.restriction != null) Text("Há uma restrição aplicável, mas o bloqueio está desativado.", color = colors.error, fontSize = 13.sp)
                                    if (monitor.running && monitor.restriction == null) Text(if (monitor.protectionArmed) "Bloqueio automático preparado." else "Somente medição; sem bloqueio.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                    Text(if (state.pinConfigured) "Para parar, acesse a área do responsável. Em emergência, desconecte a VPN nas configurações do Android." else "Pare pelo aplicativo ou notificação. Se necessário, desconecte a VPN nas configurações do Android.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
                                modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Regras e horários", fontWeight = FontWeight.Bold)
                                    Text("Limite de " + q.limitMinutes + " min/dia • " + (if (monitor.schedule.enabled) "Agendamento ativo" else "Sem agendamento"))
                                    OutlinedButton(onClick = { sectionName = DashboardSection.LIMITS.name }, modifier = Modifier.fillMaxWidth()) {
                                        Text("Abrir limites")
                                    }
                                    if (!state.pinConfigured) TextButton(onClick = { sectionName = DashboardSection.SETTINGS.name }) {
                                        Text("Configurar PIN do responsável")
                                    }
                                }
                            }
                        }
                        DashboardSection.LIMITS -> {
                            Text("Limites e horários", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
                                modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Limite diário", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text(duration(q.limitMinutes * 60_000L) + " por dia")
                                    Text("Tempo extra: " + q.extraMinutes + " minutos. Alterar o limite conserva o consumo de hoje.",
                                        style = MaterialTheme.typography.bodySmall)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { proposed = q.limitMinutes.toString(); dialog = true }, modifier = Modifier.weight(1f)) { Text("Alterar limite") }
                                        OutlinedButton(onClick = { extraDialog = true }, modifier = Modifier.weight(1f)) { Text("Tempo extra") }
                                    }
                                }
                            }
                            Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
                                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Agendamento de Wi-Fi", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    val schedule = monitor.schedule
                                    val days = DayOfWeek.values().filter { schedule.selected(it) }.joinToString(", ") { shortDay(it) }
                                    Text(if (schedule.enabled) WeeklySchedule.formatTime(schedule.startMinute) + " às " +
                                        WeeklySchedule.formatTime(schedule.endMinute) + " · " + days else "Desativado",
                                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                                    if (schedule.enabled && monitor.scheduleActive) Text("Horário restrito agora", color = colors.error, fontWeight = FontWeight.Medium)
                                    Text("A restrição por horário é aplicada enquanto o controle com VPN estiver em execução.",
                                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                    OutlinedButton(onClick = { scheduleDialog = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Configurar horários") }
                                }
                            }

                            HistoryCard(state, onClear = { clearHistoryDialog = true })
                        }
                        DashboardSection.NETWORK -> {
                            Text("Informações da rede", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
                                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(monitor.network.description, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    HorizontalDivider()
                                    Text("IP local: " + (monitor.network.localIp ?: "Indisponível"))
                                    Text("Gateway: " + (monitor.network.gateway ?: "Indisponível"))
                                    Text(if (monitor.network.screenInteractive && monitor.network.unlocked) "Tela ativa e desbloqueada" else "Tela bloqueada ou inativa", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                    val gateway = monitor.network.routerAddress
                                    OutlinedButton(onClick = { gateway?.let(onOpenRouter) }, enabled = gateway != null, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                        Text("Abrir painel do roteador")
                                    }
                                    Text("Somente acesso ao seu roteador. Utilize suas credenciais administrativas no navegador.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Text("A medição é uma estimativa de tempo ativo da tela, não grava sites, mensagens ou tráfego. Dados móveis e VPN externa ficam fora da cota.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

                        }
                        DashboardSection.SETTINGS -> {
                            Text("Configurações", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
                                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("PIN do responsável", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text(if (state.pinConfigured) "Protegido: informe o PIN uma vez ao entrar na área do responsável."
                                         else "Configure um PIN de 6 números para proteger os ajustes do controle.",
                                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                                    if (state.pinConfigured) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = onChangePin, modifier = Modifier.weight(1f)) { Text("Alterar PIN") }
                                            OutlinedButton(onClick = onRemovePin, modifier = Modifier.weight(1f)) { Text("Remover PIN") }
                                        }
                                    } else Button(onClick = onConfigurePin, modifier = Modifier.fillMaxWidth()) { Text("Configurar PIN") }
                                    Text("O PIN protege os controles do aplicativo. O Android ainda permite que a pessoa desative a VPN ou desinstale o app.",
                                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                }
                            }

                            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
                                modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Modo de uso", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text("Controle local", fontWeight = FontWeight.SemiBold, color = colors.primary)
                                    Text("Este aparelho é monitorado localmente. Não há conta, servidor ou pareamento remoto conectado nesta alfa.")
                                    HorizontalDivider()
                                    Text("Modo supervisionado neste aparelho", fontWeight = FontWeight.SemiBold)
                                    Text("Tela simples com tempo restante. Ao sair da área do responsável, os controles ficam protegidos novamente. A área também bloqueia após 30 segundos fora do app.")
                                    Button(onClick = { onSupervisedMode(true) }, enabled = state.pinConfigured,
                                        modifier = Modifier.fillMaxWidth()) { Text("Ativar modo supervisionado") }
                                    if (!state.pinConfigured) Text("Configure o PIN do responsável primeiro.", color = colors.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall)
                                    HorizontalDivider()
                                    Text("Modo familiar remoto", fontWeight = FontWeight.SemiBold)
                                    Text("Em preparação: um responsável poderá vincular aparelhos com consentimento explícito. Nenhum dado é compartilhado hoje.",
                                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
                                modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Privacidade e segurança", fontWeight = FontWeight.Bold)
                                    Text("O histórico guarda apenas o tempo de Wi-Fi por dia neste aparelho, por até sete dias. Não coleta sites, mensagens, redes ou nomes de aplicativos.")
                                    Text("Em emergência, o controle pode ser parado pela VPN do Android. Não use VPN sempre ativa.")
                                    Text("Versão: " + BuildConfig.VERSION_NAME, color = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
    if (extraDialog) ExtraTimeDialog(q.extraMinutes, onAdd = {
        extraDialog = false; onExtra(it)
    }, onRemove = {
        extraDialog = false; onClearExtra()
    }, onCancel = { extraDialog = false })
    if (clearHistoryDialog) AlertDialog(
        onDismissRequest = { clearHistoryDialog = false },
        title = { Text("Limpar histórico?") },
        text = { Text("Apaga apenas os dias anteriores deste aparelho. O tempo de hoje, limite e agendamento são preservados.") },
        confirmButton = { TextButton(onClick = { clearHistoryDialog = false; onClearHistory() }) { Text("Limpar") } },
        dismissButton = { TextButton(onClick = { clearHistoryDialog = false }) { Text("Cancelar") } },
    )
    if (disclosure) {
        AlertDialog(
            onDismissRequest = { disclosure = false },
            title = { Text("Autorizar controle de Wi-Fi") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Quando o tempo acabar, o WiFi Limit usa uma VPN local para interromper conexões neste aparelho enquanto o Wi-Fi estiver ativo.")
                Text("Não há servidor remoto, inspeção, registro ou envio de tráfego. A VPN pode também interromper acesso à rede local e será liberada quando o controle parar ou o Wi-Fi deixar de ser a rede padrão.")
                Text("Teste primeiro no seu próprio aparelho. Não use VPN sempre ativa. Você pode parar a qualquer momento na notificação ou nas configurações do Android.", style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { TextButton(onClick = { disclosure = false; onStart(true) }) { Text("Autorizar e iniciar") } },
            dismissButton = { TextButton(onClick = { disclosure = false; onStart(false) }) { Text("Somente medir") } }
        )
    }
    if (scheduleDialog) {
        ScheduleDialog(schedule = monitor.schedule, onSave = {
            scheduleDialog = false
            onSchedule(it)
        }, onCancel = { scheduleDialog = false })
    }
    state.pinPrompt?.let { prompt ->
        ParentPinDialog(prompt = prompt, onSubmit = onPinSubmit, onCancel = onPinCancel)
    }
    if (dialog) {
        val valid = proposed.toIntOrNull()?.takeIf { it in 1..1440 }
        AlertDialog(onDismissRequest = { dialog = false }, title = { Text("Limite diário") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = proposed, onValueChange = { proposed = it.filter(Char::isDigit).take(4) },
                        label = { Text("Minutos por dia") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    Text("De 1 a 1.440 minutos. Alterar o limite preserva o tempo usado.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(enabled = valid != null, onClick = { valid?.let(onLimit); dialog = false }) { Text("Salvar") } },
            dismissButton = { TextButton(onClick = { dialog = false }) { Text("Cancelar") } })
    }
}

@Composable
private fun ExtraTimeDialog(currentExtra: Int, onAdd: (Int) -> Unit, onRemove: () -> Unit, onCancel: () -> Unit) {
    var proposed by remember { mutableStateOf("15") }
    val valid = proposed.toIntOrNull()?.takeIf { it in 1..1440 }
    AlertDialog(
        onDismissRequest = onCancel, title = { Text("Tempo extra") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Quanto tempo deseja acrescentar hoje?")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(5, 15, 30, 60).forEach { minutes ->
                        FilterChip(selected = valid == minutes, onClick = { proposed = minutes.toString() },
                            label = { Text("$minutes min") }, modifier = Modifier.weight(1f))
                    }
                }
                OutlinedTextField(value = proposed, onValueChange = { proposed = it.filter(Char::isDigit).take(4) },
                    label = { Text("Minutos extras") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Text("O limite total do dia não ultrapassa 24 horas. O consumo já registrado não muda.", style = MaterialTheme.typography.bodySmall)
                if (currentExtra > 0) TextButton(onClick = onRemove) { Text("Retirar tempo extra de hoje") }
            }
        },
        confirmButton = { TextButton(enabled = valid != null, onClick = { valid?.let(onAdd) }) { Text("Adicionar") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancelar") } },
    )
}

@Composable
private fun ParentPinDialog(prompt: PinPrompt, onSubmit: (String, String) -> Unit, onCancel: () -> Unit) {
    var pin by remember(prompt.mode, prompt.label) { mutableStateOf("") }
    var repeated by remember(prompt.mode, prompt.label) { mutableStateOf("") }
    val create = prompt.mode != PinPromptMode.VERIFY
    AlertDialog(
        onDismissRequest = { if (!prompt.busy) onCancel() },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text(if (create) "Definir PIN do responsável" else "Entre com seu PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (create) "Escolha 6 números e confirme. Guarde o PIN: não há recuperação online nesta versão." else prompt.label)
                OutlinedTextField(
                    value = pin, onValueChange = { pin = it.filter { c -> c in '0'..'9' }.take(6) },
                    label = { Text("PIN de 6 números") }, singleLine = true,
                    enabled = !prompt.busy, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
                if (create) OutlinedTextField(
                    value = repeated, onValueChange = { repeated = it.filter { c -> c in '0'..'9' }.take(6) },
                    label = { Text("Confirme o PIN") }, singleLine = true, enabled = !prompt.busy,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
                prompt.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (prompt.busy) Text("Verificando…", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(enabled = !prompt.busy && pin.length == 6 && (!create || repeated.length == 6),
                onClick = {
                    val first = pin
                    val second = repeated
                    pin = ""
                    repeated = ""
                    onSubmit(first, second)
                }) { Text(if (create) "Salvar PIN" else "Entrar") }
        },
        dismissButton = { TextButton(enabled = !prompt.busy, onClick = onCancel) { Text("Cancelar") } }
    )
}

private fun shortDay(day: DayOfWeek): String = when(day) {
    DayOfWeek.MONDAY -> "Seg"
    DayOfWeek.TUESDAY -> "Ter"
    DayOfWeek.WEDNESDAY -> "Qua"
    DayOfWeek.THURSDAY -> "Qui"
    DayOfWeek.FRIDAY -> "Sex"
    DayOfWeek.SATURDAY -> "Sáb"
    DayOfWeek.SUNDAY -> "Dom"
}

@Composable
private fun ScheduleDialog(schedule: WeeklySchedule, onSave: (WeeklySchedule) -> Unit, onCancel: () -> Unit) {
    var enabled by remember { mutableStateOf(schedule.enabled) }
    var daysMask by remember { mutableStateOf(schedule.daysMask) }
    var start by remember { mutableStateOf(WeeklySchedule.formatTime(schedule.startMinute)) }
    var end by remember { mutableStateOf(WeeklySchedule.formatTime(schedule.endMinute)) }
    val from = WeeklySchedule.parseTime(start)
    val to = WeeklySchedule.parseTime(end)
    val valid = from != null && to != null && (!enabled || (daysMask != 0 && from != to))
    AlertDialog(onDismissRequest = onCancel, title = { Text("Agendar bloqueio do Wi-Fi") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Ativar agendamento", modifier = Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                Text("Dias em que o bloqueio começa")
                DayOfWeek.values().toList().chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        row.forEach { day ->
                            val bit = 1 shl (day.value - 1)
                            FilterChip(selected = daysMask and bit != 0,
                                onClick = { daysMask = daysMask xor bit }, label = { Text(shortDay(day)) })
                        }
                    }
                }
                OutlinedTextField(value = start, onValueChange = { start = it.filter { c -> c.isDigit() || c == ':' }.take(5) },
                    label = { Text("Início (HH:mm)") }, singleLine = true, isError = from == null)
                OutlinedTextField(value = end, onValueChange = { end = it.filter { c -> c.isDigit() || c == ':' }.take(5) },
                    label = { Text("Fim (HH:mm)") }, singleLine = true, isError = to == null)
                if (enabled && daysMask == 0) Text("Escolha pelo menos um dia.", color = MaterialTheme.colorScheme.error)
                if (enabled && from != null && from == to) Text("Início e fim precisam ser diferentes.", color = MaterialTheme.colorScheme.error)
                Text("Exemplo: 22:00 às 07:00 bloqueia durante a noite e termina na manhã seguinte. O tempo diário não é consumido durante o bloqueio aplicado.",
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = {
            if (from != null && to != null && valid) onSave(WeeklySchedule(enabled, daysMask, from, to))
        }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancelar") } },
    )
}

private enum class DashboardSection(val label: String, val icon: Int) {
    HOME("Início", R.drawable.ic_nav_home),
    LIMITS("Limites", R.drawable.ic_nav_limits),
    NETWORK("Rede", R.drawable.ic_nav_network),
    SETTINGS("Ajustes", R.drawable.ic_nav_settings),
}

@Composable
private fun HistoryCard(state: DashboardUiState, onClear: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val formatter = remember { DateTimeFormatter.ofPattern("dd/MM") }
    val days = UsageHistory.timeline(state.monitor.history, state.quota)
    Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Histórico de Wi-Fi", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Últimos sete dias, somente consumo medido neste aparelho.", color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
            days.forEach { day ->
                val record = day.recorded
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (day.current) "Hoje · " + day.date.format(formatter) else day.date.format(formatter),
                        fontWeight = if (day.current) FontWeight.Bold else FontWeight.Normal)
                    Text(if (record == null) "Sem registro" else duration(record.usedMs),
                        color = if (record == null) colors.onSurfaceVariant else colors.onSurface)
                }
                if (record != null) {
                    val fraction = (record.usedMs.toDouble() / record.budgetMs).toFloat().coerceIn(0f, 1f)
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(),
                        color = if (record.usedMs >= record.budgetMs) colors.error else colors.tertiary)
                }
                HorizontalDivider(color = colors.outlineVariant)
            }
            OutlinedButton(onClick = onClear, enabled = state.monitor.history.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()) { Text("Limpar dias anteriores") }
        }
    }
}

@Composable
private fun QuotaRing(quota: DailyQuota, size: Dp) {
    val colors = MaterialTheme.colorScheme
    val proportion = (quota.remainingMs.toDouble() / quota.budgetMs).toFloat().coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).semantics { contentDescription = "Tempo restante " + duration(quota.remainingMs, true) }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(8.dp)) {
                val width = 10.dp.toPx()
                drawArc(colors.surfaceVariant, -90f, 360f, false, style = Stroke(width = width, cap = StrokeCap.Round))
                if (proportion > 0f) drawArc(if (quota.exhausted) colors.error else colors.tertiary, -90f, 360f * proportion, false,
                    style = Stroke(width = width, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(duration(quota.remainingMs, true), fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text("restantes hoje", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun SupervisedHome(state: DashboardUiState, toggleTheme: () -> Unit, onParentPanel: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val q = state.quota
    val monitor = state.monitor
    Scaffold(containerColor = colors.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_wifilimit), contentDescription = null, modifier = Modifier.size(46.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("WiFi Limit", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Modo supervisionado neste aparelho", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                FilledTonalIconButton(onClick = toggleTheme, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(if (state.dark) R.drawable.ic_theme_sun else R.drawable.ic_theme_moon),
                        contentDescription = if (state.dark) "Ativar tema claro" else "Ativar tema escuro",
                        modifier = Modifier.size(26.dp))
                }
            }
            Text("Meu tempo de Wi-Fi", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    val label = when {
                        monitor.blocking -> when(monitor.restriction) {
                            RestrictionReason.MANUAL -> "Wi-Fi pausado pelo responsável"
                            RestrictionReason.SCHEDULE -> "Horário de descanso"
                            RestrictionReason.QUOTA -> "Limite de Wi-Fi atingido"
                            null -> "Verificando liberação"
                        }
                        !monitor.running -> "Controle desativado"
                        monitor.restriction != null -> "Restrição configurada; bloqueio ainda não aplicado"
                        monitor.counting -> "Wi-Fi em uso"
                        else -> "Contagem pausada"
                    }
                    Text(label, fontWeight = FontWeight.Bold, color = if(monitor.blocking) colors.error else colors.primary)
                    QuotaRing(q, 200.dp)
                    if(TimeNotice.lowTime(monitor.running,monitor.blocking,q.remainingMs))
                        Text(TimeNotice.remainingText(q.remainingMs) + " de Wi-Fi.", color = colors.error, fontWeight = FontWeight.Medium)
                    Text("Usado: " + duration(q.usedMs) + " • Limite: " + duration(q.budgetMs), color = colors.onSurfaceVariant)
                    Text("O limite conta o uso ativo em Wi-Fi e não bloqueia o celular inteiro.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (monitor.schedule.enabled) Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Horário de descanso", fontWeight = FontWeight.Bold)
                    Text(WeeklySchedule.formatTime(monitor.schedule.startMinute) + " às " + WeeklySchedule.formatTime(monitor.schedule.endMinute))
                    Text(DayOfWeek.values().filter { monitor.schedule.selected(it) }.joinToString(", ") { shortDay(it) })
                }
            }
            monitor.blockError?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodyMedium) }
            OutlinedButton(onClick = onParentPanel, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Área do responsável")
            }
            Text("O aplicativo funciona localmente e não lê mensagens, sites ou localização. Se necessário, desconecte a VPN nas configurações do Android.",
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}
