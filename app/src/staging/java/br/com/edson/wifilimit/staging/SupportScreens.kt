package br.com.edson.wifilimit.staging

import android.app.TimePickerDialog
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import br.com.edson.wifilimit.family.DevicePolicy
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import br.com.edson.wifilimit.R
import br.com.edson.wifilimit.domain.WeeklySchedule
import br.com.edson.wifilimit.ui.theme.LocalPureNeon
import java.util.Locale

internal enum class SupportPage(val title: String, val icon: Int) {
    ACCOUNT("Conta", R.drawable.v1_icon_account),
    PIN("Alterar PIN", R.drawable.v1_icon_lock),
    PERMISSIONS("Permissões", R.drawable.v1_icon_permission),
    PRIVACY("Privacidade", R.drawable.v1_icon_shield),
    HELP("Ajuda", R.drawable.v1_icon_question),
    PRO("WiFi Limit PRO", R.drawable.v1_crown),
    SPEED("Velocidade", R.drawable.v1_icon_wifi)
}

private val c @Composable get() = MaterialTheme.colorScheme
private val tonal @Composable get() = DesignV1.tonal(LocalPureNeon.current.dark)

@Composable private fun Hint(text: String, centered: Boolean = false) {
    Text(text, Modifier.fillMaxWidth(), color = c.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp,
        textAlign = if (centered) TextAlign.Center else TextAlign.Start)
}

@Composable private fun Symbol(icon: Int, destructive: Boolean = false) {
    Icon(painterResource(icon), null, Modifier.size(44.dp)
        .background(if (destructive) c.errorContainer else tonal, RoundedCornerShape(14.dp)).padding(10.dp),
        tint = if (destructive) c.error else c.primary)
}

@Composable private fun Panel(action:(()->Unit)?=null,content: @Composable RowScope.() -> Unit) {
    val modifier=Modifier.fillMaxWidth().then(if(action!=null)Modifier.clickable(role=Role.Button,onClick=action) else Modifier)
    Surface(modifier, shape = DesignV1.shape, color = c.surfaceContainer,
        contentColor = c.onSurface, border = BorderStroke(1.dp, c.outlineVariant)) {
        Row(Modifier.heightIn(min = 68.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable private fun Info(icon: Int, title: String, detail: String, destructive: Boolean = false,action:(()->Unit)?=null) {
    Panel(action) {
        Symbol(icon, destructive)
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, color = if (destructive) c.error else c.onSurface)
            Hint(detail)
        }
    }
}

@Composable internal fun AccountPage(parent: Boolean, canExit: Boolean, open: () -> Unit, logout: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Info(R.drawable.v1_icon_account, if (parent) "Responsável" else "Família",
        if (parent) "Sessão familiar aberta neste aparelho" else "Acesse a área familiar para gerenciar perfis.")
    FamilyButton(if (parent) "Abrir Família" else "Acessar Família", true, open)
    if (parent) {
        Button({ confirm = true }, enabled = canExit, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.errorContainer, contentColor = c.error)) {
            Icon(painterResource(R.drawable.v3_logout), null, Modifier.size(20.dp))
            Text("Sair da conta", Modifier.padding(start = 8.dp))
        }
        if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Sair da conta?") },
            text = { Text("Encerra o acesso familiar neste aparelho. O login do roteador é separado.") },
            confirmButton = { TextButton({ confirm = false; logout() }, enabled = canExit) { Text("Sair") } },
            dismissButton = { TextButton({ confirm = false }) { Text("Cancelar") } })
    }
}

@Composable internal fun PermissionsPage() {
    val context = LocalContext.current
    val notifications = NotificationManagerCompat.from(context).areNotificationsEnabled()
    Text("Neste aparelho", fontWeight = FontWeight.Bold)
    Info(R.drawable.v1_icon_shield, "Controle de Wi-Fi", "A autorização de VPN é solicitada no aparelho supervisionado.")
    Info(R.drawable.v3_bell, "Notificações", if (notifications) "Permitidas pelo Android" else "Desativadas no Android")
    Info(R.drawable.v3_camera, "Câmera", "O leitor do Google Play Services usa a câmera ao ler um QR Code.")
}

