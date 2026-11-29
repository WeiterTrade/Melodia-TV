package app.melodia.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.LocalContext
import app.melodia.data.PlaylistFileParser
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
    val context = LocalContext.current

    // Выбор файла выгрузки (CSV/TXT) — колонки «исполнитель» и «название» находятся сами
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val content = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }.orEmpty()
            val lines = PlaylistFileParser.parse(content)
            text = lines.joinToString("\n")
            if (title.isBlank()) {
                val name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.').orEmpty()
                title = name.ifBlank { "Импорт" }
            }
            vm.importStatus.value = "Из файла прочитано треков: ${lines.size}. Проверьте и нажмите «Импортировать»."
        }.onFailure { vm.importStatus.value = "Не удалось прочитать файл: ${it.message}" }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(if (tv) 32.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Импорт плейлиста", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Выгрузите плейлист из VK Музыки, Spotify и т. п. в файл CSV или TXT (это умеют Soundiiz, " +
                "TuneMyMusic, Exportify) и выберите его ниже — ничего вводить вручную не нужно. " +
                "Приложение найдёт треки в Яндекс Музыке и создаст плейлист в вашем аккаунте; на ТВ он появится сам.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = { runCatching { pickFile.launch(arrayOf("text/*", "text/csv", "application/csv", "application/vnd.ms-excel", "*/*")) } },
            enabled = !running,
        ) { Text("Выбрать файл (CSV / TXT)") }
        Text(
            "Или вставьте список вручную — по треку на строку, «Исполнитель — Название».",
            style = MaterialTheme.typography.bodySmall,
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
