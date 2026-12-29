package br.com.edson.wifilimit.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB4C5FF), onPrimary = Color(0xFF002A78),
    primaryContainer = Color(0xFF2563EB), onPrimaryContainer = Color(0xFFEEEFFF),
    secondary = Color(0xFFD2BBFF), onSecondary = Color(0xFF3F008E),
    tertiary = Color(0xFF4CD7F6), onTertiary = Color(0xFF003640),
    background = Color(0xFF11131C), onBackground = Color(0xFFE1E1EF),
    surface = Color(0xFF11131C), onSurface = Color(0xFFE1E1EF),
    surfaceContainer = Color(0xFF1D1F28), surfaceVariant = Color(0xFF434655),
    onSurfaceVariant = Color(0xFFC3C6D7), outline = Color(0xFF8D90A0),
    error = Color(0xFFFFB3AD), onError = Color(0xFF68000A)
)
private val LightColors = lightColorScheme(
    primary = Color(0xFF004AC6), onPrimary = Color.White,
    primaryContainer = Color(0xFF2563EB), onPrimaryContainer = Color(0xFFEEEFFF),
    secondary = Color(0xFF712AE2), onSecondary = Color.White,
    tertiary = Color(0xFF005E6E), onTertiary = Color.White,
    background = Color(0xFFFAF8FF), onBackground = Color(0xFF191B24),
    surface = Color(0xFFFAF8FF), onSurface = Color(0xFF191B24),
    surfaceContainer = Color(0xFFEDEDFA), surfaceVariant = Color(0xFFDFE1F4),
    onSurfaceVariant = Color(0xFF434655), outline = Color(0xFF737686),
    error = Color(0xFFB91A24), onError = Color.White
)

@Composable
fun WiFiLimitTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}
