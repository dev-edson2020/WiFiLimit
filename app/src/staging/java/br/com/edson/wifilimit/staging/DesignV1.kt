package br.com.edson.wifilimit.staging

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.edson.wifilimit.R
import br.com.edson.wifilimit.ui.components.PureToggle
import br.com.edson.wifilimit.ui.components.PureTogglePalette
import br.com.edson.wifilimit.ui.theme.LocalPureNeon

internal object DesignV1 {
    val shape = RoundedCornerShape(18.dp)
    val grid = 12.dp
    val list = 10.dp
    val petrol = Color(0xFF102B36)
    val gold = Color(0xFFF5C66C)
    fun tonal(dark: Boolean) = if (dark) Color(0xFF1A2E3D) else Color(0xFFDCEAF8)

    @Composable fun toggle(dark: Boolean): PureTogglePalette {
        val c = MaterialTheme.colorScheme
        return PureTogglePalette(if (dark) Color(0xFF283646) else Color(0xFFD5DFEA),
            c.outlineVariant, c.onSurfaceVariant, if (dark) c.background else Color.White)
    }
}

@Composable
internal fun V1Header(title: String, dark: Boolean, theme: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.v1_logo), null, Modifier.size(40.dp))
        Text(buildAnnotatedString {
            if (title == SupportPage.PRO.title) {
                append("WiFi Limit ")
                withStyle(SpanStyle(color = if (dark) DesignV1.gold else Color(0xFFA56B16))) { append("PRO") }
            } else append(title)
        }, Modifier.weight(1f).padding(start = 8.dp), fontSize = 23.sp,
            lineHeight = 30.sp, fontWeight = FontWeight.Bold)
        if (theme != null) IconButton(onClick = theme) {
            Icon(painterResource(if (dark) R.drawable.v1_icon_sun else R.drawable.v1_icon_moon),
                if (dark) "Ativar tema claro" else "Ativar tema escuro", Modifier.size(24.dp))
        }
    }
}

@Composable
private fun Tile(title: String, caption: String, art: Int, modifier: Modifier,
                 wide: Boolean = false, action: (() -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    val dark = LocalPureNeon.current.dark
    val interactive = if (action != null) Modifier.clickable(role = Role.Button, onClick = action)
        else Modifier.semantics(mergeDescendants = true) { disabled() }
    Surface(modifier, shape = DesignV1.shape, color = c.surfaceContainer, contentColor = c.onSurface,
        border = BorderStroke(1.dp, c.outlineVariant)) {
        Box(Modifier.fillMaxWidth().then(interactive).heightIn(min = 146.dp).padding(12.dp),
            contentAlignment = Alignment.Center) {
            if (action != null) Icon(painterResource(R.drawable.v1_icon_chevron), null,
                Modifier.align(Alignment.TopEnd).size(16.dp), tint = c.onSurfaceVariant)
            val tone = when (art) {
                R.drawable.v1_home_router -> if (dark) Color(0xFF142C43) else Color(0xFFDCE9F9)
                R.drawable.v1_home_clock -> if (dark) Color(0xFF15353D) else Color(0xFFDCF2F6)
                else -> if (dark) c.surfaceVariant else c.secondaryContainer
            }
            val illustration: @Composable () -> Unit = {
                Box(Modifier.size(if (wide) 88.dp else 72.dp).background(tone, DesignV1.shape),
                    contentAlignment = Alignment.Center) {
                    Image(painterResource(art), null, Modifier.fillMaxSize())
                }
            }
            val copy: @Composable () -> Unit = {
                Text(title, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold,
                    textAlign = if (wide) TextAlign.Start else TextAlign.Center)
                Text(caption, color = c.onSurfaceVariant, fontSize = 12.sp, lineHeight = 16.sp,
                    textAlign = if (wide) TextAlign.Start else TextAlign.Center)
            }
            if (wide) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                illustration()
                Column(Modifier.weight(1f)) { copy() }
            } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                illustration()
                Spacer(Modifier.height(4.dp))
                copy()
            }
        }
    }
}

@Composable
internal fun V1Home(router: () -> Unit, limits: () -> Unit, family: () -> Unit, settings: () -> Unit, speed: () -> Unit) {
    Tile("Meu Wi-Fi", "Dispositivos e bloqueios", R.drawable.v1_home_router, Modifier.fillMaxWidth(), true, router)
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(DesignV1.grid)) {
        Tile("Limite diário", "Tempo de internet", R.drawable.v1_home_clock, Modifier.weight(1f).fillMaxHeight(), action = limits)
        Tile("Família", "Em qualquer Wi-Fi", R.drawable.v1_home_family, Modifier.weight(1f).fillMaxHeight(), action = family)
    }
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(DesignV1.grid)) {
        Tile("Velocidade", "Teste de internet", R.drawable.v1_home_speed, Modifier.weight(1f).fillMaxHeight(), action = speed)
        Tile("Ajustes", "Preferências", R.drawable.v1_home_settings, Modifier.weight(1f).fillMaxHeight(), action = settings)
    }
}

@Composable
internal fun V1Settings(dark: Boolean, theme: () -> Unit, parent: Boolean, open: (SupportPage) -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(DesignV1.list)) {
        val pages = listOf(null, SupportPage.ACCOUNT, SupportPage.PIN, SupportPage.PERMISSIONS,
            SupportPage.PRIVACY, SupportPage.HELP)
        pages.forEach { page ->
            val title = page?.title ?: "Tema escuro"
            val icon = page?.icon ?: if (dark) R.drawable.v1_icon_moon else R.drawable.v1_icon_sun
            Surface(shape = DesignV1.shape, color = c.surfaceContainer, contentColor = c.onSurface,
                border = BorderStroke(1.dp, c.outlineVariant)) {
                val behavior = if (page == null) Modifier else Modifier.clickable(role = Role.Button) { open(page) }
                Row(Modifier.fillMaxWidth().then(behavior).heightIn(min = 66.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(painterResource(icon), null, Modifier.size(44.dp)
                        .background(DesignV1.tonal(dark), RoundedCornerShape(14.dp)).padding(10.dp), tint = c.primary)
                    Column(Modifier.weight(1f)) {
                        Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp)
                        if (page == SupportPage.ACCOUNT) Text(if (parent) "Responsável" else "Acessar Família",
                            color = c.onSurfaceVariant, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                    if (title == "Tema escuro") PureToggle(dark, { theme() },
                        Modifier.semantics { contentDescription = title }, palette = DesignV1.toggle(dark))
                    if (page != null) Icon(painterResource(R.drawable.v1_icon_chevron), null, Modifier.size(16.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().clip(DesignV1.shape).clickable(role = Role.Button) { open(SupportPage.PRO) }
            .background(DesignV1.petrol, DesignV1.shape).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(painterResource(R.drawable.v1_crown), null, Modifier.size(64.dp))
            Column {
                Row {
                    Text("WiFi Limit ", color = Color(0xFFE6ECF4), fontWeight = FontWeight.Bold)
                    Text("PRO", color = DesignV1.gold, fontWeight = FontWeight.Bold)
                }
                Text("R$ 19,90 · Preço proposto", color = Color(0xFFB4C8D2), fontSize = 13.sp)
            }
        }
        Text("Desenvolvido por Edson Meira", Modifier.fillMaxWidth().padding(top = 4.dp),
            color = c.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}
