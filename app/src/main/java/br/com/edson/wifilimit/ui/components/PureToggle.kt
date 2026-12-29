package br.com.edson.wifilimit.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import br.com.edson.wifilimit.ui.theme.LocalPureNeon

/** Pure Neon toggle: identical track, thumb and touch geometry in every state.
 * Controlled by the caller's actual state; no independent optimistic value.
 * The switch role, enabled state and standard toggle semantics are retained. */
@Composable
fun PureToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val dark = LocalPureNeon.current.dark
    val track = when {
        !enabled && checked -> if (dark) Color(0xFF23456B) else Color(0xFFB1C7E6)
        !enabled -> if (dark) Color(0xFF17212D) else Color(0xFFE4EAF2)
        checked -> if (dark) Color(0xFF1687FF) else Color(0xFF0869EE)
        else -> if (dark) Color(0xFF202C3A) else Color(0xFFDCE5F0)
    }
    val outline = when {
        !enabled && checked -> track
        !enabled -> if (dark) Color(0xFF334153) else Color(0xFFC0CDDC)
        checked -> track
        else -> if (dark) Color(0xFF65778A) else Color(0xFF8798AE)
    }
    val thumb = when {
        !enabled && checked -> if (dark) Color(0xFF91ACC8) else Color(0xFFF2F6FB)
        !enabled -> if (dark) Color(0xFF69788A) else Color(0xFF9AAABD)
        checked -> Color.White
        else -> if (dark) Color(0xFFB3C2D3) else Color(0xFF61748C)
    }
    val offset by animateDpAsState(
        targetValue = if (checked) 26.dp else 4.dp,
        animationSpec = tween(durationMillis = 150),
        label = "pure-toggle-position",
    )
    Box(
        modifier = modifier.size(width = 56.dp, height = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(width = 52.dp, height = 30.dp)
                .background(track, CircleShape)
                .border(1.dp, outline, CircleShape)
                .testTag("pure_toggle_track"),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier.offset(x = offset).size(22.dp)
                    .background(thumb, CircleShape)
                    .testTag("pure_toggle_thumb")
            )
        }
    }
}
