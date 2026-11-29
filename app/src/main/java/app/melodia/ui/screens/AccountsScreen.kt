package app.melodia.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.melodia.ui.Load
import app.melodia.ui.MainViewModel
import app.melodia.ui.components.FocusSurface
import app.melodia.ui.theme.AppTheme
import app.melodia.ui.theme.LocalIsTv

/** Профиль: аккаунт Яндекс Музыки и выбор темы оформления. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountsScreen(vm: MainViewModel) {
    val tv = LocalIsTv.current
    val account = (vm.home.value as? Load.Ok)?.value?.account
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(if (tv) 32.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Профиль", style = MaterialTheme.typography.headlineSmall)

        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Яндекс Музыка", style = MaterialTheme.typography.titleMedium)
                    Text(
                        when {
                            !vm.loggedIn.value -> "Не подключено"
                            account == null -> "Подключено"
                            account.hasSubscription -> "${account.displayName} · подписка Плюс"
                            else -> "${account.displayName} · нужна подписка"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (vm.loggedIn.value) OutlinedButton(onClick = vm::logout) { Text("Выйти") }
                else OutlinedButton(onClick = { vm.loginTarget.value = "yandex" }) { Text("Войти") }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("YouTube", style = MaterialTheme.typography.titleMedium)
                    Text(
                        (if (vm.ytSignedIn.value) "Вход через Google выполнен" else if (vm.ytHasKey.value) "Подключено по ключу API" else "Не подключено") +
                            "\nОбход замедления: ${vm.unblockStatus.value}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (vm.ytSignedIn.value) OutlinedButton(onClick = vm::googleSignOut) { Text("Выйти") }
                else OutlinedButton(onClick = { vm.loginTarget.value = "youtube" }) { Text("Войти") }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Офлайн", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Треков: ${vm.offlineTracks.value.size}. Слушаются без интернета, хранятся только внутри приложения.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (vm.offlineTracks.value.isNotEmpty()) {
                    OutlinedButton(onClick = vm::clearDownloads) { Text("Удалить всё") }
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Импорт плейлиста", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Перенести плейлист из VK Музыки, Spotify и других по списку треков",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = vm::openImport) { Text("Открыть") }
            }
        }

        Text("Тема оформления", style = MaterialTheme.typography.titleLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppTheme.entries.forEach { t ->
                ThemeChip(t, selected = vm.theme.value == t) { vm.setTheme(t) }
            }
        }
    }
}

@Composable
private fun ThemeChip(theme: AppTheme, selected: Boolean, onClick: () -> Unit) {
    val scheme = theme.colorScheme()
    FocusSurface(onClick) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(scheme.background),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(16.dp).clip(CircleShape).background(scheme.primary))
            }
            Spacer(Modifier.size(10.dp))
            Text(theme.title)
            if (selected) {
                Spacer(Modifier.size(8.dp))
                Icon(Icons.Default.Check, "Выбрана", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
