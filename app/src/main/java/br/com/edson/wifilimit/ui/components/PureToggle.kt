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
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import br.com.edson.wifilimit.ui.theme.LocalPureNeon

/** Optional tonal colors for a screen with an explicitly approved palette.
 * The geometry, interaction and disabled states remain identical everywhere. */
data class PureTogglePalette(val offTrack: Color, val offBorder: Color, val offThumb: Color, val onThumb: Color)

/** Pure Neon toggle: identical track, thumb and touch geometry in every state.
 * Controlled by the caller's actual state; no independent optimistic value.
 * The switch role, enabled state and standard toggle semantics are retained. */
@Composable
fun PureToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    palette: PureTogglePalette? = null,
) {
    val dark = LocalPureNeon.current.dark
    val colors = MaterialTheme.colorScheme
    val track = when {
        !enabled && checked -> if (dark) Color(0xFF23456B) else Color(0xFFB1C7E6)
        !enabled -> if (dark) Color(0xFF17212D) else Color(0xFFE4EAF2)
        checked -> colors.primary
        else -> palette?.offTrack ?: colors.surfaceVariant
    }
    val outline = when {
        !enabled && checked -> track
        !enabled -> if (dark) Color(0xFF334153) else Color(0xFFC0CDDC)
        checked -> track
        else -> palette?.offBorder ?: colors.outline
    }
    val thumb = when {
        !enabled && checked -> if (dark) Color(0xFF91ACC8) else Color(0xFFF2F6FB)
        !enabled -> if (dark) Color(0xFF69788A) else Color(0xFF9AAABD)
        checked -> palette?.onThumb ?: colors.onPrimary
        else -> palette?.offThumb ?: colors.outline
    }
    val offset by animateDpAsState(
        targetValue = if (checked) 32.dp else 4.dp,
        animationSpec = tween(durationMillis = 150),
        label = "pure-toggle-position",
    )
    Box(
        modifier = modifier.size(width = 58.dp, height = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(width = 58.dp, height = 32.dp)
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
