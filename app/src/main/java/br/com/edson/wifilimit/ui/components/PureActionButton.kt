package br.com.edson.wifilimit.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import br.com.edson.wifilimit.ui.theme.LocalPureNeon

/** A single clipped surface avoids a second rectangular state layer in mirrored/focused buttons.
 * The click area, gradient, ripple and content use identical geometry. */
@Composable
fun PureActionButton(
    text: String,
    icon: Int?,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    trailingIcon: Boolean = false,
    textStyle: TextStyle? = null,
    onClick: () -> Unit,
) {
    val pure = LocalPureNeon.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val content = if (enabled) colors.onPrimary else colors.onSurfaceVariant
    val fill = if (enabled) Modifier.background(
        Brush.horizontalGradient(listOf(pure.buttonStart, pure.buttonEnd))
    ) else Modifier.background(colors.surfaceVariant)
    Box(
        modifier=modifier.heightIn(min=48.dp).clip(shape).then(fill)
            .clickable(enabled=enabled,role=Role.Button,onClick=onClick)
            .padding(horizontal=16.dp,vertical=10.dp),
        contentAlignment=Alignment.Center,
    ) {
        Row(
            verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(8.dp,Alignment.CenterHorizontally)
        ) {
            if (icon!=null && !trailingIcon) Icon(painterResource(icon),null,modifier=Modifier.size(20.dp),tint=content)
            Text(text,style=textStyle?:MaterialTheme.typography.labelLarge,fontWeight=FontWeight.Bold,color=content)
            if (icon!=null && trailingIcon) Icon(painterResource(icon),null,modifier=Modifier.size(18.dp),tint=content)
        }
    }
}
