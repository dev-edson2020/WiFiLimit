package br.com.edson.wifilimit.ui.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.edson.wifilimit.BuildConfig
import br.com.edson.wifilimit.domain.WeeklySchedule
import br.com.edson.wifilimit.domain.Connection
import br.com.edson.wifilimit.domain.ParentTab
import br.com.edson.wifilimit.domain.EntrySurface
import br.com.edson.wifilimit.ui.theme.LocalPureNeon
import br.com.edson.wifilimit.ui.components.PureToggle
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
    onLockParent: () -> Unit,
    onUnlockParent: () -> Unit,
    onNavigate: (ParentTab) -> Unit,
    onBack: () -> Unit,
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
    if (state.entrySurface != EntrySurface.DASHBOARD) {
        if (state.entrySurface == EntrySurface.SUPERVISED)
            SupervisedHome(state, toggleTheme, onParentPanel = onUnlockParent)
        else ParentEntryScreen(state, toggleTheme, onUnlockParent)
        state.pinPrompt?.let { ParentPinDialog(it, onPinSubmit, onPinCancel) }
        return
    }
    val q = state.quota
    val monitor = state.monitor
    val colors = MaterialTheme.colorScheme
    val pure = LocalPureNeon.current
    val section = DashboardSection.valueOf(state.activeTab.name)
    BackHandler { onBack() }
    var clearHistoryDialog by remember(state.entryRevision) { mutableStateOf(false) }
    var historyDialog by remember(state.entryRevision) { mutableStateOf(false) }
    var detailsDialog by remember(state.entryRevision) { mutableStateOf(false) }
    var helpDialog by remember(state.entryRevision) { mutableStateOf(false) }
    var pinSettings by remember(state.entryRevision) { mutableStateOf(false) }
    var debugDialog by remember(state.entryRevision) { mutableStateOf(false) }
    var dialog by remember(state.entryRevision) { mutableStateOf(false) }
    var extraDialog by remember(state.entryRevision) { mutableStateOf(false) }
    var disclosure by remember(state.entryRevision) { mutableStateOf(false) }
    var scheduleDialog by remember(state.entryRevision) { mutableStateOf(false) }
    var proposed by remember(state.entryRevision) { mutableStateOf(q.limitMinutes.toString()) }
    val headline = if (section == DashboardSection.HOME) "WiFi Limit" else section.label
    Scaffold(
        containerColor = colors.background,
        bottomBar = {
            Surface(color = pure.nav) {
                NavigationBar(
                    containerColor = pure.nav,
                    modifier = Modifier.navigationBarsPadding().height(64.dp),
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    tonalElevation = 0.dp,
                ) {
                    DashboardSection.entries.forEach { page ->
                        NavigationBarItem(
                            modifier = Modifier.testTag("tab_" + page.name.lowercase()),
                            selected = section == page,
                            onClick = { onNavigate(ParentTab.valueOf(page.name)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.secondary, selectedTextColor = colors.secondary,
                                indicatorColor = colors.primaryContainer,
                                unselectedIconColor = colors.onSurfaceVariant, unselectedTextColor = colors.onSurfaceVariant,
                            ),
                            icon = { Icon(painterResource(page.icon), contentDescription = null, modifier = Modifier.size(23.dp)) },
                            label = { Text(page.label, maxLines = 1, fontSize = 11.sp) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp)) {
            ScreenHeading(headline, section == DashboardSection.HOME)
            // Keep failure feedback visible without overlaying the toggles.
            val alert = monitor.blockError ?: monitor.message?.takeIf { message ->
                listOf("não foi possível", "não permitiu", "não foi iniciado", "desconecte", "ative as notificações", "necessária", "inicie o controle", "não configurado", "controle interrompido", "rede mudou", "permissão de vpn", "vpn desativada").any { message.contains(it, ignoreCase = true) }
            }
            if (alert != null) Text(alert, color = colors.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                // On regular phones everything primary fits. Smaller screens or large
                // accessibility fonts may scroll rather than clip controls.
                val ringSize = (maxHeight - 340.dp).coerceIn(138.dp, 176.dp)
                key(section) {
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (section) {
                            DashboardSection.HOME -> {
                                Text("Controle da internet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                // This beta controls the current Android only. The future family
                                // list must show verified linked devices, never simulated statuses.
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                                    .background(Brush.horizontalGradient(listOf(pure.limitStart, pure.limitEnd)))
                                    .padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(painterResource(R.drawable.ic_pure_shield), null, tint = colors.secondary, modifier = Modifier.size(31.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("Controle local", fontWeight = FontWeight.Bold)
                                        Text(when {
                                            monitor.pending -> "Aguardando autorização"
                                            !monitor.running -> "Proteção desativada"
                                            !monitor.protectionArmed -> "Somente medição"
                                            else -> "Proteção ativa"
                                        }, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                    }
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { NetworkStatus(monitor) }
                                }
                                PureCard {
                                    PureRow(R.drawable.ic_pure_shield, "Controle de Wi-Fi",
                                        when {
                                            monitor.pending -> "Aguardando autorização…"
                                            !monitor.running -> "Desativado"
                                            !monitor.protectionArmed -> "Somente medição"
                                            else -> "Ativo"
                                        }, trailing = {
                                            PureToggle(checked = monitor.running,
                                                enabled = !monitor.pending,
                                                onCheckedChange = { checked ->
                                                    if (checked) {
                                                        if (state.vpnDisclosureAccepted) onStart(true) else disclosure = true
                                                    } else onStop()
                                                },
                                                modifier = Modifier.testTag("control_toggle").semantics { contentDescription = "Controle de Wi-Fi" })
                                        })
                                    HorizontalDivider(color = colors.outlineVariant)
                                    PureRow(R.drawable.ic_pure_pause, "Pausar Wi-Fi",
                                        when {
                                            !monitor.manualPaused -> "Desativado"
                                            monitor.blocking -> "Bloqueado"
                                            monitor.network.quotaConnection == Connection.WIFI -> "Aplicando…"
                                            else -> "Aguardando Wi-Fi"
                                        }, trailing = {
                                            PureToggle(checked = monitor.manualPaused,
                                                enabled = monitor.running && monitor.protectionArmed && !monitor.pending,
                                                onCheckedChange = onManualPause,
                                                modifier = Modifier.testTag("pause_toggle").semantics { contentDescription = "Pausar Wi-Fi" })
                                        })
                                }
                                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    HomeShortcut("limits", "Limites", "Tempo e horários", R.drawable.ic_nav_limits, Modifier.weight(1f).fillMaxHeight()) { onNavigate(ParentTab.LIMITS) }
                                    HomeShortcut("network", "Minha rede", "Conexão e roteador", R.drawable.ic_nav_network, Modifier.weight(1f).fillMaxHeight()) { onNavigate(ParentTab.NETWORK) }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Icon(painterResource(R.drawable.ic_pure_info), null, modifier = Modifier.size(14.dp), tint = colors.secondary)
                                    Spacer(Modifier.width(5.dp))
                                    Text("Dados móveis livres.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                }
                            }
                            DashboardSection.LIMITS -> {
                                val schedule = monitor.schedule
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    QuotaRing(q, ringSize)
                                    if (TimeNotice.lowTime(monitor.running, monitor.blocking, q.remainingMs))
                                        Text("Pouco tempo restante", color = colors.error, style = MaterialTheme.typography.labelMedium)
                                }
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                                    .background(colors.surfaceContainer).padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Limite diário", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                        Text(compactMinutes(q.limitMinutes.toLong()), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    }
                                    FilledTonalButton(onClick = { proposed = q.limitMinutes.toString(); dialog = true }) {
                                        Text("Alterar", modifier = Modifier.semantics { contentDescription = "Alterar limite" })
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    Metric(compactMinutes(q.usedMs / 60_000), "Usado hoje")
                                    Metric(compactMinutes(q.extraMinutes.toLong()), "Tempo extra")
                                }
                                PureCard {
                                    PureRow(R.drawable.ic_pure_calendar, "Horário de descanso",
                                        if (schedule.enabled) if (monitor.scheduleActive) "Ativo agora" else "Ativo" else "Desativado",
                                        trailing = {
                                            PureToggle(
                                                checked = schedule.enabled,
                                                onCheckedChange = { enabled ->
                                                    if (!enabled || (schedule.daysMask != 0 && schedule.startMinute != schedule.endMinute)) {
                                                        onSchedule(schedule.copy(enabled = enabled))
                                                    } else scheduleDialog = true
                                                },
                                                modifier = Modifier.testTag("schedule_toggle").semantics { contentDescription = "Horário de descanso" })
                                        })
                                    HorizontalDivider(color = colors.outlineVariant)
                                    PureRow(R.drawable.ic_nav_limits,
                                        WeeklySchedule.formatTime(schedule.startMinute) + " – " + WeeklySchedule.formatTime(schedule.endMinute),
                                        scheduleDays(schedule),
                                        onClick = { scheduleDialog = true },
                                        semanticsLabel = "Configurar horários")
                                }
                                PureCard {
                                    PureRow(R.drawable.ic_pure_chart, "Histórico", "Últimos 7 dias",
                                        onClick = { historyDialog = true })
                                }
                                PureAction("Tempo extra", R.drawable.ic_pure_plus) { extraDialog = true }
                            }
                            DashboardSection.NETWORK -> {
                                Column(Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(Modifier.size(132.dp).clip(CircleShape)
                                        .background(Brush.radialGradient(listOf(colors.primaryContainer, colors.background))), contentAlignment = Alignment.Center) {
                                        Icon(painterResource(if (monitor.network.connection == Connection.CELLULAR) R.drawable.ic_pure_cell else R.drawable.ic_nav_network),
                                            null, modifier = Modifier.size(72.dp), tint = colors.secondary)
                                    }
                                    Text(when {
                                        monitor.network.vpn -> "Outra VPN ativa"
                                        monitor.network.connection == Connection.WIFI -> "Wi-Fi conectado"
                                        monitor.network.connection == Connection.CELLULAR -> "Dados móveis"
                                        monitor.network.connection == Connection.NONE -> "Sem conexão"
                                        else -> "Rede não identificada"
                                    }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                    NetworkStatus(monitor)
                                }
                                PureCard {
                                    PureRow(R.drawable.ic_pure_cell, "Dados móveis", "Não limitados", trailing = {
                                        Text("Livres", color = pure.positive, fontWeight = FontWeight.SemiBold)
                                    })
                                    HorizontalDivider(color = colors.outlineVariant)
                                    PureRow(R.drawable.ic_pure_router, "Detalhes da rede", "IP e gateway", onClick = { detailsDialog = true })
                                }
                                val gateway = monitor.network.routerAddress
                                PureAction("Abrir roteador", R.drawable.ic_pure_router, enabled = gateway != null) { gateway?.let(onOpenRouter) }
                                Text("Controle local, sem acesso ao roteador.", Modifier.align(Alignment.CenterHorizontally),
                                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                            DashboardSection.SETTINGS -> {
                                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(painterResource(R.drawable.ic_pure_shield), null, tint = colors.secondary, modifier = Modifier.size(36.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("Área do responsável", fontWeight = FontWeight.Bold)
                                        Text(if (state.pinConfigured) "PIN configurado" else "Configure um PIN", color = colors.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (state.pinConfigured) StatusPill("Protegido", StatusKind.POSITIVE)
                                }
                                PureCard {
                                    PureRow(
                                        if (state.dark) R.drawable.ic_theme_moon else R.drawable.ic_theme_sun, "Tema escuro",
                                        trailing = {
                                            PureToggle(checked = state.dark, onCheckedChange = { toggleTheme() },
                                                modifier = Modifier.testTag("theme_toggle").semantics { contentDescription = "Tema escuro" })
                                        })
                                    HorizontalDivider(color = colors.outlineVariant)
                                    PureRow(R.drawable.ic_pure_key, if (state.pinConfigured) "Alterar PIN" else "Configurar PIN",
                                        onClick = { if (state.pinConfigured) pinSettings = true else onConfigurePin() })
                                    HorizontalDivider(color = colors.outlineVariant)
                                    PureRow(R.drawable.ic_pure_eye, "Modo supervisionado",
                                        if (state.pinConfigured) "Tela dos filhos" else "Requer PIN", trailing = {
                                            PureToggle(checked = state.supervisedMode, enabled = state.pinConfigured,
                                                onCheckedChange = onSupervisedMode,
                                                modifier = Modifier.testTag("supervision_toggle").semantics { contentDescription = "Modo supervisionado" })
                                        })
                                    HorizontalDivider(color = colors.outlineVariant)
                                    PureRow(R.drawable.ic_pure_info, "Ajuda e privacidade", onClick = { helpDialog = true })
                                    if (state.pinConfigured) {
                                        HorizontalDivider(color = colors.outlineVariant)
                                        PureRow(R.drawable.ic_parent_lock, "Bloquear área do responsável", onClick = onLockParent)
                                    }
                                }
                                Card(colors = CardDefaults.cardColors(containerColor = colors.primaryContainer), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(painterResource(R.drawable.ic_pure_crown), null, tint = colors.secondary, modifier = Modifier.size(24.dp))
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text("WiFi Limit PRO", fontWeight = FontWeight.Bold)
                                            Text("Em planejamento", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                        }
                                        Text("R$ 19,90", color = colors.secondary, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Text("Desenvolvido por Edson Meira", Modifier.align(Alignment.CenterHorizontally),
                                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                if (BuildConfig.DEBUG) {
                                    TextButton(onClick = { debugDialog = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                        Text("Ferramentas de teste", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (historyDialog) AlertDialog(onDismissRequest = { historyDialog = false }, title = { Text("Histórico de Wi-Fi") },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            HistoryCard(state) { historyDialog = false; clearHistoryDialog = true }
        } }, confirmButton = { TextButton(onClick = { historyDialog = false }) { Text("Fechar") } })
    if (detailsDialog) AlertDialog(onDismissRequest = { detailsDialog = false }, title = { Text("Detalhes da rede") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(monitor.network.description)
            Text("IP local: " + (monitor.network.localIp ?: "Indisponível"))
            Text("Gateway: " + (monitor.network.gateway ?: "Indisponível"))
            Text(if (monitor.network.screenInteractive && monitor.network.unlocked) "Tela ativa e desbloqueada" else "Tela bloqueada ou inativa")
        } }, confirmButton = { TextButton(onClick = { detailsDialog = false }) { Text("Fechar") } })
    if (helpDialog) AlertDialog(onDismissRequest = { helpDialog = false }, title = { Text("Ajuda e privacidade") },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Como funciona", fontWeight = FontWeight.Bold)
            Text("O limite conta o uso ativo no Wi-Fi deste aparelho, enquanto a tela estiver desbloqueada. Dados móveis ficam livres.")
            Text("Bloqueio e liberação", fontWeight = FontWeight.Bold)
            Text("A VPN local autorizada interrompe conexões em uma rede Wi-Fi validada. Pausa, horário e limite diário são regras independentes. Parar o controle retira todas as restrições. Não use VPN sempre ativa.")
            Text("Proteção dos pais", fontWeight = FontWeight.Bold)
            Text("O PIN protege a área do responsável. O cadeado bloqueia a área; 30 segundos fora do app encerram a sessão. O modo supervisionado só é exibido quando ativado em Ajustes. O Android permite revogar a VPN ou desinstalar.")
            Text("Privacidade", fontWeight = FontWeight.Bold)
            Text("O histórico guarda somente o tempo de Wi-Fi diário por até sete dias. Nenhum site, mensagem, localização ou tráfego é coletado. O modo familiar remoto ainda não está conectado.")
            Text("Emergência: desconecte a VPN nas configurações do Android. O roteador é opcional. Versão " + BuildConfig.VERSION_NAME)
        } }, confirmButton = { TextButton(onClick = { helpDialog = false }) { Text("Fechar") } })
    if (pinSettings) AlertDialog(onDismissRequest = { pinSettings = false }, title = { Text("PIN do responsável") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { pinSettings = false; onChangePin() }, modifier = Modifier.fillMaxWidth()) { Text("Alterar PIN") }
            OutlinedButton(onClick = { pinSettings = false; onRemovePin() }, modifier = Modifier.fillMaxWidth()) { Text("Remover PIN") }
        } }, confirmButton = { TextButton(onClick = { pinSettings = false }) { Text("Fechar") } })
    if (debugDialog && BuildConfig.DEBUG) AlertDialog(onDismissRequest = { debugDialog = false }, title = { Text("Ferramentas de teste") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Uso interno: zera o contador e o bônus de hoje.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = { debugDialog = false; onOneMinute(); onNavigate(ParentTab.HOME) }, modifier = Modifier.fillMaxWidth()) { Text("Teste 1 min") }
            OutlinedButton(onClick = { debugDialog = false; onReset() }, modifier = Modifier.fillMaxWidth()) { Text("Zerar contador") }
        } }, confirmButton = { TextButton(onClick = { debugDialog = false }) { Text("Fechar") } })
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
                Text("Teste primeiro no seu próprio aparelho. Não use VPN sempre ativa. Você pode parar a qualquer momento no aplicativo ou nas configurações do Android.", style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { TextButton(onClick = { disclosure = false; onStart(true) }) { Text("Autorizar e iniciar") } },
            dismissButton = { TextButton(onClick = { disclosure = false }) { Text("Cancelar") } }
        )
    }
    if (scheduleDialog) ScheduleDialog(monitor.schedule, onSave = { scheduleDialog = false; onSchedule(it) }, onCancel = { scheduleDialog = false })
    state.pinPrompt?.let { ParentPinDialog(it, onPinSubmit, onPinCancel) }
    if (dialog) {
        val valid = proposed.toIntOrNull()?.takeIf { it in 1..1440 }
        AlertDialog(onDismissRequest = { dialog = false }, title = { Text("Limite diário") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = proposed, onValueChange = { proposed = it.filter(Char::isDigit).take(4) },
                    label = { Text("Minutos por dia") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                Text("De 1 a 1.440 minutos. O consumo de hoje é preservado.", style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { TextButton(enabled = valid != null, onClick = { valid?.let(onLimit); dialog = false }) { Text("Salvar") } },
            dismissButton = { TextButton(onClick = { dialog = false }) { Text("Cancelar") } })
    }
}

private fun compactMinutes(minutes: Long): String =
    if (minutes < 60) "$minutes min" else String.format(Locale.ROOT, "%dh %02dm", minutes / 60, minutes % 60)

private fun scheduleDays(schedule: WeeklySchedule): String = when (schedule.daysMask) {
    127 -> "Todos os dias"
    31 -> "Segunda a sexta"
    96 -> "Sábado e domingo"
    0 -> "Nenhum dia selecionado"
    else -> DayOfWeek.values().filter(schedule::selected).joinToString(", ") { shortDay(it) }
}

@Composable
private fun ScreenHeading(title: String, showLogo: Boolean) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (showLogo) {
            Image(painterResource(R.drawable.ic_wifilimit), null, modifier = Modifier.size(36.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
    }
}

private enum class StatusKind { POSITIVE, NEGATIVE, NEUTRAL }

@Composable
private fun StatusPill(label: String, kind: StatusKind = StatusKind.NEUTRAL) {
    val colors = MaterialTheme.colorScheme
    val pure = LocalPureNeon.current
    val foreground = when (kind) {
        StatusKind.POSITIVE -> pure.positive
        StatusKind.NEGATIVE -> colors.error
        StatusKind.NEUTRAL -> colors.secondary
    }
    val background = when (kind) {
        StatusKind.POSITIVE -> pure.positiveContainer
        StatusKind.NEGATIVE -> pure.negativeContainer
        StatusKind.NEUTRAL -> colors.secondaryContainer
    }
    Row(Modifier.clip(RoundedCornerShape(30.dp)).background(background).padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(foreground))
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = foreground)
    }
}

@Composable
private fun NetworkStatus(monitor: MonitorState) {
    val network = monitor.network
    when {
        monitor.pending -> StatusPill("Iniciando controle")
        monitor.blocking -> StatusPill(when (monitor.restriction) {
            RestrictionReason.MANUAL -> "Wi-Fi pausado"
            RestrictionReason.SCHEDULE -> "Horário de descanso"
            RestrictionReason.QUOTA -> "Limite atingido"
            null -> "Confirmando liberação"
        }, StatusKind.NEGATIVE)
        monitor.blockError != null -> StatusPill("Proteção indisponível", StatusKind.NEGATIVE)
        network.vpn -> StatusPill("Outra VPN ativa")
        monitor.running && monitor.protectionArmed && monitor.restriction != null && network.quotaConnection == Connection.WIFI ->
            StatusPill("Bloqueio solicitado")
        network.quotaConnection == Connection.WIFI -> StatusPill("Wi-Fi livre", StatusKind.POSITIVE)
        network.connection == Connection.CELLULAR -> StatusPill("Dados móveis livres", StatusKind.POSITIVE)
        network.connection == Connection.WIFI -> StatusPill("Wi-Fi sem internet validada")
        network.connection == Connection.NONE -> StatusPill("Sem conexão")
        else -> StatusPill("Rede não identificada")
    }
}

@Composable
private fun PureCard(content: @Composable ColumnScope.() -> Unit) {
    Card(shape = RoundedCornerShape(19.dp), modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(horizontal = 16.dp), content = content)
    }
}

@Composable
private fun PureRow(icon: Int, title: String, subtitle: String? = null,
                    onClick: (() -> Unit)? = null, semanticsLabel: String? = null,
                    trailing: @Composable (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val click = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(Modifier.fillMaxWidth().then(click).then(if (semanticsLabel != null) Modifier.semantics { contentDescription = semanticsLabel } else Modifier)
        .heightIn(min = 60.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, tint = colors.secondary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (trailing != null) trailing() else if (onClick != null) Icon(painterResource(R.drawable.ic_pure_chevron), null,
            tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun HomeShortcut(tag: String, title: String, subtitle: String, icon: Int, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(onClick = onClick, shape = RoundedCornerShape(19.dp), modifier = modifier.testTag("shortcut_card_$tag"),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(
            Modifier.fillMaxWidth().padding(15.dp).heightIn(min = 92.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(painterResource(icon), null, tint = colors.secondary,
                modifier = Modifier.size(31.dp).testTag("shortcut_icon_$tag"))
            Text(title, modifier = Modifier.testTag("shortcut_title_$tag"),
                fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center)
            Text(subtitle, modifier = Modifier.testTag("shortcut_subtitle_$tag"),
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Metric(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PureAction(text: String, icon: Int, enabled: Boolean = true, onClick: () -> Unit) {
    val pure = LocalPureNeon.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val background = if (enabled) Modifier.background(Brush.horizontalGradient(listOf(pure.buttonStart, pure.buttonEnd)), shape)
        else Modifier
    Button(onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).then(background).then(if (text == "Tempo extra") Modifier.testTag("extra_button") else Modifier), shape = shape,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = colors.onPrimary)) {
        Icon(painterResource(icon), null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, fontWeight = FontWeight.Bold)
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
                    PureToggle(checked = enabled, onCheckedChange = { enabled = it },
                        modifier = Modifier.testTag("schedule_dialog_toggle").semantics { contentDescription = "Ativar agendamento" })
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
internal fun QuotaRing(quota: DailyQuota, size: Dp) {
    val colors = MaterialTheme.colorScheme
    val pure = LocalPureNeon.current
    val proportion = (quota.remainingMs.toDouble() / quota.budgetMs).toFloat().coerceIn(0f, 1f)
    val remaining = if (quota.remainingMs <= 300_000L) duration(quota.remainingMs, true).drop(3)
        else compactMinutes((quota.remainingMs + 59_999L) / 60_000L)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).semantics { contentDescription = "Tempo restante " + duration(quota.remainingMs, true) }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(10.dp)) {
                val width = 10.dp.toPx()
                drawArc(colors.surfaceVariant, -90f, 360f, false, style = Stroke(width = width, cap = StrokeCap.Round))
                if (proportion > 0f) {
                    if (pure.dark) drawArc(pure.ringStart.copy(alpha = .19f), -90f, 360f * proportion, false,
                        style = Stroke(width = 20.dp.toPx(), cap = StrokeCap.Round))
                    drawArc(brush = Brush.sweepGradient(listOf(pure.ringEnd, pure.ringStart, pure.ringEnd)),
                        startAngle = -90f, sweepAngle = 360f * proportion, useCenter = false,
                        style = Stroke(width = width, cap = StrokeCap.Round))
                } else drawArc(colors.error, -90f, 360f, false, style = Stroke(width = width, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("RESTANTE HOJE", fontWeight = FontWeight.SemiBold, letterSpacing = 0.9.sp,
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                Text(remaining, fontSize = if (size < 172.dp) 25.sp else 35.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ParentEntryScreen(state: DashboardUiState, toggleTheme: () -> Unit, onEnter: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Scaffold(containerColor = colors.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                FilledTonalIconButton(onClick = toggleTheme, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(if (state.dark) R.drawable.ic_theme_sun else R.drawable.ic_theme_moon),
                        if (state.dark) "Ativar tema claro" else "Ativar tema escuro")
                }
            }
            Spacer(Modifier.height(66.dp))
            Image(painterResource(R.drawable.ic_wifilimit), null, modifier = Modifier.size(100.dp))
            Spacer(Modifier.height(18.dp))
            Text("WiFi Limit", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.displaySmall)
            Text("Controle de Wi-Fi da família", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(28.dp))
            PureAction("Área do responsável", R.drawable.ic_parent_lock, onClick = onEnter)
            Spacer(Modifier.height(12.dp))
            Text("Acesso protegido por PIN.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SupervisedHome(state: DashboardUiState, toggleTheme: () -> Unit, onParentPanel: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val q = state.quota
    val monitor = state.monitor
    Scaffold(containerColor = colors.background) { padding ->
        BoxWithConstraints(Modifier.padding(padding).fillMaxSize().padding(horizontal = 20.dp)) {
            val ringSize = (maxHeight - 285.dp).coerceIn(150.dp, 224.dp)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.ic_wifilimit), null, modifier = Modifier.size(38.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("WiFi Limit", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("Modo supervisionado", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    FilledTonalIconButton(onClick = toggleTheme, modifier = Modifier.size(48.dp)) {
                        Icon(painterResource(if (state.dark) R.drawable.ic_theme_sun else R.drawable.ic_theme_moon),
                            contentDescription = if (state.dark) "Ativar tema claro" else "Ativar tema escuro")
                    }
                }
                NetworkStatus(monitor)
                QuotaRing(q, ringSize)
                Text(compactMinutes(q.usedMs / 60_000) + " usados · " + compactMinutes(q.budgetMs / 60_000) + " de limite",
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                if (!monitor.running) Text("Controle desativado", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                if (TimeNotice.lowTime(monitor.running, monitor.blocking, q.remainingMs))
                    Text(TimeNotice.remainingText(q.remainingMs), color = colors.error, fontWeight = FontWeight.SemiBold)
                if (monitor.schedule.enabled) PureCard {
                    PureRow(R.drawable.ic_pure_calendar, "Horário de descanso",
                        WeeklySchedule.formatTime(monitor.schedule.startMinute) + " – " + WeeklySchedule.formatTime(monitor.schedule.endMinute))
                }
                monitor.blockError?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) }
                PureAction("Área do responsável", R.drawable.ic_parent_lock, onClick = onParentPanel)
                Text("Dados móveis livres.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
