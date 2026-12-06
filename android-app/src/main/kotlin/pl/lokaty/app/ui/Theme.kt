package pl.lokaty.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import pl.lokaty.app.data.ThemeMode

private val Green = Color(0xFF08875D)
private val LightScheme = lightColorScheme(
    primary = Green,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1F6E5),
    onPrimaryContainer = Color(0xFF002114),
    secondaryContainer = Color(0xFFFFE9A8),
    onSecondaryContainer = Color(0xFF3A2A00),
    tertiary = Color(0xFF8A5A00),
    tertiaryContainer = Color(0xFFFFE9B0),
    onTertiaryContainer = Color(0xFF2B1800),
    background = Color(0xFFF4FBF7),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE8F5EE),
    onSurfaceVariant = Color(0xFF404943),
    error = Color(0xFFB3261E),
)
private val DarkScheme = darkColorScheme(
    primary = Color(0xFF7DD7AB),
    onPrimary = Color(0xFF003824),
    primaryContainer = Color(0xFF00513A),
    onPrimaryContainer = Color(0xFFCDEEDD),
    secondaryContainer = Color(0xFF2B3A31),
    onSecondaryContainer = Color(0xFFDDE8E1),
    tertiary = Color(0xFFFFB950),
    tertiaryContainer = Color(0xFF5E3D00),
    onTertiaryContainer = Color(0xFFFFE2B3),
    background = Color(0xFF101412),
    surface = Color(0xFF101412),
    surfaceVariant = Color(0xFF3F4943),
    onSurfaceVariant = Color(0xFFBFC9C2),
    error = Color(0xFFF2B8B5),
)

/** Zysk (dodatni) w kolorze głównym, żeby kwoty „na plus” były czytelne w obu trybach. */
@Composable
fun LokatyTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(28.dp)),
        content = content,
    )
}
