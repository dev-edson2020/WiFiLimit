package br.com.edson.wifilimit.staging

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import br.com.edson.wifilimit.R
import br.com.edson.wifilimit.domain.DailyQuota
import br.com.edson.wifilimit.family.*
import br.com.edson.wifilimit.ui.components.PureToggle
import br.com.edson.wifilimit.ui.theme.LocalPureNeon
import java.time.Instant
import java.util.UUID

internal enum class FamilyPage(val title: String) {
    PEOPLE("Família"), LIMITS("Limite diário"), PROFILE("Perfil"), DETAIL("Limite diário"),
    SCHEDULE("Agendamento"), INVITE("Vincular aparelho"), QUICK("Controles rápidos")
}

private val colors @Composable get() = MaterialTheme.colorScheme
private val dark @Composable get() = LocalPureNeon.current.dark
private fun count(n: Int) = if (n == 1) "1 aparelho" else "$n aparelhos"
internal fun LinkedDevice.label(distinguish: Boolean) =
    if (distinguish) "Aparelho · " + id.toString().takeLast(6) else "Aparelho"
private val FamilyCardState.fraction: Float?
    get() = remainingSeconds?.let { left -> limitMinutes?.let { (left / (60f * it)).coerceIn(0f,1f) } }

@Composable private fun Caption(text: String, tint: Color = colors.onSurfaceVariant) {
    Text(text, fontSize = 13.sp, lineHeight = 18.sp, color = tint)
}

