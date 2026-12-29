package br.com.edson.wifilimit.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.edson.wifilimit.ui.theme.LocalPureNeon

/** One primary-action component for the local and family flows.
 * Disabled actions retain readable contrast without imitating active controls. */
@Composable
fun PureActionButton(
    text: String,
    icon: Int,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val pure = LocalPureNeon.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val gradient = if (enabled) Modifier.background(
        Brush.horizontalGradient(listOf(pure.buttonStart, pure.buttonEnd)),shape
    ) else Modifier
    Button(onClick=onClick, enabled=enabled,
        modifier=modifier.heightIn(min=48.dp).then(gradient), shape=shape,
        colors=ButtonDefaults.buttonColors(containerColor=Color.Transparent,contentColor=colors.onPrimary,
            disabledContainerColor=colors.surfaceVariant,disabledContentColor=colors.onSurfaceVariant)) {
        Icon(painterResource(icon),null,modifier=Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text,fontWeight=FontWeight.Bold)
    }
}
