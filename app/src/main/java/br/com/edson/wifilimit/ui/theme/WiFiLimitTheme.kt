package br.com.edson.wifilimit.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Semantic colors from the approved Pure Neon design. */
data class PureNeonColors(
    val positive: Color,
    val positiveContainer: Color,
    val negativeContainer: Color,
    val ringStart: Color,
    val ringEnd: Color,
    val buttonStart: Color,
    val buttonEnd: Color,
    val limitStart: Color,
    val limitEnd: Color,
    val nav: Color,
    val dark: Boolean,
)
private val DarkPure = PureNeonColors(
    Color(0xFF4AF7A8), Color(0xFF0A2720), Color(0xFF34141D),
    Color(0xFF1687FF), Color(0xFF28CAFF), Color(0xFF0875FA), Color(0xFF26C3FF),
    Color(0xFF0E1D38), Color(0xFF17417C), Color(0xFF070B12), true
)
private val LightPure = PureNeonColors(
    Color(0xFF087344), Color(0xFFDFF8E9), Color(0xFFFBE6EB),
    Color(0xFF0869EE), Color(0xFF00A7E7), Color(0xFF075FDD), Color(0xFF0079B5),
    Color(0xFFE0EDFF), Color(0xFFC7E3FF), Color.White, false
)
val LocalPureNeon = staticCompositionLocalOf { DarkPure }

private val DarkColors = darkColorScheme(
    primary = Color(0xFF1687FF), onPrimary = Color(0xFF04111F),
    primaryContainer = Color(0xFF0C2B58), onPrimaryContainer = Color(0xFF7EDCFF),
    secondary = Color(0xFF42DAFF), onSecondary = Color(0xFF04111F),
    secondaryContainer = Color(0xFF101720), onSecondaryContainer = Color(0xFF73C7FF),
    tertiary = Color(0xFF4AF7A8), onTertiary = Color(0xFF04180F),
    background = Color(0xFF030406), onBackground = Color(0xFFF8FBFF),
    surface = Color(0xFF030406), onSurface = Color(0xFFF8FBFF),
    surfaceContainer = Color(0xFF0D131C), surfaceContainerHigh = Color(0xFF141E2E),
    surfaceVariant = Color(0xFF1D2632), onSurfaceVariant = Color(0xFFAAB7C8),
    outline = Color(0xFF3C4B5D), outlineVariant = Color(0xFF1D2632),
    error = Color(0xFFFF7184), onError = Color(0xFF29030D),
    errorContainer = Color(0xFF34141D), onErrorContainer = Color(0xFFFFBAC6)
)
private val LightColors = lightColorScheme(
    primary = Color(0xFF0869EE), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEAFF), onPrimaryContainer = Color(0xFF065EC8),
    secondary = Color(0xFF065EC8), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8F0FA), onSecondaryContainer = Color(0xFF065EC8),
    tertiary = Color(0xFF087344), onTertiary = Color.White,
    background = Color(0xFFF8FBFF), onBackground = Color(0xFF10233E),
    surface = Color(0xFFF8FBFF), onSurface = Color(0xFF10233E),
    surfaceContainer = Color(0xFFEDF3F9), surfaceContainerHigh = Color(0xFFE2EAF4),
    surfaceVariant = Color(0xFFD6E1EF), onSurfaceVariant = Color(0xFF52647B),
    outline = Color(0xFF9BA8B9), outlineVariant = Color(0xFFDCE5F1),
    error = Color(0xFFC8213E), onError = Color.White,
    errorContainer = Color(0xFFFBE6EB), onErrorContainer = Color(0xFF88192C)
)

@Composable
fun WiFiLimitTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPureNeon provides if (dark) DarkPure else LightPure) {
        MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
    }
}