@Composable internal fun PrivacyPage(canDelete:Boolean=false,deleteAccount:(()->Unit)?=null,openFamily:(()->Unit)?=null) {
    var confirm by remember { mutableStateOf(false) }
    Info(R.drawable.v1_icon_shield, "Política de privacidade", "Documento indisponível nesta versão.")
    Info(R.drawable.v3_doc, "Termos de uso", "Documento indisponível nesta versão.")
    val action:(()->Unit)?=when{
        canDelete&&deleteAccount!=null->{ { confirm=true } }
        openFamily!=null->openFamily
        else->null
    }
    Info(R.drawable.v3_trash,"Excluir conta",when{
        deleteAccount!=null->"Remove a conta e os perfis familiares."
        openFamily!=null->"Entre na área Família."
        else->"Exclusão indisponível. Sair da conta não exclui os perfis."
    },true,action)
    if(confirm&&deleteAccount!=null)AlertDialog(
        modifier=Modifier.testTag("privacy_delete_confirm"),
        onDismissRequest={confirm=false},title={Text("Excluir sua conta?")},
        text={Text("Os perfis e as regras familiares serão removidos. Os aparelhos serão liberados ao se conectar. Seu roteador não será alterado.")},
        dismissButton={TextButton({confirm=false}){Text("Cancelar")}},
        confirmButton={TextButton({confirm=false;deleteAccount()},enabled=canDelete,
            colors=ButtonDefaults.textButtonColors(contentColor=c.error)){Text("Confirmar com Google")}}
    )
}

@Composable internal fun HelpPage() {
    var expanded by remember { mutableIntStateOf(0) }
    listOf(
        "Como bloquear um dispositivo?" to "Em Meu Wi-Fi, entre no roteador compatível e ative a chave da regra. Confira o estado após a atualização.",
        "Como vincular um aparelho?" to "Em Família, escolha o perfil e gere o QR Code. Leia no Android do filho e confirme o vínculo.",
        "Como definir o limite diário?" to "Em Limite diário, escolha um aparelho vinculado, ajuste o tempo e salve. Aguarde a confirmação do aparelho.",
        "Roteador não compatível?" to "Use Família para controlar o Wi-Fi dos aparelhos Android vinculados.",
        "Como recuperar o acesso?" to "Para a senha do roteador, consulte o administrador da rede. Para a conta Google, use a recuperação do Google."
    ).forEachIndexed { index, (question, answer) ->
        val open = index == expanded
        Surface(shape = DesignV1.shape, color = c.surfaceContainer, contentColor = c.onSurface,
            border = BorderStroke(1.dp, c.outlineVariant)) {
            Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { expanded = if (open) -1 else index }
                .semantics { stateDescription = if (open) "Expandido" else "Recolhido" }.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(question, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    Icon(painterResource(if (open) R.drawable.v2_minus else R.drawable.v2_plus), null,
                        Modifier.size(20.dp), tint = c.primary)
                }
                if (open) { Spacer(Modifier.height(10.dp)); Hint(answer) }
            }
        }
    }
}

@Composable internal fun ProPage(active: Boolean = false) {
    Column(Modifier.fillMaxWidth().background(DesignV1.petrol, DesignV1.shape).padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.v1_crown), null, Modifier.size(96.dp))
        Text(if (active) "PRO ativo" else "R$ 19,90", color = DesignV1.gold,
            fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
        Text(if (active) "Benefícios liberados" else "Preço proposto · Compra única", color = Color(0xFFB4C8D2))
    }
    Text(if (active) "Seus benefícios" else "Recursos previstos", fontWeight = FontWeight.Bold)
    Info(R.drawable.v2_family, "Família", "Mais perfis familiares")
    Info(R.drawable.v1_icon_wifi, "Meu Wi-Fi", "Mais aparelhos gerenciados")
    Info(R.drawable.v3_clock, "Agendamentos", "Vários horários de bloqueio")
    if (!active) {
        Button({}, enabled = false, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(
                disabledContainerColor = DesignV1.petrol, disabledContentColor = DesignV1.gold)) {
            Text("Comprar PRO · Indisponível")
        }
        Hint("Teste de 7 dias, compra e restauração indisponíveis nesta versão.", true)
    }
}