@Composable private fun Name(text: String) {
    Text(text, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
}

@Composable private fun Glyph(icon: Int, label: String? = null, tint: Color = colors.primary) {
    Icon(painterResource(icon), label, Modifier.size(24.dp), tint = tint)
}

@Composable private fun Avatar(name: String) {
    Box(Modifier.size(48.dp).background(DesignV1.tonal(dark), CircleShape), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), color = colors.onSurface, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable private fun Line(
    action: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit
) {
    Surface(Modifier.fillMaxWidth(), shape = DesignV1.shape, color = colors.surfaceContainer,
        contentColor = colors.onSurface, border = BorderStroke(1.dp, colors.outlineVariant)) {
        val touch = if (action == null) Modifier else Modifier.clickable(role = Role.Button, onClick = action)
        Row(touch.heightIn(min = 66.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            content()
            if (action != null) Icon(painterResource(R.drawable.v1_icon_chevron), null,
                Modifier.size(16.dp), tint = colors.onSurfaceVariant)
        }
    }
}

@Composable internal fun FamilyButton(label: String, enabled: Boolean, click: () -> Unit) {
    Button(onClick = click, enabled = enabled, shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable internal fun FamilyDirectory(
    overview: ParentOverview, limits: Boolean, now: Instant, fresh: Boolean,
    showProfile: (UUID) -> Unit, showLimit: (LinkedDevice) -> Unit, add: () -> Unit,
    canAdd: Boolean, invite: () -> Unit, quick: () -> Unit
) {
    val people = overview.children
    val devices = people.flatMap { it.devices } + overview.unassigned
    val profiles = if (people.size == 1) "1 perfil" else "${people.size} perfis"
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Glyph(R.drawable.v2_family)
        Name(if (!fresh) "Aguardando atualização" else if (limits) count(devices.size) +
            if (devices.size == 1) " vinculado" else " vinculados" else "$profiles · ${count(devices.size)}")
    }
    Column(verticalArrangement = Arrangement.spacedBy(DesignV1.list)) {
        if (!limits) people.forEach { person ->
            val profile = person.profile
            Line({ showProfile(profile.id) }) {
                Avatar(profile.name)
                Column(Modifier.weight(1f)) {
                    Name(profile.name)
                    Caption(count(person.devices.size))
                }
            }
        }
        (if (limits) devices else overview.unassigned).forEach { item ->
            val device = item.device
            val state = FamilyPresentation.card(device, now, fresh)
            val name = people.firstOrNull { it.profile.id == device.childId }?.profile?.name
            Line({ showLimit(device) }) {
                FamilyPercentRing(state.fraction, 54.dp, 5.dp)
                Column(Modifier.weight(1f)) {
                    Name(name ?: "Sem perfil")
                    Caption(device.label(name == null || devices.count { it.device.childId == device.childId } > 1))
                    val left = state.remainingSeconds
                    if (left == null) Caption(state.label)
                    else {
                        Caption(when {
                            left == 0 -> "Tempo esgotado"
                            device.report?.status == DeviceStatus.BLOCKED -> "Wi-Fi bloqueado"
                            else -> familyDuration((left + 59L) / 60) + " restantes"
                        }, if (left == 0 || device.report?.status == DeviceStatus.BLOCKED) colors.error else colors.onSurfaceVariant)
                        if (left > 0 && device.report?.status == DeviceStatus.BLOCKED)
                            Caption(familyDuration((left + 59L) / 60) + " restantes")
                        else if (state.tone != StateTone.POSITIVE && left > 0) Caption(state.label)
                    }
                }
                state.limitMinutes?.let { Caption(familyDuration(it.toLong()) + "/dia", colors.primary) }
            }
        }
    }
    if (limits && devices.isEmpty()) {
        FamilyButton("Vincular aparelho", true, invite)
        return
    }
    if (!limits) FamilyButton("+  Adicionar perfil", canAdd, add)
    if (devices.isNotEmpty())
        TextButton(onClick = quick, modifier = Modifier.fillMaxWidth()) { Text("Controles rápidos") }
}

@Composable internal fun FirstLinkStep(
    profiles: List<ChildProfile>, selected: ChildProfile?, fresh: Boolean, enabled: Boolean,
    choose: (UUID?) -> Unit, add: () -> Unit, generate: () -> Unit
) {
    when {
        !fresh -> {
            Caption("Atualize os dados para vincular um aparelho.")
            FamilyButton("Gerar QR Code", false, generate)
        }
        selected != null -> {
            Line {
                Avatar(selected.name)
                Column(Modifier.weight(1f)) {
                    Name(selected.name)
                    Caption("Perfil escolhido")
                }
            }
            Caption("Abra o WiFi Limit no Android do filho e escaneie o convite.")
            FamilyButton("Gerar QR Code", enabled, generate)
            TextButton(onClick = { choose(null) }, modifier = Modifier.fillMaxWidth()) {
                Text("Escolher outro perfil")
            }
        }
        profiles.isEmpty() -> {
            Caption("Crie o perfil do filho para vincular o aparelho.")
            FamilyButton("Adicionar perfil", enabled, add)
        }
        else -> {
            Name("Escolha o perfil")
            profiles.forEach { profile ->
                Line(if (enabled) ({ choose(profile.id) }) else null) {
                    Avatar(profile.name)
                    Column(Modifier.weight(1f)) { Name(profile.name) }
                }
            }
            if (profiles.size < 10)
                TextButton(onClick = add, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                    Text("Adicionar perfil")
                }
        }
    }
}

@Composable internal fun ProfilePage(
    person: ChildOverview, now: Instant, fresh: Boolean, edit: () -> Unit,
    showLimit: (LinkedDevice) -> Unit, invite: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Avatar(person.profile.name)
        Column(Modifier.weight(1f)) {
            Name(person.profile.name)
            Caption(count(person.devices.size))
        }
        IconButton(enabled = fresh, onClick = edit) { Glyph(R.drawable.v2_edit, "Editar perfil") }
    }
    person.devices.forEach {
        val state = FamilyPresentation.card(it.device, now, fresh)
        Line({ showLimit(it.device) }) {
            Glyph(R.drawable.v2_phone)
            Column(Modifier.weight(1f)) {
                Name(it.device.label(person.devices.size > 1))
                Caption(state.label)
            }
        }
    }
    FamilyButton("+  Vincular aparelho", fresh, invite)
}

@Composable private fun FamilyModal(title: String, close: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = close) {
        Surface(shape = RoundedCornerShape(22.dp), color = if (dark) Color(0xFF151E29) else Color.White,
            contentColor = colors.onSurface, modifier = Modifier.testTag("family_modal")) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(title, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
                body()
            }
        }
    }
}

@Composable internal fun ProfileNameDialog(
    existing: ChildProfile?, enabled: Boolean, close: () -> Unit, save: (String) -> Unit
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    FamilyModal(if (existing == null) "Adicionar perfil" else "Editar perfil", close) {
        OutlinedTextField(name, { name = it.take(48) }, Modifier.fillMaxWidth().testTag("profile_name"),
            label = { Text("Nome") }, singleLine = true, shape = RoundedCornerShape(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = close, modifier = Modifier.weight(1f)) { Text("Cancelar") }
            Box(Modifier.weight(1f)) {
                FamilyButton("Salvar", enabled && name.isNotBlank() && name.trim() != existing?.name) { save(name.trim()) }
            }
        }
    }
}

@Composable private fun ExtraDialog(name: String, room: Int, grant: (Int) -> Unit, close: () -> Unit) {
    FamilyModal("Tempo extra hoje", close) {
        Caption(name)
        var chosen by remember(room) { mutableIntStateOf(0) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(15,30,60).forEach { amount ->
                OutlinedButton(enabled = room >= amount, onClick = { chosen = amount },
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = if (chosen == amount) DesignV1.tonal(dark) else Color.Transparent),
                    contentPadding = PaddingValues(2.dp), modifier = Modifier.weight(1f)) { Text("$amount min") }
            }
        }
        Caption(if (room >= 15) "Até a meia-noite do aparelho. Pausa e horários continuam valendo."
            else "Indisponível. Confira o limite e a confirmação recente do aparelho.")
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = close, modifier = Modifier.weight(1f)) { Text("Fechar") }
            Box(Modifier.weight(1f)) { FamilyButton("Adicionar", chosen in 15..room) { close(); grant(chosen) } }
        }
    }
}

