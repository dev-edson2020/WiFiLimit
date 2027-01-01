package br.com.edson.wifilimit.ui.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.Role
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
import br.com.edson.wifilimit.ui.components.PureActionButton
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
    Scaffold(
        containerColor = colors.background,
        bottomBar = {
            Surface(color = colors.background) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceContainer)
                        .selectableGroup()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DashboardSection.entries.forEach { page ->
                        val selected = section == page
                        Box(
                            Modifier.weight(1f).heightIn(min = 48.dp)
                                .testTag("tab_" + page.name.lowercase())
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) colors.primaryContainer else Color.Transparent)
                                .selectable(selected = selected, role = Role.Tab,
                                    onClick = { onNavigate(ParentTab.valueOf(page.name)) })
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(page.label, fontSize = 12.sp, textAlign = TextAlign.Center,
                                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                color = if (selected) colors.secondary else colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 18.dp)) {
            DashboardHeading(section.label, if (section == DashboardSection.SETTINGS) null else "Ajustes",
                onAction = { onNavigate(ParentTab.SETTINGS) })
            // Keep failure feedback visible without overlaying the toggles.
            val alert = monitor.blockError ?: monitor.message?.takeIf { message ->
                listOf("não foi possível", "não permitiu", "não foi iniciado", "desconecte", "ative as notificações", "necessária", "inicie o controle", "não configurado", "controle interrompido", "rede mudou", "permissão de vpn", "vpn desativada").any { message.contains(it, ignoreCase = true) }
            }
            if (alert != null) Text(alert, color = colors.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // All primary controls scroll when content, font scale, or insets require it.
                key(section) {
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (section) {
                            DashboardSection.HOME -> {
                                DashboardCard {
                                    Row(Modifier.fillMaxWidth().heightIn(min = 112.dp)
                                        .padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        DashboardIcon(R.drawable.ic_pure_router)
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text("Controle local", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                            NetworkStatusText(monitor)
                                        }
                                    }
                                }
                                DashboardCard {
                                    DashboardRow("Controle de Wi-Fi",
                                        when {
                                            monitor.pending -> "Aguardando autorização…"
                                            !monitor.running -> "Proteção desativada"
                                            !monitor.protectionArmed -> "Somente medição"
                                            else -> "Proteção ativa"
                                        }, trailing = {
                                            PureToggle(checked = monitor.running, enabled = !monitor.pending,
                                                onCheckedChange = { checked ->
                                                    if (checked) {
                                                        if (state.vpnDisclosureAccepted) onStart(true) else disclosure = true
                                                    } else onStop()
                                                },
                                                modifier = Modifier.testTag("control_toggle").semantics { contentDescription = "Controle de Wi-Fi" })
                                        })
                                }
                                DashboardCard {
                                    DashboardRow("Pausar Wi-Fi",
                                        when {
                                            !monitor.manualPaused -> null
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
                                HomeShortcut("limits", "Limites", "Tempo e horários") { onNavigate(ParentTab.LIMITS) }
                                HomeShortcut("network", "Minha rede", "Conexão e roteador") { onNavigate(ParentTab.NETWORK) }
                                DashboardFootnote("Dados móveis livres.")
                            }
                            DashboardSection.LIMITS -> {
                                val schedule = monitor.schedule
                                DashboardCard {
                                    Row(Modifier.fillMaxWidth().heightIn(min = 118.dp).padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                        PercentageRing(q, 92.dp)
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(remainingLabel(q) + " restantes", fontSize = 17.sp,
                                                fontWeight = FontWeight.SemiBold)
                                            Text(compactMinutes(q.usedMs / 60_000) + " usados hoje", color = colors.onSurfaceVariant,
                                                style = MaterialTheme.typography.bodySmall)
                                            Text("Limite: " + compactMinutes(q.limitMinutes.toLong()), color = colors.onSurfaceVariant,
                                                style = MaterialTheme.typography.bodySmall)
                                            if (TimeNotice.lowTime(monitor.running, monitor.blocking, q.remainingMs))
                                                Text("Pouco tempo restante", color = colors.error, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                                DashboardCard {
                                    DashboardRow("Limite diário", compactMinutes(q.limitMinutes.toLong()) + " por dia", trailing = {
                                        DashboardAction("Alterar",
                                            modifier = Modifier.widthIn(min = 98.dp).semantics { contentDescription = "Alterar limite" },
                                            onClick = { proposed = q.limitMinutes.toString(); dialog = true })
                                    })
                                }
                                DashboardCard {
                                    DashboardRow("Tempo extra", compactMinutes(q.extraMinutes.toLong()), trailing = {
                                        DashboardAction("Adicionar", modifier = Modifier.widthIn(min = 98.dp).testTag("extra_button"),
                                            onClick = { extraDialog = true })
                                    })
                                }
                                DashboardCard {
                                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text("Horário de descanso", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                                if (schedule.enabled && monitor.scheduleActive) {
                                                    Text("Ativo agora", color = colors.onSurfaceVariant,
                                                        style = MaterialTheme.typography.bodySmall)
                                                }
                                            }
                                            PureToggle(checked = schedule.enabled,
                                                onCheckedChange = { enabled ->
                                                    if (!enabled || (schedule.daysMask != 0 && schedule.startMinute != schedule.endMinute))
                                                        onSchedule(schedule.copy(enabled = enabled))
                                                    else scheduleDialog = true
                                                },
                                                modifier = Modifier.testTag("schedule_toggle").semantics { contentDescription = "Horário de descanso" })
                                        }
                                        Row(Modifier.fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(onClick = { scheduleDialog = true })
                                            .semantics { contentDescription = "Configurar horários" }
                                            .heightIn(min = 48.dp),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(WeeklySchedule.formatTime(schedule.startMinute) + " – " + WeeklySchedule.formatTime(schedule.endMinute),
                                                    fontSize = 16.sp)
                                                Text(scheduleDays(schedule), color = colors.onSurfaceVariant,
                                                    style = MaterialTheme.typography.bodySmall)
                                            }
                                            Text("Editar", fontSize = 14.sp, color = colors.secondary)
                                        }
                                    }
                                }
                                DashboardAction("Histórico de Wi-Fi", Modifier.fillMaxWidth(), onClick = { historyDialog = true })
                                DashboardFootnote("O limite conta apenas o uso ativo no Wi-Fi.")
                            }
                            DashboardSection.NETWORK -> {
                                DashboardCard {
                                    Row(Modifier.fillMaxWidth().heightIn(min = 112.dp).padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        DashboardIcon(if (monitor.network.connection == Connection.CELLULAR) R.drawable.ic_pure_cell else R.drawable.ic_nav_network)
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            val title = when {
                                                monitor.network.vpn -> "Outra VPN ativa"
                                                monitor.network.connection == Connection.WIFI -> "Wi-Fi conectado"
                                                monitor.network.connection == Connection.CELLULAR -> "Dados móveis"
                                                monitor.network.connection == Connection.NONE -> "Sem conexão"
                                                else -> "Rede não identificada"
                                            }
                                            Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                            val status = dashboardStatus(monitor)
                                            if (status.label != title) NetworkStatusText(monitor)
                                            else if (monitor.network.quotaConnection == Connection.WIFI)
                                                Text("Internet validada", color = pure.positive, fontSize = 13.sp)
                                        }
                                    }
                                }
                                DashboardCard {
                                    DashboardRow("Endereço local", monitor.network.localIp ?: "Indisponível",
                                        onClick = { detailsDialog = true }, semanticsLabel = "Detalhes da rede")
                                }
                                val gateway = monitor.network.routerAddress
                                DashboardCard {
                                    DashboardRow("IP do roteador", gateway ?: "Indisponível")
                                }
                                DashboardCard {
                                    Column(Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text("Dados móveis", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                        Text("Livres", fontSize = 14.sp, color = pure.positive)
                                    }
                                }
                                DashboardAction("Meu Wi-Fi", Modifier.fillMaxWidth(), enabled = gateway != null,
                                    onClick = { gateway?.let(onOpenRouter) })
                                DashboardFootnote("Abra o roteador para gerenciar bloqueios.")
                            }
                            DashboardSection.SETTINGS -> {
                                DashboardCard {
                                    Column(Modifier.fillMaxWidth().heightIn(min = 78.dp).padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text("Área do responsável", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                        Text(if (state.pinConfigured) "PIN configurado" else "Configure um PIN",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (state.pinConfigured) pure.positive else colors.onSurfaceVariant)
                                    }
                                }
                                DashboardCard {
                                    DashboardRow("Tema escuro", trailing = {
                                        PureToggle(checked = state.dark, onCheckedChange = { toggleTheme() },
                                            modifier = Modifier.testTag("theme_toggle").semantics { contentDescription = "Tema escuro" })
                                    })
                                }
                                DashboardCard {
                                    DashboardRow(if (state.pinConfigured) "Alterar PIN" else "Configurar PIN",
                                        onClick = { if (state.pinConfigured) pinSettings = true else onConfigurePin() })
                                }
                                DashboardCard {
                                    DashboardRow("Modo supervisionado", if (state.pinConfigured) "Tela dos filhos" else "Requer PIN", trailing = {
                                        PureToggle(checked = state.supervisedMode, enabled = state.pinConfigured, onCheckedChange = onSupervisedMode,
                                            modifier = Modifier.testTag("supervision_toggle").semantics { contentDescription = "Modo supervisionado" })
                                    })
                                }
                                DashboardCard { DashboardRow("Ajuda e privacidade", onClick = { helpDialog = true }) }
                                if (state.pinConfigured) DashboardCard {
                                    DashboardRow("Bloquear área do responsável", onClick = onLockParent)
                                }
                                DashboardCard {
                                    Row(Modifier.fillMaxWidth().heightIn(min = 66.dp).padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("WiFi Limit PRO", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                            Text("Em planejamento", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                        }
                                        Text("R$ 19,90", fontSize = 15.sp, color = colors.secondary)
                                    }
                                }
                                DashboardFootnote("Desenvolvido por Edson Meira")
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

private fun compactMinutes(minutes: Long): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0L -> "${minutes / 60}h"
    else -> "${minutes / 60}h ${minutes % 60}min"
}

private fun scheduleDays(schedule: WeeklySchedule): String = when (schedule.daysMask) {
    127 -> "Todos os dias"
    31 -> "Segunda a sexta"
    96 -> "Sábado e domingo"
    0 -> "Nenhum dia selecionado"
    else -> DayOfWeek.values().filter(schedule::selected).joinToString(", ") { shortDay(it) }
}

/** Shared presentation of local state: a label is evidence-based, never a guessed network status. */
private data class DashboardNetworkStatus(val label: String, val tone: Int = 0)
private fun dashboardStatus(monitor: MonitorState): DashboardNetworkStatus {
    val network = monitor.network
    return when {
        monitor.pending -> DashboardNetworkStatus("Iniciando controle")
        monitor.blocking -> DashboardNetworkStatus(when (monitor.restriction) {
            RestrictionReason.MANUAL -> "Wi-Fi pausado"
            RestrictionReason.SCHEDULE -> "Horário de descanso"
            RestrictionReason.QUOTA -> "Limite atingido"
            null -> "Confirmando liberação"
        }, -1)
        monitor.blockError != null -> DashboardNetworkStatus("Proteção indisponível", -1)
        network.vpn -> DashboardNetworkStatus("Outra VPN ativa")
        monitor.running && monitor.protectionArmed && monitor.restriction != null && network.quotaConnection == Connection.WIFI ->
            DashboardNetworkStatus("Bloqueio solicitado")
        network.quotaConnection == Connection.WIFI -> DashboardNetworkStatus("Wi-Fi conectado", 1)
        network.connection == Connection.CELLULAR -> DashboardNetworkStatus("Dados móveis livres", 1)
        network.connection == Connection.WIFI -> DashboardNetworkStatus("Wi-Fi sem internet validada")
        network.connection == Connection.NONE -> DashboardNetworkStatus("Sem conexão")
        else -> DashboardNetworkStatus("Rede não identificada")
    }
}

@Composable
private fun NetworkStatusText(monitor: MonitorState) {
    val colors = MaterialTheme.colorScheme
    val status = dashboardStatus(monitor)
    Text(status.label, fontSize = 13.sp, color = when (status.tone) {
        1 -> LocalPureNeon.current.positive
        -1 -> colors.error
        else -> colors.onSurfaceVariant
    })
}

@Composable
private fun DashboardHeading(section: String, action: String? = null,
                             onAction: () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ic_wifilimit), null, modifier = Modifier.size(42.dp))
            Spacer(Modifier.width(10.dp))
            Text("WiFi Limit", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (action != null) TextButton(onClick = onAction) {
                Text(action, fontSize = 15.sp, color = colors.secondary, fontWeight = FontWeight.Normal)
            }
        }
        Text(section, color = colors.secondary, fontSize = 15.sp, modifier = Modifier.padding(bottom = 4.dp))
    }
}

@Composable
private fun DashboardCard(modifier: Modifier = Modifier.fillMaxWidth(), content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(shape = RoundedCornerShape(20.dp), modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
        border = BorderStroke(1.dp, colors.outlineVariant), content = content)
}

@Composable
private fun DashboardIcon(icon: Int) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(colors.primaryContainer),
        contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, modifier = Modifier.size(26.dp), tint = colors.secondary)
    }
}

@Composable
private fun DashboardRow(title: String, subtitle: String? = null,
                         onClick: (() -> Unit)? = null, semanticsLabel: String? = null,
                         trailing: @Composable (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth()
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .then(if (semanticsLabel != null) Modifier.semantics { contentDescription = semanticsLabel } else Modifier)
        .heightIn(min = 76.dp).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) Text(subtitle, color = colors.onSurfaceVariant, fontSize = 13.sp)
        }
        if (trailing != null) trailing() else if (onClick != null && semanticsLabel == null)
            Icon(painterResource(R.drawable.ic_pure_chevron), null,
                tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun DashboardAction(label: String, modifier: Modifier = Modifier, enabled: Boolean = true,
                            onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(15.dp)
    Surface(onClick = onClick, enabled = enabled, shape = shape, color = colors.surfaceContainer,
        border = BorderStroke(1.dp, colors.outlineVariant), modifier = modifier.heightIn(min = 48.dp)) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(label, fontSize = 15.sp,
                color = if (enabled) colors.secondary else colors.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun DashboardFootnote(label: String) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), textAlign = TextAlign.Center)
}

@Composable
private fun HomeShortcut(tag: String, title: String, subtitle: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    DashboardCard(Modifier.fillMaxWidth().testTag("shortcut_card_$tag")) {
        Row(Modifier.fillMaxWidth().heightIn(min = 94.dp)
            .clickable(onClick = onClick).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, modifier = Modifier.testTag("shortcut_title_$tag"), fontSize = 17.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, modifier = Modifier.testTag("shortcut_subtitle_$tag"), color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
            Icon(painterResource(R.drawable.ic_pure_chevron), null, tint = colors.secondary,
                modifier = Modifier.size(20.dp).testTag("shortcut_icon_$tag"))
        }
    }
}

private fun remainingLabel(quota: DailyQuota): String =
    if (quota.remainingMs <= 300_000L) duration(quota.remainingMs, true).drop(3)
    else compactMinutes((quota.remainingMs + 59_999L) / 60_000L)

@Composable
private fun PercentageRing(quota: DailyQuota, size: Dp) {
    val colors = MaterialTheme.colorScheme
    val proportion = (quota.remainingMs.toDouble() / quota.budgetMs).toFloat().coerceIn(0f, 1f)
    val percent = kotlin.math.round(proportion * 100).toInt()
    val stroke = if (size < 120.dp) 10.dp else 18.dp
    val ringColor = LocalPureNeon.current.ringEnd
    Box(Modifier.size(size).testTag("quota_ring")
        .semantics { contentDescription = "Tempo restante " + duration(quota.remainingMs, true) },
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(stroke / 2)) {
            val style = Stroke(width = stroke.toPx(), cap = StrokeCap.Butt)
            drawArc(colors.surfaceVariant, -90f, 360f, false, style = style)
            if (proportion > 0f)
                drawArc(ringColor, -90f, 360f * proportion, false, style = style)
        }
        Text("$percent%", fontSize = if (size < 120.dp) 18.sp else 30.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun PureAction(text: String, icon: Int, enabled: Boolean = true, onClick: () -> Unit) {
    PureActionButton(text,icon,enabled=enabled,
        modifier=Modifier.fillMaxWidth().then(if(text=="Tempo extra") Modifier.testTag("extra_button") else Modifier),
        onClick=onClick)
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
internal fun ParentPinDialog(prompt: PinPrompt, onSubmit: (String, String) -> Unit, onCancel: () -> Unit) {
    var pin by remember(prompt.mode, prompt.label) { mutableStateOf("") }
    var repeated by remember(prompt.mode, prompt.label) { mutableStateOf("") }
    val create = prompt.mode != PinPromptMode.VERIFY
    AlertDialog(
        onDismissRequest = { if (!prompt.busy) onCancel() },
        properties = DialogProperties(securePolicy = if (BuildConfig.QA_ALL_SCREEN_CAPTURE) SecureFlagPolicy.SecureOff else SecureFlagPolicy.SecureOn),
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
    NETWORK("Minha rede", R.drawable.ic_nav_network),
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
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 18.dp)) {
            DashboardHeading("Meu tempo de Wi-Fi", "Tema", onAction = toggleTheme)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                DashboardCard {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PercentageRing(q, 180.dp)
                        Text(remainingLabel(q) + " restantes", fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center)
                        Text(compactMinutes(q.usedMs / 60_000) + " usados de " + compactMinutes(q.budgetMs / 60_000),
                            fontSize = 14.sp, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                        if (!monitor.running) Text("Controle desativado", style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant)
                        if (monitor.pending || monitor.blocking || monitor.restriction != null || monitor.network.vpn)
                            NetworkStatusText(monitor)
                        if (TimeNotice.lowTime(monitor.running, monitor.blocking, q.remainingMs))
                            Text(TimeNotice.remainingText(q.remainingMs), color = colors.error, fontWeight = FontWeight.Medium)
                        monitor.blockError?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) }
                    }
                }
                if (monitor.schedule.enabled) DashboardCard {
                    DashboardRow("Horário de descanso",
                        WeeklySchedule.formatTime(monitor.schedule.startMinute) + " – " + WeeklySchedule.formatTime(monitor.schedule.endMinute))
                }
                DashboardAction("Área do responsável", Modifier.fillMaxWidth(), onClick = onParentPanel)
                DashboardFootnote("Dados móveis livres.")
            }
        }
    }
}
