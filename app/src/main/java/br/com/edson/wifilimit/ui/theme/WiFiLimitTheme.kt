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
    Color(0xFF8FC5AA), Color(0xFF19352B), Color(0xFF35242C),
    Color(0xFF83BCD9), Color(0xFF83BCD9), Color(0xFF3E83B5), Color(0xFF83BCD9),
    Color(0xFF142C43), Color(0xFF20364E), Color(0xFF101720), true
)
private val LightPure = PureNeonColors(
    Color(0xFF3C755C), Color(0xFFE2F0E8), Color(0xFFF2E4E7),
    Color(0xFF286CB6), Color(0xFF286CB6), Color(0xFF286CB6), Color(0xFF3979BB),
    Color(0xFFDCE9F9), Color(0xFFE3EAF3), Color(0xFFEDF1F5), false
)
val LocalPureNeon = staticCompositionLocalOf { DarkPure }

private val DarkColors = darkColorScheme(
    primary = Color(0xFF83BCD9), onPrimary = Color(0xFF04111F),
    primaryContainer = Color(0xFF142C43), onPrimaryContainer = Color(0xFF83BCD9),
    secondary = Color(0xFF83BCD9), onSecondary = Color(0xFF04111F),
    secondaryContainer = Color(0xFF101720), onSecondaryContainer = Color(0xFF83BCD9),
    tertiary = Color(0xFF8FC5AA), onTertiary = Color(0xFF04180F),
    background = Color(0xFF030406), onBackground = Color(0xFFE6ECF4),
    surface = Color(0xFF030406), onSurface = Color(0xFFE6ECF4),
    surfaceContainer = Color(0xFF101720), surfaceContainerHigh = Color(0xFF1B2431),
    surfaceVariant = Color(0xFF253244), onSurfaceVariant = Color(0xFFA5B2C2),
    outline = Color(0xFF96A6BA), outlineVariant = Color(0xFF304052),
    error = Color(0xFFE2A0A9), onError = Color(0xFF29030D),
    errorContainer = Color(0xFF35242C), onErrorContainer = Color(0xFFF0B6BE)
)
private val LightColors = lightColorScheme(
    primary = Color(0xFF286CB6), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE9F9), onPrimaryContainer = Color(0xFF286CB6),
    secondary = Color(0xFF286CB6), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EAF3), onSecondaryContainer = Color(0xFF286CB6),
    tertiary = Color(0xFF3C755C), onTertiary = Color.White,
    background = Color(0xFFF8F9FC), onBackground = Color(0xFF182B43),
    surface = Color(0xFFF8F9FC), onSurface = Color(0xFF182B43),
    surfaceContainer = Color(0xFFEDF1F5), surfaceContainerHigh = Color(0xFFE3EAF3),
    surfaceVariant = Color(0xFFDFE7F0), onSurfaceVariant = Color(0xFF596A7E),
    outline = Color(0xFF677D91), outlineVariant = Color(0xFFD7DFEA),
    error = Color(0xFFAA4855), onError = Color.White,
    errorContainer = Color(0xFFF2E4E7), onErrorContainer = Color(0xFFAA4855)
)

@Composable
fun WiFiLimitTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPureNeon provides if (dark) DarkPure else LightPure) {
        MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
    }
}
