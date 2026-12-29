package br.com.edson.wifilimit.staging

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.edson.wifilimit.R
import br.com.edson.wifilimit.family.*
import br.com.edson.wifilimit.ui.components.PureToggle
import br.com.edson.wifilimit.ui.components.PureActionButton
import br.com.edson.wifilimit.ui.theme.LocalPureNeon

@Composable internal fun LabHeader(dark: Boolean, toggle: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(painterResource(R.drawable.ic_wifilimit), null, Modifier.size(46.dp))
        Text("WiFi Limit", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        FilledTonalIconButton(onClick = toggle) {
            Icon(painterResource(if (dark) R.drawable.ic_theme_sun else R.drawable.ic_theme_moon),
                if (dark) "Ativar tema claro" else "Ativar tema escuro")
        }
    }
}

@Composable internal fun LabModeCard(icon: Int, title: String, detail: String, action: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(19.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center) {
                    Icon(painterResource(icon), null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.secondary)
                }
                Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
            }
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PureActionButton(action, R.drawable.ic_pure_chevron, trailingIcon=true, onClick=onClick)
        }
    }
}

@Composable internal fun LabStatePill(label: String, tone: StateTone) {
    val colors = MaterialTheme.colorScheme
    val pure = LocalPureNeon.current
    val tint = when (tone) {
        StateTone.POSITIVE -> pure.positive
        StateTone.NEGATIVE -> colors.error
        StateTone.NEUTRAL -> colors.onSurfaceVariant
    }
    val surface = when (tone) {
        StateTone.POSITIVE -> pure.positiveContainer
        StateTone.NEGATIVE -> pure.negativeContainer
        StateTone.NEUTRAL -> colors.surfaceVariant
    }
    Surface(shape = RoundedCornerShape(20.dp), color = surface) {
        Text(label, Modifier.padding(horizontal = 12.dp, vertical = 7.dp), color = tint,
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable internal fun FamilyDeviceCard(
    name: String, suffix: String, state: FamilyCardState, desiredPause: Boolean,
    enabled: Boolean, onPause: (Boolean) -> Unit, onDetails: () -> Unit,
) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(19.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_pure_cell), null, tint = MaterialTheme.colorScheme.secondary)
                }
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Android · $suffix", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick = onDetails, enabled = enabled) {
                    Icon(painterResource(R.drawable.ic_nav_settings), "Configurar $name")
                }
            }
            LabStatePill(state.label, state.tone)
            val remaining = state.remainingSeconds
            val limit = state.limitMinutes
            if (remaining != null && limit != null) {
                LinearProgressIndicator(progress = { (remaining.toFloat() / (limit * 60)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(8.dp)),
                    color = LocalPureNeon.current.ringEnd)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(remaining?.let { FamilyPresentation.remainingLabel(it) + " restantes" } ?: "Tempo não confirmado",
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(limit?.let { "Limite: " + FamilyPresentation.remainingLabel(it * 60) } ?: "Sem limite configurado",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PureToggle(desiredPause, onPause, enabled = enabled)
                    Text("Pausar Wi-Fi", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
