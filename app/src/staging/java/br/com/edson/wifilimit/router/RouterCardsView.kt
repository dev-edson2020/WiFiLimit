package br.com.edson.wifilimit.router

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import br.com.edson.wifilimit.staging.SchedulePage
import br.com.edson.wifilimit.staging.V1Header
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.edson.wifilimit.R
import br.com.edson.wifilimit.BuildConfig
import br.com.edson.wifilimit.ui.components.PureToggle
import br.com.edson.wifilimit.staging.DesignV1
import br.com.edson.wifilimit.ui.theme.LocalPureNeon
import br.com.edson.wifilimit.ui.theme.WiFiLimitTheme
import org.json.JSONArray
import org.json.JSONObject

private data class Client(val name: String, val network: String, val ip: String, val rule: Int, val pick: String) {
    val connection get() = if (ip.isBlank()) network else "$network · $ip"
}

private data class RuleCard(
    val item: JSONObject, val name: String, val kind: String, val state: String,
    val ref: String, val editable: Boolean, val period: String,
)

/** Compose bridge: the same controlled PureToggle and palette as family mode.
 * The WebView/transaction controller is the only source of confirmed state. */
class RouterCardsView(context: Context, private val dark: Boolean) : AbstractComposeView(context) {
    fun interface OnToggle { fun request(rule: JSONObject, desired: Boolean): Boolean }
    private var rows by mutableStateOf(emptyList<RuleCard>())
    private var current by mutableStateOf(false)
    private var pendingRef by mutableStateOf<String?>(null)
    private var desired by mutableStateOf(false)
    private var listener: OnToggle? = null
    // Installed only by an offline staging fixture. A router row cannot opt in.
    internal var wlanReview by mutableStateOf<WlanReview?>(null)

