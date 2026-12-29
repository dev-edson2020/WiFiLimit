package br.com.edson.wifilimit.ui.dashboard

import androidx.compose.foundation.Canvas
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
    onExtra: () -> Unit,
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
    val q = state.quota
    val monitor = state.monitor
    var dialog by remember { mutableStateOf(false) }
    var disclosure by remember { mutableStateOf(false) }
    var proposed by remember { mutableStateOf(q.limitMinutes.toString()) }
    val colors = MaterialTheme.colorScheme
    val status = when {
        monitor.pending -> "Iniciando controle"
        !monitor.running -> "Controle desativado"
        monitor.blocking -> "Wi-Fi bloqueado"
        q.exhausted -> "Limite atingido"
        monitor.counting -> "Contando Wi-Fi ativo"
        else -> "Medição pausada"
    }
    Scaffold(containerColor = colors.background) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_wifilimit), contentDescription = null, modifier = Modifier.size(48.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("WiFi Limit", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Rede e família • " + BuildConfig.VERSION_NAME, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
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
            Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("CONTROLE LOCAL • VERSÃO DE DESENVOLVIMENTO", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = colors.tertiary)
                    Text("Conta o uso do Wi-Fi com a tela desbloqueada e pode bloquear o acesso ao atingir a cota. Teste no seu aparelho.", style = MaterialTheme.typography.bodyMedium)
                    monitor.message?.let { Text(it, color = colors.primary, style = MaterialTheme.typography.bodySmall) }
                    monitor.blockError?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) }
                }
            }
            Text("Meu tempo de Wi-Fi", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(status, fontWeight = FontWeight.Bold, color = if(q.exhausted) colors.error else colors.primary)
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val proportion = (q.remainingMs.toDouble() / q.budgetMs).toFloat().coerceIn(0f, 1f)
                        Box(Modifier.size(174.dp).semantics { contentDescription = "Tempo restante " + duration(q.remainingMs, true) }, contentAlignment = Alignment.Center) {
                            Canvas(Modifier.fillMaxSize().padding(8.dp)) {
                                val width = 10.dp.toPx()
                                drawArc(colors.surfaceVariant, -90f, 360f, false, style = Stroke(width = width, cap = StrokeCap.Round))
                                if (proportion > 0f) drawArc(if (q.exhausted) colors.error else colors.tertiary, -90f, 360f * proportion, false, style = Stroke(width = width, cap = StrokeCap.Round))
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(duration(q.remainingMs, true), fontSize = 25.sp, fontWeight = FontWeight.Bold)
                                Text("restantes hoje", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                        }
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
                        OutlinedButton(onClick = onExtra, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("+15 min") }
                    }
                    if (BuildConfig.DEBUG) {
                        Text("Ferramentas de teste", color = colors.onSurfaceVariant, fontSize = 12.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onReset, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Zerar contador") }
                            OutlinedButton(onClick = onOneMinute, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Teste 1 min") }
                        }
                        Text("Uso interno: zera também os minutos extras. Teste 1 min altera a cota para 1 minuto.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    if (monitor.blocking) Text("Cota esgotada. VPN local ativa. Pare o controle ou adicione tempo para liberar.", color = colors.error, fontSize = 13.sp)
                    else if (q.exhausted && monitor.protectionArmed) Text("Cota esgotada. Bloqueio depende de Wi-Fi validado.", color = colors.error, fontSize = 13.sp)
                    else if (q.exhausted) Text("Cota esgotada. O bloqueio está desativado.", color = colors.error, fontSize = 13.sp)
                    if (monitor.running && !q.exhausted) Text(if (monitor.protectionArmed) "Bloqueio automático preparado." else "Somente medição; sem bloqueio.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    Text(if (state.pinConfigured) "Para parar, abra o aplicativo e confirme o PIN. Em emergência, desconecte a VPN nas configurações do Android." else "Pare pelo aplicativo ou notificação. Se necessário, desconecte a VPN nas configurações do Android.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("PIN do responsável", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(if (state.pinConfigured) "Protegido: as alterações de limite, tempo extra, teste e parada exigem seu PIN."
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
    }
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
                    Text("De 1 a 1.440 minutos. Alterar o limite preserva o tempo usado. O PIN será solicitado ao salvar se estiver configurado.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(enabled = valid != null, onClick = { valid?.let(onLimit); dialog = false }) { Text("Salvar") } },
            dismissButton = { TextButton(onClick = { dialog = false }) { Text("Cancelar") } })
    }
}

@Composable
private fun ParentPinDialog(prompt: PinPrompt, onSubmit: (String, String) -> Unit, onCancel: () -> Unit) {
    var pin by remember(prompt.mode, prompt.label) { mutableStateOf("") }
    var repeated by remember(prompt.mode, prompt.label) { mutableStateOf("") }
    val create = prompt.mode != PinPromptMode.VERIFY
    AlertDialog(
        onDismissRequest = { if (!prompt.busy) onCancel() },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text(if (create) "Definir PIN do responsável" else "Confirme seu PIN") },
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
                }) { Text(if (create) "Salvar PIN" else "Confirmar") }
        },
        dismissButton = { TextButton(enabled = !prompt.busy, onClick = onCancel) { Text("Cancelar") } }
    )
}
