package app.melodia.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.melodia.ui.MainViewModel
import app.melodia.ui.theme.LocalIsTv

/**
 * Импорт плейлиста из любого сервиса по списку треков: строка = «Исполнитель — Название».
 * Найденные треки складываются в новый плейлист вашего аккаунта Яндекс Музыки.
 */
@Composable
fun ImportScreen(vm: MainViewModel) {
    val tv = LocalIsTv.current
    var title by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    val running = vm.importRunning.value

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(if (tv) 32.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Импорт плейлиста", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Вставьте список треков из VK Музыки, Spotify или любого другого сервиса — по одному на строку, " +
                "например «Исполнитель — Название». Приложение найдёт их в Яндекс Музыке и создаст плейлист " +
                "в вашем аккаунте. Удобнее делать это на телефоне: плейлист сразу появится и на ТВ.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Название плейлиста") },
            singleLine = true,
            enabled = !running,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text("Список треков") },
            placeholder = { Text("Исполнитель — Название\nИсполнитель — Название") },
            enabled = !running,
            modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp),
        )
        Button(onClick = { vm.importPlaylist(title, text) }, enabled = !running && text.isNotBlank()) {
            Text("Импортировать")
        }
        if (running) CircularProgressIndicator()
        vm.importStatus.value?.let { Text(it) }
    }
}
