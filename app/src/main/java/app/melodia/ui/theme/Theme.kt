package app.melodia.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val Colors = darkColorScheme(
    primary = Color(0xFFFF7A45),
    onPrimary = Color(0xFF1B0C05),
    secondary = Color(0xFFFFB38F),
    background = Color(0xFF0F0F13),
    onBackground = Color(0xFFECECF1),
    surface = Color(0xFF17171D),
    onSurface = Color(0xFFECECF1),
    surfaceVariant = Color(0xFF26262F),
    onSurfaceVariant = Color(0xFFB4B4C0),
)

/** true — интерфейс для ТВ (пульт, крупные элементы). */
val LocalIsTv = staticCompositionLocalOf { false }

@Composable
fun MelodiaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}
