package br.com.edson.wifilimit.ui.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private fun minutes(ms: Long): String {
    val m = (ms + 59_999) / 60_000
    return "${m / 60}h ${(m % 60).toString().padStart(2, '0')}min"
}

@Composable
fun DashboardScreen(state: DashboardUiState, toggleTheme: () -> Unit, onLimit: (Int) -> Unit, onReset: () -> Unit) {
    val q = state.quota
    var dialog by remember { mutableStateOf(false) }
    var proposed by remember { mutableFloatStateOf(q.limitMinutes.toFloat()) }
    val colors = MaterialTheme.colorScheme

    Scaffold(containerColor = colors.background) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=20.dp, vertical=20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("WiFi Limit", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                TextButton(onClick = toggleTheme, modifier=Modifier.heightIn(min=48.dp)) {
                    Text(if (state.dark) "Tema claro" else "Tema escuro")
                }
            }
            Text("Seu tempo, seu equilíbrio.", style=MaterialTheme.typography.bodyLarge, color=colors.onSurfaceVariant)
            Surface(shape=RoundedCornerShape(16.dp), color=colors.surfaceContainer, modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("DEMONSTRAÇÃO", color=colors.tertiary, fontWeight=FontWeight.Bold, fontSize=12.sp)
                    Text("Prévia visual. O controle de internet ainda não está ativo.", style=MaterialTheme.typography.bodyMedium)
                }
            }
            Text("Perfis da família", style=MaterialTheme.typography.headlineSmall, fontWeight=FontWeight.Bold)
            Card(shape=RoundedCornerShape(24.dp), colors=CardDefaults.cardColors(containerColor=colors.surfaceContainer), modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement=Arrangement.spacedBy(16.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.SpaceBetween) {
                        Column {
                            Text("Perfil de exemplo", fontWeight=FontWeight.SemiBold, fontSize=18.sp)
                            Text("Android • Qualquer Wi-Fi", color=colors.onSurfaceVariant, style=MaterialTheme.typography.bodyMedium)
                        }
                        Text("Prévia", color=colors.tertiary, fontWeight=FontWeight.Medium)
                    }
                    Box(Modifier.fillMaxWidth(), contentAlignment=Alignment.Center) {
                        val proportion=(q.remainingMs.toDouble()/q.budgetMs).toFloat().coerceIn(0f,1f)
                        Box(Modifier.size(174.dp).semantics { contentDescription="Tempo restante de exemplo: "+minutes(q.remainingMs) }, contentAlignment=Alignment.Center) {
                            Canvas(Modifier.fillMaxSize().padding(8.dp)) {
                                val width=10.dp.toPx()
                                drawArc(colors.surfaceVariant, -90f, 360f, false, style=Stroke(width=width,cap=StrokeCap.Round))
                                if(proportion>0f)drawArc(if(q.exhausted)colors.error else colors.tertiary, -90f, 360f*proportion, false, style=Stroke(width=width,cap=StrokeCap.Round))
                            }
                            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                                Text(minutes(q.remainingMs), fontSize=26.sp,fontWeight=FontWeight.Bold)
                                Text("restantes hoje", color=colors.onSurfaceVariant, style=MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    Text("Usado: "+minutes(q.usedMs)+" de "+minutes(q.budgetMs), color=colors.onSurfaceVariant, style=MaterialTheme.typography.bodyLarge)
                    Button(onClick={proposed=q.limitMinutes.toFloat().coerceIn(15f,360f);dialog=true}, modifier=Modifier.fillMaxWidth().heightIn(min=48.dp), shape=RoundedCornerShape(16.dp)) {
                        Text("Ajustar limite (prévia)")
                    }
                    OutlinedButton(onClick=onReset, modifier=Modifier.fillMaxWidth().heightIn(min=48.dp), shape=RoundedCornerShape(16.dp)) { Text("Restaurar exemplo") }
                }
            }
            Text("O tempo real será contado apenas com a tela desbloqueada em uma rede Wi-Fi. Dados móveis ficam fora da cota.", color=colors.onSurfaceVariant, style=MaterialTheme.typography.bodyMedium)
        }
    }
    if(dialog) {
        AlertDialog(onDismissRequest={dialog=false}, title={Text("Limite diário de exemplo")},
            text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(minutes(proposed.roundToInt().toLong()*60_000))
                Slider(value=proposed, onValueChange={proposed=it}, valueRange=15f..360f, steps=22)
                Text("Este ajuste não bloqueia a internet na prévia.", style=MaterialTheme.typography.bodySmall)
            }},
            confirmButton={TextButton(onClick={onLimit(proposed.roundToInt());dialog=false}){Text("Salvar prévia")}},
            dismissButton={TextButton(onClick={dialog=false}){Text("Cancelar")}})
    }
}
