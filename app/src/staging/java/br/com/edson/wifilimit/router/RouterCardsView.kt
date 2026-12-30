package br.com.edson.wifilimit.router

import android.content.Context
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.edson.wifilimit.R
import br.com.edson.wifilimit.ui.components.PureToggle
import br.com.edson.wifilimit.ui.components.PureTogglePalette
import br.com.edson.wifilimit.ui.theme.LocalPureNeon
import br.com.edson.wifilimit.ui.theme.WiFiLimitTheme
import org.json.JSONArray
import org.json.JSONObject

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

    fun setToggleListener(value: OnToggle) { listener = value }
    fun clearRows() { rows = emptyList(); pendingRef = null }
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
        rows = converted
    }
    fun setInteractivity(fresh: Boolean, pending: String?, target: Boolean) {
        current = fresh
        pendingRef = pending
        desired = target
    }
    @Composable override fun Content() {
        WiFiLimitTheme(dark) {
            val colors = MaterialTheme.colorScheme
            val pure = LocalPureNeon.current
            val togglePalette = if (dark) PureTogglePalette(Color(0xFF283646), colors.outlineVariant, colors.onSurfaceVariant, colors.background)
                else PureTogglePalette(Color(0xFFD5DFEA), colors.outlineVariant, colors.onSurfaceVariant, Color.White)
            Column(Modifier.fillMaxWidth().background(colors.background).padding(vertical = 4.dp).testTag("router_cards_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (rows.isEmpty() && current) {
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(19.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
                        Text("Nenhuma regra cadastrada. Use Gerenciar bloqueios para adicionar um aparelho.",
                            Modifier.padding(18.dp), color = colors.onSurfaceVariant)
                    }
                }
                rows.forEachIndexed { index, row ->
                    key(row.ref.ifEmpty { "row-$index" }) {
                        val editing = pendingRef != null && pendingRef == row.ref
                        val known = current && row.state in listOf("ligado", "desligado")
                        val label = when {
                            editing -> "Confirmando alteração…"
                            !current -> "Último estado consultado"
                            row.kind == "sites" -> "Filtro de sites · somente leitura"
                            !row.editable -> "Somente leitura"
                            row.state == "desligado" -> "Desbloqueado"
                            row.state == "ligado" && row.period == "integral" -> "Bloqueado"
                            row.state == "ligado" && row.period == "agendado" -> "Agendado"
                            row.state == "ligado" -> "Bloqueio ativo"
                            else -> "Estado não confirmado"
                        }
                        val tint = when {
                            !known || editing || row.kind != "internet" -> colors.onSurfaceVariant
                            row.state == "ligado" && row.period == "integral" -> if (dark) colors.error else Color(0xFF973B49)
                            row.state == "ligado" -> if (dark) colors.onSurfaceVariant else Color(0xFF52657A)
                            else -> if (dark) pure.positive else Color(0xFF32654E)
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
                            iconUnlocked -> if (dark) Color(0xFF1A2E3D) else Color(0xFFDCEAF8)
                            else -> if (dark) colors.surfaceVariant else colors.secondaryContainer
                        }
                        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
                            border = BorderStroke(1.dp, colors.outlineVariant)) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(48.dp).testTag("router_wifi_icon_$index").clip(RoundedCornerShape(14.dp))
                                    .background(iconBackground), contentAlignment = Alignment.Center) {
                                    Icon(painterResource(if (iconLocked) R.drawable.ic_pure_wifi_blocked else R.drawable.ic_router_wifi), null,
                                        tint = iconTint, modifier = Modifier.size(30.dp)
                                            .testTag(if (iconLocked) "router_wifi_glyph_locked_$index" else "router_wifi_glyph_$index"))
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(row.name, color = colors.onSurface, fontSize = 16.sp, lineHeight = 22.sp,
                                        letterSpacing = 0.sp, fontWeight = FontWeight.Bold)
                                    Text(label, color = tint, fontSize = 13.sp, lineHeight = 18.sp,
                                        letterSpacing = 0.sp, fontWeight = FontWeight.Normal)
                                }
                                PureToggle(checked = if (editing) desired else row.state == "ligado",
                                    onCheckedChange = { next -> listener?.request(row.item, next) },
                                    modifier = Modifier.semantics {
                                        contentDescription = "Regra de bloqueio de ${row.name}"
                                    },
                                    enabled = current && pendingRef == null && row.editable, palette = togglePalette)
                            }
                        }
                    }
                }
                if (rows.isNotEmpty()) Text("O bloqueio segue os horários do roteador.",
                    modifier = Modifier.fillMaxWidth(), color = colors.onSurfaceVariant,
                    fontSize = 12.sp, lineHeight = 17.sp, letterSpacing = 0.sp, textAlign = TextAlign.Center)
            }
        }
    }
}
