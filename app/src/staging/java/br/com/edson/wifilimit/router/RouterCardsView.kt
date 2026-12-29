package br.com.edson.wifilimit.router

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.edson.wifilimit.R
import br.com.edson.wifilimit.ui.components.PureToggle
import br.com.edson.wifilimit.ui.theme.LocalPureNeon
import br.com.edson.wifilimit.ui.theme.WiFiLimitTheme
import org.json.JSONArray
import org.json.JSONObject

private data class RuleCard(
    val item: JSONObject, val name: String, val kind: String, val state: String,
    val ref: String, val editable: Boolean,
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
                    state in listOf("ligado", "desligado") && raw == name)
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
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (rows.isEmpty() && current) {
                    Card(Modifier.fillMaxWidth()) {
                        Text("Nenhuma regra cadastrada. Use Gerenciar regras para adicionar um aparelho.",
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
                            row.state == "ligado" -> "Regra de bloqueio ligada"
                            row.state == "desligado" -> "Regra de bloqueio desligada"
                            else -> "Estado não confirmado"
                        }
                        val tint = when {
                            !known || editing || row.kind != "internet" -> colors.onSurfaceVariant
                            row.state == "ligado" -> colors.error
                            else -> pure.positive
                        }
                        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                            Row(Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                                    .background(colors.primaryContainer), contentAlignment = Alignment.Center) {
                                    Icon(painterResource(R.drawable.ic_pure_cell), null,
                                        tint = colors.secondary, modifier = Modifier.size(27.dp))
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(row.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(label, color = tint, style = MaterialTheme.typography.labelMedium)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    PureToggle(checked = if (editing) desired else row.state == "ligado",
                                        onCheckedChange = { next -> listener?.request(row.item, next) },
                                        enabled = current && pendingRef == null && row.editable)
                                    Text("Bloqueio", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
                if (rows.isNotEmpty()) Text("As regras seguem os horários configurados no roteador.",
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
