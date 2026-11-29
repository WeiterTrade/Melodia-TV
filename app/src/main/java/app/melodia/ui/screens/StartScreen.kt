package app.melodia.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.melodia.ui.MainViewModel
import app.melodia.ui.components.FocusSurface
import app.melodia.ui.theme.LocalIsTv

/** Первый запуск: выбор, куда войти. Второй сервис можно подключить позже в «Профиле». */
@Composable
fun StartScreen(vm: MainViewModel) {
    val tv = LocalIsTv.current
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        Text("ArMusic", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
        Text("Где будем слушать музыку?", style = MaterialTheme.typography.titleLarge)
        val items: @Composable () -> Unit = {
            Choice("Яндекс Музыка", "Ваш аккаунт и подписка", Icons.Default.LibraryMusic, Modifier.focusRequester(first)) {
                vm.loginTarget.value = "yandex"
            }
            Choice("YouTube", "Без цензуры · вход через Google", Icons.Default.SmartDisplay) {
                vm.loginTarget.value = "youtube"
            }
        }
        if (tv) Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) { items() }
        else Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { items() }
        Text(
            "Можно подключить оба — второй сервис добавляется потом в «Профиле».",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Choice(title: String, subtitle: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FocusSurface(onClick, modifier.width(300.dp)) {
        Row(Modifier.padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(16.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
