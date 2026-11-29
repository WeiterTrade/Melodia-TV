package app.melodia.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.melodia.ui.Load
import app.melodia.ui.MainViewModel
import app.melodia.ui.theme.LocalIsTv

/**
 * Экран подключённых сервисов. Архитектура (интерфейс MusicProvider) рассчитана на несколько
 * сервисов, но подключаются только те, чьи правила разрешают сторонние клиенты.
 */
@Composable
fun AccountsScreen(vm: MainViewModel) {
    val tv = LocalIsTv.current
    val account = (vm.home.value as? Load.Ok)?.value?.account
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(if (tv) 32.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Аккаунты", style = MaterialTheme.typography.headlineSmall)

        ServiceCard(
            name = "Яндекс Музыка",
            status = account?.let { "Подключено: ${it.displayName}" + if (it.hasSubscription) " · Плюс" else " · без подписки" }
                ?: "Подключено",
            action = { OutlinedButton(onClick = vm::logout) { Text("Выйти") } },
        )
        ServiceCard(
            name = "Spotify",
            status = "Недоступно: правила Spotify для разработчиков запрещают смешивать его контент " +
                "с другими сервисами в одном приложении.",
        )
        ServiceCard(
            name = "VK Музыка",
            status = "Недоступно: VK закрыл доступ к аудио для сторонних приложений.",
        )
    }
}

@Composable
private fun ServiceCard(name: String, status: String, action: (@Composable () -> Unit)? = null) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            action?.invoke()
        }
    }
}
