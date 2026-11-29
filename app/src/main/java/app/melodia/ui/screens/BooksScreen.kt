package app.melodia.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.melodia.data.Album
import app.melodia.ui.Load
import app.melodia.ui.MainViewModel
import app.melodia.ui.components.Cover
import app.melodia.ui.components.FocusSurface
import app.melodia.ui.theme.LocalIsTv

/** Аудиокниги из каталога Яндекс Музыки: сохранённые и поиск. Главы играют как треки. */
@Composable
fun BooksScreen(vm: MainViewModel) {
    val tv = LocalIsTv.current
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { if (vm.myBooks.value == Load.Idle) vm.loadMyBooks() }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (tv) 170.dp else 140.dp),
        contentPadding = PaddingValues(if (tv) 32.dp else 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Аудиокниги", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Название или автор") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.searchBooks(query) }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        val started = vm.bookProgress.value
        if (started.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Продолжить слушать", style = MaterialTheme.typography.titleLarge)
            }
            items(started, key = { "p:${it.albumId}" }) { p ->
                FocusSurface(onClick = { vm.resumeBook(p) }, onLongClick = { vm.forgetBook(p.albumId) }) {
                    Column(Modifier.padding(10.dp)) {
                        Cover(p.coverUrl, Modifier.fillMaxWidth().aspectRatio(1f))
                        Spacer(Modifier.size(6.dp))
                        if (p.chapterCount > 0) {
                            LinearProgressIndicator(
                                progress = { (p.chapterIndex + 1f) / p.chapterCount },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.size(6.dp))
                        }
                        Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            "Глава ${p.chapterIndex + 1}" + if (p.chapterCount > 0) " из ${p.chapterCount}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        section("Результаты поиска", vm.bookResults.value, emptyText = "Аудиокниги не найдены", vm)
        section("Мои книги", vm.myBooks.value, emptyText = "Нет сохранённых аудиокниг", vm)
    }
}

private fun LazyGridScope.section(title: String, state: Load<List<Album>>, emptyText: String, vm: MainViewModel) {
    if (state == Load.Idle) return
    item(span = { GridItemSpan(maxLineSpan) }) {
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
    when (state) {
        Load.Loading -> item(span = { GridItemSpan(maxLineSpan) }) { CircularProgressIndicator() }
        is Load.Err -> item(span = { GridItemSpan(maxLineSpan) }) {
            Text(state.message, color = MaterialTheme.colorScheme.error)
        }
        is Load.Ok -> if (state.value.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(emptyText, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(state.value, key = { "$title:${it.id}" }) { a -> BookCard(a) { vm.openBook(a) } }
        }
        Load.Idle -> {}
    }
}

@Composable
private fun BookCard(a: Album, onClick: () -> Unit) {
    FocusSurface(onClick) {
        Column(Modifier.padding(10.dp)) {
            Cover(a.coverUrl, Modifier.fillMaxWidth().aspectRatio(1f))
            Spacer(Modifier.size(8.dp))
            Text(a.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                a.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
