package app.melodia.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Темы оформления. Добавить новую — просто ещё одна строка. */
enum class AppTheme(val title: String, val accent: Color, val dark: Boolean = true, val amoled: Boolean = false) {
    CORAL("Коралл", Color(0xFFFF7A45)),
    SUN("Солнце", Color(0xFFFFD43B)),
    MINT("Мята", Color(0xFF3DDC97)),
    LILAC("Сирень", Color(0xFFB18CFF)),
    OCEAN("Океан", Color(0xFF4DA3FF)),
    AMOLED("Чёрная", Color(0xFFFFFFFF), amoled = true),
    LIGHT("Светлая", Color(0xFFE5552A), dark = false);

    fun colorScheme(): ColorScheme = when {
        !dark -> lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            background = Color(0xFFF6F6F8),
            surface = Color.White,
            surfaceVariant = Color(0xFFEDEDF1),
            onSurfaceVariant = Color(0xFF5A5A66),
        )
        amoled -> darkColorScheme(
            primary = accent,
            onPrimary = Color.Black,
            background = Color.Black,
            surface = Color(0xFF0A0A0A),
            surfaceVariant = Color(0xFF1C1C1C),
            onSurfaceVariant = Color(0xFFAAAAAA),
        )
        else -> darkColorScheme(
            primary = accent,
            onPrimary = Color(0xFF14110A),
            background = Color(0xFF0F0F13),
            onBackground = Color(0xFFECECF1),
            surface = Color(0xFF17171D),
            onSurface = Color(0xFFECECF1),
            surfaceVariant = Color(0xFF26262F),
            onSurfaceVariant = Color(0xFFB4B4C0),
        )
    }
}

/** true — интерфейс для ТВ (пульт, крупные элементы). */
val LocalIsTv = staticCompositionLocalOf { false }

@Composable
fun MelodiaTheme(theme: AppTheme = AppTheme.CORAL, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = theme.colorScheme(), content = content)
}