@Composable private fun WifiStatus(blocked: Boolean, title: String, caption: String) {
    Line {
        Box(Modifier.size(44.dp).background(if (blocked) colors.errorContainer else DesignV1.tonal(dark),
            RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            Glyph(if (blocked) R.drawable.v1_icon_wifi_lock else R.drawable.v1_icon_wifi,
                tint = if (blocked) colors.error else colors.primary)
        }
        Column(Modifier.weight(1f)) { Name(title); Caption(caption) }
    }
}

@Composable internal fun LimitPage(
    device: LinkedDevice, name: String, state: FamilyCardState, enabled: Boolean, distinguish: Boolean,
    pause: (Boolean) -> Unit, save: (Int) -> Unit, grant: (Int) -> Unit, schedule: () -> Unit, manage: () -> Unit
) {
    val policy = device.policy
    var minutes by remember(device.id, policy?.revision) { mutableIntStateOf(policy?.limitMinutes ?: 120) }
    val bonus = policy?.bonus?.takeIf { it.active(java.time.Instant.now()) }?.minutes ?: 0
    val room = if (enabled && device.bonusCapable && device.eligibleDay != null && policy != null &&
        minutes == policy.limitMinutes && device.report?.revision == policy.revision && state.remainingSeconds != null)
        1440 - minutes - bonus else 0
    var extra by remember(device.id, policy?.revision) { mutableStateOf(false) }
    val left = state.remainingSeconds
    val blocked = left != null && device.report?.status == DeviceStatus.BLOCKED
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Glyph(R.drawable.v2_phone)
        Column(Modifier.weight(1f)) { Name(name); Caption(device.label(distinguish)) }
        Box(Modifier.widthIn(max = 130.dp)) { Caption(state.label, if (blocked) colors.error else colors.onSurfaceVariant) }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        FamilyPercentRing(state.fraction, 94.dp, 8.dp)
        Column(Modifier.weight(1f)) {
            Text(left?.let { familyDuration((it + 59L) / 60) } ?: "—",
                fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 36.sp)
            Caption(if (left == null) "Tempo indisponível" else "restantes hoje")
            if (left != null) device.report?.let { Caption(familyDuration(it.usedSeconds / 60L) + " usados") }
        }
    }
    Name("Limite por dia")
    Line {
        IconButton(modifier = Modifier.background(DesignV1.tonal(dark), RoundedCornerShape(14.dp)), enabled = enabled && minutes > 1, onClick = { minutes = (minutes - 15).coerceAtLeast(1) }) {
            Glyph(R.drawable.v2_minus, "Diminuir limite")
        }
        Text(familyDuration(minutes.toLong()), Modifier.weight(1f), textAlign = TextAlign.Center,
            fontSize = 24.sp, fontWeight = FontWeight.Bold)
        IconButton(modifier = Modifier.background(DesignV1.tonal(dark), RoundedCornerShape(14.dp)), enabled = enabled && minutes < 1440, onClick = { minutes = (minutes + 15).coerceAtMost(1440) }) {
            Glyph(R.drawable.v2_plus, "Aumentar limite")
        }
    }
    Line({ extra = true }) {
        Glyph(R.drawable.v2_plus)
        Column(Modifier.weight(1f)) { Name("Tempo extra hoje"); Caption(when {
                bonus > 0 -> "+$bonus min · Só hoje"
                room >= 15 -> "15, 30 ou 60 min"
                else -> "Indisponível · Ver detalhes"
            }) }
    }
    Line {
        Glyph(if (blocked) R.drawable.v1_icon_wifi_lock else R.drawable.v1_icon_wifi,
            tint = if (blocked) colors.error else colors.primary)
        Column(Modifier.weight(1f)) {
            Name("Pausar Wi-Fi")
            if (minutes != (policy?.limitMinutes ?: 120)) Caption("Salve o limite antes de pausar.")
        }
        PureToggle(policy?.manualPause == true, pause,
            modifier = Modifier.semantics { contentDescription = "Pausar Wi-Fi de $name"; stateDescription = state.label },
            enabled = enabled && policy != null && minutes == policy.limitMinutes, palette = DesignV1.toggle(dark))
    }
    FamilyButton("Salvar limite", enabled && minutes != policy?.limitMinutes) { save(minutes) }
    TextButton(onClick = schedule, enabled = enabled && policy != null && minutes == policy.limitMinutes,
        modifier = Modifier.fillMaxWidth()) { Text("Agendamento") }
    if (policy == null || minutes != policy.limitMinutes) Caption("Salve o limite antes de agendar.")
    if (policy?.schedule?.enabled == true) Caption("Horário configurado · A pausa manual tem prioridade.")
    TextButton(onClick = manage, modifier = Modifier.fillMaxWidth()) { Text("Configurar aparelho") }
    if (extra) ExtraDialog(name, room, grant) { extra = false }
}

@Composable internal fun ChildTime(quota: DailyQuota, blocked: Boolean, status: String) {
    Column(Modifier.fillMaxWidth().testTag("child_time"), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Glyph(R.drawable.v2_phone)
            Name("Este aparelho")
        }
        Spacer(Modifier.height(20.dp))
        FamilyPercentRing(quota.remainingMs.toFloat() / quota.budgetMs, 192.dp, 12.dp, true)
        Text(familyDuration((quota.remainingMs + 59999L) / 60000L),
            fontSize = 34.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold)
        Caption("Limite diário: " + familyDuration(quota.limitMinutes.toLong()))
        Spacer(Modifier.height(12.dp))
        WifiStatus(blocked, status, if (blocked && quota.exhausted) "Limite diário atingido" else "Dados móveis livres.")
    }
}
