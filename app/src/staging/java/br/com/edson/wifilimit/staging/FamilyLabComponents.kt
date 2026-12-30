package br.com.edson.wifilimit.staging

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.edson.wifilimit.domain.DailyQuota
import kotlin.math.roundToInt
import br.com.edson.wifilimit.R
import br.com.edson.wifilimit.family.*
import br.com.edson.wifilimit.ui.components.PureToggle
import br.com.edson.wifilimit.ui.components.PureActionButton
import br.com.edson.wifilimit.ui.theme.LocalPureNeon

@Composable internal fun LabHeader(
    dark: Boolean, toggle: () -> Unit,
    actionLabel: String? = null, actionEnabled: Boolean = true, action: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(painterResource(R.drawable.ic_wifilimit), null, Modifier.size(46.dp))
        Text("WiFi Limit", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (actionLabel == null || action == null) {
            FilledTonalIconButton(onClick = toggle) {
                Icon(painterResource(if (dark) R.drawable.ic_theme_sun else R.drawable.ic_theme_moon),
                    if (dark) "Ativar tema claro" else "Ativar tema escuro")
            }
        } else {
            TextButton(onClick = action, enabled = actionEnabled,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.secondary)) {
                Text(actionLabel, style = MaterialTheme.typography.bodyLarge)
            }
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

/** Surface action shared by family screens. Kept as a real button so the
 * minimum touch area, disabled semantics and the themed interaction survive. */
@Composable internal fun FamilySurfaceAction(
    label: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    OutlinedButton(onClick = onClick, enabled = enabled,
        modifier = modifier.heightIn(min = 53.dp), shape = RoundedCornerShape(15.dp),
        border = BorderStroke(1.dp, colors.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.surfaceContainer, contentColor = colors.secondary),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

internal fun familyDuration(minutes: Long): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0L -> "${minutes / 60}h"
    else -> "${minutes / 60}h ${minutes % 60}min"
}

/** Percent is computed only from a verified quota. Unknown is a dash, never
 * an optimistic 100%. The arc and number represent the same fraction. */
@Composable internal fun FamilyPercentRing(
    fraction: Float?, size: Dp = 50.dp, stroke: Dp = 6.dp, large: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val bounded = fraction?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
    val label = bounded?.let { "${(it * 100).roundToInt()}%" } ?: "—"
    // Increase room for large accessibility text rather than cropping the ring.
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 2f)
    val ringSize = if (large) size else size * fontScale
    val textSize = if (large) 30.sp else 13.sp
    Box(Modifier.size(ringSize).testTag("family_percent_ring").semantics {
        contentDescription = if (bounded == null) "Tempo indisponível" else "$label do tempo restante"
    }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val thickness = stroke.toPx()
            val outline = Stroke(thickness)
            val inset = thickness / 2f
            val diameter = this.size.minDimension - thickness
            val offset = Offset((this.size.width - this.size.minDimension) / 2f + inset,
                (this.size.height - this.size.minDimension) / 2f + inset)
            val arcSize = Size(diameter, diameter)
            drawArc(colors.surfaceVariant, -90f, 360f, false, offset, arcSize, style = outline)
            if (bounded != null && bounded > 0f)
                drawArc(colors.secondary, -90f, 360f * bounded, false, offset, arcSize, style = outline)
        }
        Text(label, fontSize = textSize, fontWeight = FontWeight.Bold)
    }
}

@Composable internal fun FamilySectionCard(content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
        border = BorderStroke(1.dp, colors.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable internal fun FamilyQuotaCard(quota: DailyQuota) {
    val colors = MaterialTheme.colorScheme
    val remaining = quota.remainingMs
    FamilySectionCard {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val ringSize = (maxWidth - 8.dp).coerceIn(68.dp, 180.dp)
                FamilyPercentRing((remaining.toDouble() / quota.budgetMs.toDouble()).toFloat(),
                    size = ringSize, stroke = 18.dp, large = true)
            }
            Text(familyDuration((remaining + 59_999L) / 60_000L) + " restantes",
                fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.headlineSmall)
            Text("${familyDuration(quota.usedMs / 60_000L)} usados de ${familyDuration(quota.budgetMs / 60_000L)}",
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}

/** Compact approved row. Keep a visible explanation for pending/unknown,
 * inactive, or independently blocked states; routine pause/free is conveyed
 * by the switch column instead of duplicated badges. */
@Composable internal fun FamilyDeviceCard(
    name: String, suffix: String?, state: FamilyCardState, desiredPause: Boolean,
    enabled: Boolean, onPause: (Boolean) -> Unit, onDetails: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val remaining = state.remainingSeconds
    val limit = state.limitMinutes
    val ratio = if (remaining != null && limit != null && limit > 0)
        (remaining.toFloat() / (limit * 60)).coerceIn(0f, 1f) else null
    val displayName = suffix?.let { "$name · $it" } ?: name
    val knownLabel = remaining?.let { familyDuration((it.toLong() + 59) / 60) + " restantes" }
    val timeLabel = knownLabel ?: when (state.label) {
        "Sem conexão recente" -> "Tempo indisponível"
        else -> state.label
    }
    val routine = state.label == "Wi-Fi livre" && !desiredPause ||
        state.label == "Wi-Fi bloqueado" && desiredPause
    Card(Modifier.fillMaxWidth().testTag("family_device_card"), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
        border = BorderStroke(1.dp, colors.outlineVariant)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Only the details region is clickable: the pause switch is its own
            // 48dp action target and never opens the configuration dialog.
            Row(Modifier.weight(1f).heightIn(min = 56.dp)
                .clickable(enabled = enabled, onClickLabel = "Configurar $displayName", onClick = onDetails)
                .semantics { contentDescription = "Configurar $displayName"; stateDescription = state.label },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FamilyPercentRing(ratio)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                    Text(timeLabel, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    if (knownLabel != null && !routine)
                        Text(state.label, color = if (state.tone == StateTone.NEGATIVE) colors.error else colors.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium)
                }
            }
            PureToggle(desiredPause, onPause, enabled = enabled,
                modifier = Modifier.testTag("family_pause_toggle").semantics {
                    contentDescription = "Pausar Wi-Fi de $displayName"
                    stateDescription = state.label
                })
        }
    }
}

@Composable internal fun FamilyUnlinkedCard(name: String) {
    val colors = MaterialTheme.colorScheme
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
        border = BorderStroke(1.dp, colors.outlineVariant)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FamilyPercentRing(null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                Text("Nenhum aparelho associado", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            // Reserve the same switch column without suggesting a possible action.
            Spacer(Modifier.width(56.dp))
        }
    }
}
