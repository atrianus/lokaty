package pl.piggo.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import pl.piggo.app.data.ThemeMode

private val Green = Color(0xFF0F6B4F)
private val LightScheme = lightColorScheme(
    primary = Green,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDF0E6),
    onPrimaryContainer = Color(0xFF0B4F3A),
    secondaryContainer = Color(0xFFFFF4D6),
    onSecondaryContainer = Color(0xFF3A2A00),
    tertiary = Color(0xFF8A5A00),
    tertiaryContainer = Color(0xFFFAEDCD),
    onTertiaryContainer = Color(0xFF6B4500),
    background = Color(0xFFEEF7F2),
    onBackground = Color(0xFF10261E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF10261E),
    surfaceVariant = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFF5B6B63),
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
fun PiggoTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        shapes = Shapes(small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(24.dp), large = RoundedCornerShape(32.dp)),
        content = content,
    )
}