@Composable internal fun SpeedPage(connection: String, reading: SpeedReading? = null, notice: String? = null, running: Boolean = false, enabled: Boolean = notice != null, action: () -> Unit = {}) {
    fun metric(value: Double?) = value?.let { String.format(Locale.forLanguageTag("pt-BR"), "%.1f", it) } ?: "—"
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Symbol(R.drawable.v1_icon_wifi)
        Text(connection, fontWeight = FontWeight.Bold)
    }
    Hint("Download", true)
    val track = if (LocalPureNeon.current.dark) Color(0xFF283848) else Color(0xFFCDDAE8)
    val accent = c.primary
    Box(Modifier.fillMaxWidth().height(230.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(222.dp)) {
            val radius = 6.dp.toPx()
            val stroke = Stroke(radius * 2, cap = StrokeCap.Round)
            val rect = Size(size.width - radius * 2, size.height - radius * 2)
            drawArc(track, 135f, 270f, false, Offset(radius, radius), rect, style = stroke)
            if (reading != null) drawArc(accent, 135f, (reading.download / 500).coerceIn(0.0, 1.0).toFloat() * 270f,
                false, Offset(radius, radius), rect, style = stroke)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(metric(reading?.download), fontSize = 42.sp, lineHeight = 50.sp, fontWeight = FontWeight.Bold)
            Text("Mbps", color = c.onSurfaceVariant)
        }
        Row(Modifier.align(Alignment.BottomCenter).width(178.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("0", color = c.onSurfaceVariant); Text("500", color = c.onSurfaceVariant)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(Triple("Upload",metric(reading?.upload),"Mbps"), Triple("Ping",reading?.ping?.toString() ?: "—","ms"))
            .forEach { (title, value, unit) ->
                Box(Modifier.weight(1f)) {
                    Panel {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(painterResource(if (unit == "ms") R.drawable.v3_latency else R.drawable.v3_upload_speed),
                                    null, Modifier.size(20.dp), tint = c.primary)
                                Text(title, Modifier.padding(start = 8.dp))
                            }
                            Text(value, fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 36.sp)
                            Hint(unit, true)
                        }
                    }
                }
            }
    }
    FamilyButton(if (running) "Cancelar" else if (reading == null) "Iniciar teste" else "Testar novamente", enabled, action)
    Hint(notice ?: if (reading == null) "Medição indisponível nesta versão." else "Resultado ilustrativo", true)
}