    fun interface OnCreate { fun request(ref: String, name: String, mask: Int, start: Int, end: Int) }
    private var creator: OnCreate? = null
    fun setCreateListener(action: OnCreate) { creator = action }
    fun interface OnEdit { fun request(ref: String, mask: Int, start: Int, end: Int) }
    private var editor: OnEdit? = null
    fun setEditListener(action: OnEdit) { editor = action }
    private var scanListener: Runnable? = null
    private var clients by mutableStateOf<List<Client>?>(null)
    private var expired by mutableStateOf(false)
    private val expireClients = Runnable { expireClientSnapshot() }
    fun expireClientSnapshot() {
        if (hasClients()) {
            clients = null
            expired = true
        }
    }
    private var incomplete by mutableStateOf(false)
    private var clockWarning by mutableStateOf("")
    fun noteRouterClock(value: String) { clockWarning = value }
    private var controllerMissing by mutableStateOf(false)
    fun noteControllerMissing(value: Boolean) { controllerMissing = value }
    private var readOnlyRouter by mutableStateOf(false)
    private var aclListener: Runnable? = null
    private var aclReport by mutableStateOf("")
    private var setupAdvice by mutableStateOf("")
    private var familyFallback: Runnable? = null
    private var filterOff by mutableStateOf(false)
    fun setFamilyFallback(action: Runnable) { familyFallback = action }
    fun setTpSetup(reason: String, linked: Int, candidates: Int, controller: Boolean, wifiOff: Boolean = false) {
        filterOff = wifiOff
        val issue = when (reason) {
            "policy" -> "A política padrão pode bloquear a rede inteira."
            "saved-rules" -> "Ativar o controle afetaria regras já salvas."
            "association" -> "Não foi possível confirmar os aparelhos conectados."
            "controller" -> "Não foi possível identificar este celular com segurança."
            "target" -> "Falta outro aparelho Wi-Fi identificado."
            "pagination" -> "Não foi possível confirmar todas as páginas."
            "ownership" -> "Há regras sem vínculo confirmado."
            "independent-control" -> "Falta validar a recuperação por outro aparelho."
            else -> "Consulta incompleta."
        }
        val summary = if (controller) "Vínculos Wi-Fi: $linked · Regras candidatas: $candidates" else ""
        setupAdvice = listOf(issue, summary, "Use o modo Família para limitar o Wi-Fi.").filter { it.isNotEmpty() }.joinToString("\n")
    }
    fun setAclListener(action: Runnable) { aclListener = action }
    @JvmOverloads
    fun setAclReport(state: String, matches: Int, visibleRules: Int = -1) {
        aclReport = when (state) {
            "off" -> if (visibleRules >= 0) "Controle desativado · $visibleRules regras visíveis" else "Controle global desativado. Nenhuma alteração feita."
            "deny" -> "Política padrão incompatível."
            "allow" -> "Regras visíveis associadas ao DHCP: $matches. Tráfego não verificado."
            "unknown" -> "Consulta incompleta. Nenhuma alteração feita."
            else -> ""
        }
    }
    fun configureReadOnlyRouter(enabled: Boolean) { readOnlyRouter = enabled }
    fun setScanListener(action: Runnable) { scanListener = action }
    fun hasClients() = !clients.isNullOrEmpty()
    fun setClients(data: JSONArray?, partial: Boolean = false) {
        controllerMissing = false
        aclReport = ""
        setupAdvice = ""
        filterOff = false
        removeCallbacks(expireClients)
        expired = false
        clients = data?.let { array ->
            List(array.length()) { index ->
                val row = array.getJSONObject(index)
                Client(Session.displayName(row.getString("nome")).ifBlank { "Aparelho" },
                    row.getString("rede"), row.optString("ip"), if (partial) -2 else row.optInt("regra", -2), if (partial) "" else row.optString("pick"))
            }
        }
        incomplete = partial || clients.isNullOrEmpty()
        // Read-only lists retain the short lifetime. The ZTE draft's opaque
        // selection is now valid for 3 min and is revalidated before writing.
        if (hasClients()) postDelayed(expireClients, if (!readOnlyRouter && clients?.any { it.pick.isNotBlank() } == true) 180_000L else 60_000L)
    }
    fun setToggleListener(value: OnToggle) { listener = value }
    fun clearRows() { setClients(null); incomplete = false; clockWarning = ""; rows = emptyList(); pendingRef = null }
    fun setRows(value: JSONArray) {
        val converted = (0 until value.length()).map { i ->
            val item = JSONObject(value.getJSONObject(i).toString())
            val raw = item.getString("nome")
            val name = Session.displayName(raw)
            val kind = item.getString("tipo")
            val state = item.getString("estado")
            val ref = item.optString("ref")
            RuleCard(item, name, kind, state, ref,
                kind == "internet" && ref.isNotEmpty() && !item.optBoolean("duplicada") &&
                    state in listOf("ligado", "desligado") && raw == name, item.optString("periodo", "incerto"))
        }
        clients = null
        incomplete = false
        controllerMissing = false
        clockWarning = ""
        expired = false
        rows = converted
    }
    fun setInteractivity(fresh: Boolean, pending: String?, target: Boolean) {
        if (!fresh) clients = null
        current = fresh
        pendingRef = pending
        desired = target
    }
    @Composable override fun Content() {
        WiFiLimitTheme(dark) {
            val colors = MaterialTheme.colorScheme
            val pure = LocalPureNeon.current
            val togglePalette = DesignV1.toggle(dark)
            var draft by remember(rows, current, pendingRef, clients) { mutableStateOf<RuleCard?>(null) }
            var newClient by remember { mutableStateOf<Client?>(null) }
            // The list can expire while a form is open. Keep the draft
            // visible, but do not let an expired selection submit. A genuine
            // refresh/disconnect or pending write clears the draft.
            LaunchedEffect(current, pendingRef) {
                if (!current || pendingRef != null) newClient = null
            }
            val create = newClient
            if (create != null || draft != null) {
                val title = create?.name ?: draft?.name.orEmpty()
                Dialog(onDismissRequest = { draft = null; newClient = null }, properties = DialogProperties(
                    usePlatformDefaultWidth = false, securePolicy =
                        if (BuildConfig.QA_SCREEN_CAPTURE) SecureFlagPolicy.Inherit else SecureFlagPolicy.SecureOn)) {
                    Surface(Modifier.fillMaxSize(), color = colors.background) {
                        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                            .padding(16.dp).testTag("schedule_page"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            V1Header(if (create == null) "Agendamento" else "Adicionar aparelho", dark)
                            if (create == null) {
                                val selected = draft
                                val editableSchedule = selected != null && selected.state == "desligado" &&
                                    selected.item.optBoolean("scheduleEditable") && editor != null
                                SchedulePage(title, onDismissRouter = { draft = null },
                                    routerEdit = editableSchedule,
                                    clientDraftAvailable = current && pendingRef == null && selected != null && rows.any { it.ref == selected.ref },
                                    routerClockWarning = clockWarning,
                                    onRefreshExpiredDraft = { draft = null; scanListener?.run() },
                                    onEdit = if (editableSchedule && selected != null) { plan ->
                                        if (current && pendingRef == null && rows.any { it.ref == selected.ref && it.state == "desligado" }) {
                                            draft = null
                                            editor?.request(selected.ref, plan.daysMask, plan.startMinute, plan.endMinute)
                                        }
                                    } else null)
                            } else SchedulePage(title, clientDraft = true, existingNames = rows.map { it.name },
                                clientDraftAvailable = current && clients?.contains(create) == true && pendingRef == null,
                                routerClockWarning = clockWarning,
                                onRefreshExpiredDraft = { newClient = null; scanListener?.run() },
                                onCreate = { name, plan ->
                                    if (current && clients?.contains(create) == true && pendingRef == null) {
                                        newClient = null
                                        creator?.request(create.pick, name, plan.daysMask, plan.startMinute, plan.endMinute)
                                    }
                                })
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().background(colors.background).padding(vertical = 4.dp).testTag("router_cards_list"),
                verticalArrangement = Arrangement.spacedBy(DesignV1.list)) {
                wlanReview?.Feedback()
                @Composable fun Rule(index: Int, client: Client? = null) {
                    val row = rows[index]
                    val name = client?.name ?: row.name
                    key(row.ref.ifEmpty { "row-$index" }) {
                        val editing = pendingRef != null && pendingRef == row.ref
                        val known = current && row.state in listOf("ligado", "desligado")
                        val label = when {
                            editing -> "Confirmando alteração…"
                            !current -> "Último estado consultado"
                            row.kind == "sites" -> "Filtro de sites · somente leitura"
                            !row.editable -> "Somente leitura"
                            wlanReview != null -> if (row.state == "ligado") "Filtro ativo" else "Filtro inativo"
                            row.state == "desligado" -> "Desbloqueado"
                            row.state == "ligado" && row.period == "integral" -> "Bloqueado"
                            row.state == "ligado" && row.period == "agendado" -> "Agendado"
                            row.state == "ligado" -> "Horário não confirmado"
                            else -> "Estado não confirmado"
                        }
                        val tint = when {
                            !known || editing || row.kind != "internet" -> colors.onSurfaceVariant
                            row.state == "ligado" && row.period == "integral" -> if (dark) colors.error else Color(0xFF973B49)
                            row.state == "ligado" -> if (dark) colors.onSurfaceVariant else Color(0xFF52657A)
                            else -> colors.primary
                        }
                        val iconConfirmed = known && !editing && row.kind == "internet" && row.editable
                        // Icon colors communicate only router-confirmed rule states.
                        // Scheduled, stale, pending and read-only rules must look neutral.
                        val iconLocked = iconConfirmed && row.state == "ligado" && row.period == "integral"
                        val iconUnlocked = iconConfirmed && row.state == "desligado"
                        val iconTint = when {
                            iconLocked -> if (dark) colors.error else Color(0xFF973B49)
                            iconUnlocked -> colors.primary
                            else -> if (dark) colors.onSurfaceVariant else Color(0xFF52657A)
                        }
                        val iconBackground = when {
                            iconLocked -> pure.negativeContainer
                            iconUnlocked -> DesignV1.tonal(dark)
                            else -> if (dark) colors.surfaceVariant else colors.secondaryContainer
                        }
                        Card(Modifier.fillMaxWidth(), shape = DesignV1.shape,
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
                            border = BorderStroke(1.dp, colors.outlineVariant)) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(48.dp).testTag("router_wifi_icon_$index").clip(RoundedCornerShape(14.dp))
                                    .background(iconBackground), contentAlignment = Alignment.Center) {
                                    Icon(painterResource(if (iconLocked) R.drawable.v1_icon_wifi_lock else R.drawable.v1_icon_wifi), null,
                                        tint = iconTint, modifier = Modifier.size(30.dp)
                                            .testTag(if (iconLocked) "router_wifi_glyph_locked_$index" else "router_wifi_glyph_$index"))
                                }
                                val openSchedule = if (wlanReview == null && current && pendingRef == null && row.editable)
                                    Modifier.clickable(onClickLabel = "Abrir agendamento") { draft = row.copy(name = name) }
                                else Modifier
                                Column(Modifier.weight(1f).then(openSchedule).heightIn(min = 48.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                                    Text(name, color = colors.onSurface, fontSize = 16.sp, lineHeight = 22.sp,
                                        letterSpacing = 0.sp, fontWeight = FontWeight.Bold)
                                    if (client != null) Text(client.connection, color = colors.onSurfaceVariant, fontSize = 13.sp, lineHeight = 17.sp)
                                    Text(label, color = tint, fontSize = 13.sp, lineHeight = 18.sp,
                                        letterSpacing = 0.sp, fontWeight = FontWeight.Normal)
                                }
                                PureToggle(checked = if (editing) desired else row.state == "ligado",
                                    onCheckedChange = { next -> listener?.request(row.item, next) },
                                    modifier = Modifier.semantics {
                                        contentDescription = "Regra de bloqueio de $name"
                                    },
                                    enabled = current && pendingRef == null && row.editable, palette = togglePalette)
                            }
                        }
                    }
                }
                val paired = clients.orEmpty().filter { it.rule in rows.indices }
                    .groupBy { it.rule }.filterValues { it.size == 1 }.keys
                if (current && pendingRef == null && scanListener != null) {
                    OutlinedButton(onClick = { scanListener?.run() }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (hasClients()) "Atualizar aparelhos" else "Consultar aparelhos")
                    }
                    if (expired) Text("Consulta expirada. Consulte os aparelhos novamente.", color = colors.onSurfaceVariant)
                    if (readOnlyRouter) {
                        Text(if (!expired && filterOff) "Filtro Wi-Fi desativado. Bloqueio indisponível neste roteador."
                            else "Bloqueio indisponível neste roteador.", color = colors.onSurfaceVariant)
                        familyFallback?.let { open ->
                            TextButton(onClick = { open.run() }) { Text("Abrir Família") }
                        }
                        if (!expired && aclReport.isNotEmpty()) Text(aclReport)
                        if (!expired && setupAdvice.isNotEmpty()) {
                            var explain by remember(setupAdvice) { mutableStateOf(false) }
                            TextButton(onClick = { explain = true }) { Text("Ver detalhes") }
                            if (explain) AlertDialog(onDismissRequest = { explain = false },
                                title = { Text("Bloqueio indisponível") },
                                text = { Text(setupAdvice) },
                                confirmButton = { TextButton(onClick = { explain = false; aclListener?.run() }) { Text("Verificar novamente") } },
                                dismissButton = { TextButton(onClick = { explain = false }) { Text("Fechar") } })
                        }
                        if (aclListener != null) {
                            var review by remember { mutableStateOf(false) }
                            TextButton(onClick = { review = true }) { Text("Verificar controle de acesso") }
                            if (review) AlertDialog(onDismissRequest = { review = false },
                                title = { Text("Consultar controle de acesso?") },
                                text = { Text("O app vai consultar hosts e regras sem alterar o roteador. O bloqueio ainda não está disponível.") },
                                confirmButton = { TextButton(onClick = { review = false; aclListener?.run() }) { Text("Consultar") } },
                                dismissButton = { TextButton(onClick = { review = false }) { Text("Cancelar") } })
                        }
                    }
                    else if (incomplete) Text(if (controllerMissing) "Este celular não foi confirmado na lista do roteador. Atualize para associar as regras." else if (hasClients()) "Consulta parcial. Atualize para associar as regras." else "Lista indisponível. Atualize os aparelhos.", color = colors.onSurfaceVariant)
                    clients?.let { list ->
                        Text(if (readOnlyRouter) "Dispositivos encontrados" else "Aparelhos na última consulta", color = colors.onSurface, fontWeight = FontWeight.Bold)
                        list.forEach { client ->
                            if (client.rule in paired) {
                                Rule(client.rule, client)
                                return@forEach
                            }
                            Card(Modifier.fillMaxWidth(), shape = DesignV1.shape,
                                border = BorderStroke(1.dp, colors.outlineVariant),
                                colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
                                Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    val available = client.rule == -1
                                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                                        .background(if (available) DesignV1.tonal(dark) else colors.surfaceVariant),
                                        contentAlignment = Alignment.Center) {
                                        Icon(painterResource(R.drawable.v1_icon_wifi), null, Modifier.size(30.dp),
                                            tint = if (available) colors.primary else colors.onSurfaceVariant)
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(client.name, color = colors.onSurface, fontWeight = FontWeight.Bold)
                                        Text(client.connection, color = colors.onSurfaceVariant, fontSize = 13.sp)
                                        Text(when (client.rule) {
                                            -1 -> "Sem regra configurada"
                                            else -> if (readOnlyRouter) "Bloqueio não validado" else "Identificação ambígua"
                                        }, fontSize = 13.sp, color = colors.onSurfaceVariant)
                                    }
                                    if (client.rule == -1) TextButton({ newClient = client }, enabled = client.pick.isNotBlank() && creator != null) { Text("Adicionar") }
                                }
                            }
                        }
                    }
                }
                if (rows.isEmpty() && current && !hasClients()) {
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(19.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
                        Text(if (readOnlyRouter) "Nenhum dispositivo encontrado nesta consulta." else "Nenhuma regra cadastrada.",
                            Modifier.padding(18.dp), color = colors.onSurfaceVariant)
                    }
                }
                val remaining = rows.indices.filterNot { it in paired }
                if (current && remaining.isNotEmpty() && scanListener != null) {
                    Text(if (hasClients() && !incomplete) "Regras sem aparelho conectado" else "Regras cadastradas",
                        color = colors.onSurfaceVariant, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                }
                remaining.forEach { Rule(it) }
            }
        }
    }
}