@Composable internal fun SchedulePage(
    name: String, policy: DevicePolicy? = null, editable: Boolean = false,
    onDismissRouter: (() -> Unit)? = null, clientDraft: Boolean = false, existingNames: List<String> = emptyList(),
    onCreate: ((String, WeeklySchedule) -> Unit)? = null,
    clientDraftAvailable: Boolean = true, onRefreshExpiredDraft: (() -> Unit)? = null,
    routerClockWarning: String = "",
    routerEdit: Boolean = false, onEdit: ((WeeklySchedule) -> Unit)? = null,
    publish: ((WeeklySchedule, Boolean) -> Unit)? = null
) {
    val routerDraft = clientDraft || routerEdit
    val initial = policy?.schedule ?: if (routerDraft) WeeklySchedule(daysMask = 0,
        startMinute = 18 * 60, endMinute = 20 * 60) else WeeklySchedule(daysMask = 0)
    var ruleName by remember { mutableStateOf("") }
    val nameError = when {
        ruleName.length > 10 -> "Use no máximo 10 caracteres."
        ruleName.isNotEmpty() && (!ruleName.matches(Regex("[A-Za-z0-9 _-]+")) || ruleName != ruleName.trim()) ->
            "Use letras sem acentos, números, hífen, sublinhado ou espaços internos."
        existingNames.any { it.equals(ruleName, true) } -> "Já existe uma regra com esse nome."
        else -> ""
    }
    var confirm by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var mode by remember { mutableIntStateOf(when {
        routerDraft || initial.enabled -> 1
        policy == null || policy.manualPause -> 0
        else -> 2
    }) }
    val timed = mode == 1
    var start by remember { mutableIntStateOf(initial.startMinute) }
    var end by remember { mutableIntStateOf(initial.endMinute) }
    var days by remember { mutableIntStateOf(if (initial.enabled) initial.daysMask else 0) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Symbol(R.drawable.v1_icon_wifi)
        Text(name, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    }
    if (policy != null) Hint("Qualquer Wi-Fi · Hora local do aparelho vinculado. O limite diário continua valendo.")
    else if (clientDraft) {
        Hint("A regra será criada desativada. O acesso permanece inalterado.")
        val focus = LocalFocusManager.current
        OutlinedTextField(ruleName, { ruleName = it }, Modifier.fillMaxWidth().testTag("rule_name"),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            label = { Text("Nome da regra") }, singleLine = true, isError = nameError.isNotEmpty(),
            supportingText = { Text(nameError.ifEmpty { "1 a 10 caracteres" }) })
    }
    else if (routerEdit) Hint("Escolha o novo horário. A regra permanece desativada.")
    else {
        Hint("Agendamento indisponível neste roteador.")
        TextButton(onClick = { onDismissRouter?.invoke() }) { Text("Voltar") }
        return
    }
    Text(if (routerDraft) "Horário no roteador" else "Bloqueio", fontWeight = FontWeight.Bold)
    if (routerDraft && routerClockWarning.isNotBlank()) Hint(routerClockWarning, true)
    if (!routerDraft) Row(Modifier.fillMaxWidth().background(c.surfaceContainer, DesignV1.shape).padding(4.dp)) {
        val choices = if (policy == null) listOf("Sempre","Por horário") else listOf("Sempre","Por horário","Desativado")
        choices.forEachIndexed { index, label ->
            val chosen = mode == index
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                .background(if (chosen) tonal else Color.Transparent)
                .clickable(role = Role.RadioButton) { mode = index }
                .semantics { selected = chosen }, contentAlignment = Alignment.Center) { Text(label) }
        }
    }
    if (timed) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf("De", "Até").forEachIndexed { i, title ->
                val minute = if (i == 0) start else end
                Column(Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surfaceContainer)
                        .clickable(role = Role.Button) {
                            TimePickerDialog(context, { _, h, m ->
                                if (i == 0) start = h * 60 + m else end = h * 60 + m
                            }, minute / 60, minute % 60, true).show()
                        }.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(WeeklySchedule.formatTime(minute), fontWeight = FontWeight.Bold)
                        Icon(painterResource(R.drawable.v3_clock), null, Modifier.size(20.dp), tint = c.primary)
                    }
                }
            }
        }
        Text("Dias da semana", fontWeight = FontWeight.Bold)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val perLine = if (maxWidth >= 354.dp && androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.1f) 7 else 4
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Seg","Ter","Qua","Qui","Sex","Sáb","Dom").chunked(perLine).forEachIndexed { line, labels ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        labels.forEachIndexed { offset, label ->
                            val i = line * perLine + offset
                            val bit = 1 shl i
                            val on = days and bit != 0
                            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (on) tonal else c.surfaceContainer)
                                .border(1.dp, if (on) c.primary else c.outlineVariant, RoundedCornerShape(12.dp))
                                .clickable(role = Role.Checkbox) { days = days xor bit }
                                .semantics { selected = on }, contentAlignment = Alignment.Center) {
                                Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        if (end < start) Hint(if (routerDraft) "Escolha um intervalo no mesmo dia." else "Termina no dia seguinte.", true)
        if (end == start) Hint("Escolha horários diferentes.", true)
        if (days == 0) Hint("Selecione pelo menos um dia.", true)
    }
    if (routerDraft) {
        val wholeDay = start == 0 && end == 1439
        if (wholeDay) Hint("Dia todo ainda não está disponível.")
        if (!clientDraftAvailable) {
            Hint(if (routerEdit) "Consulta expirada. Nenhum horário foi salvo." else "Consulta expirada. Nenhuma regra foi criada.", true)
            TextButton(onClick = { onRefreshExpiredDraft?.invoke() }, enabled = onRefreshExpiredDraft != null) { Text("Voltar e atualizar") }
        }
        val valid = clientDraftAvailable && days != 0 && start < end && !wholeDay &&
            (if (routerEdit) onEdit != null else ruleName.isNotBlank() && nameError.isEmpty() && onCreate != null)
        FamilyButton(if (routerEdit) "Revisar horário" else "Revisar regra", valid) { confirm = true }
        if (confirm && valid) {
            val selected = listOf("Seg","Ter","Qua","Qui","Sex","Sáb","Dom")
                .filterIndexed { i, _ -> days and (1 shl i) != 0 }.joinToString(", ")
            AlertDialog(onDismissRequest = { confirm = false },
                modifier = Modifier.testTag("rule_review"),
                title = { Text(if (routerEdit) "Salvar novo horário?" else "Criar regra desativada?") },
                text = { Text((if (routerEdit) name else "$name · $ruleName")+"\n$selected\n${WeeklySchedule.formatTime(start)} – ${WeeklySchedule.formatTime(end)}\n\n"+
                    (if (routerEdit) "O horário anterior será substituído. A regra permanecerá desativada." else "A criação não bloqueia o aparelho. Confira a regra antes de ativar.")+
                    if (routerClockWarning.isNotBlank()) "\n\n$routerClockWarning" else "") },
                dismissButton = { TextButton({ confirm = false }) { Text("Cancelar") } },
                confirmButton = { TextButton({
                    confirm = false
                    val plan = WeeklySchedule(true, days, start, end)
                    if (routerEdit) onEdit?.invoke(plan) else onCreate?.invoke(ruleName, plan)
                }) { Text(if (routerEdit) "Salvar horário" else "Criar desativada") } })
        }
        return
    }
    if (policy == null || publish == null) return
    val pause = mode == 0
    val message = when (mode) {
        0 -> "Ativa a pausa manual contínua e desativa o horário."
        1 -> "Aplica o horário nos dias de início selecionados e desliga a pausa manual."
        else -> "Desativa o horário e a pausa manual."
    }
    Hint(message)
    val valid = !timed || (days != 0 && start != end)
    val plan = if (timed && valid) WeeklySchedule(true, days, start, end) else initial.copy(enabled = false)
    val canSave = editable && valid && (plan != initial || pause != policy.manualPause)
    FamilyButton("Salvar bloqueio", canSave) { confirm = true }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Confirmar alteração") },
        text = { Text("$name\n$message O limite diário permanece. Aguarde a confirmação do aparelho.") },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancelar") } },
        confirmButton = { TextButton({ confirm = false; publish(plan, pause) }, enabled = canSave) { Text("Confirmar") } })
}
