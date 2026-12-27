package com.mergetacticsai.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(
    enabled: Boolean, onToggle: (Boolean) -> Unit, stats: () -> Pair<Int, Int>,
    onShare: () -> Unit, onPack: () -> Unit, onClear: () -> Unit, onBack: () -> Unit, busy: Boolean, note: String,
    playOn: Boolean, onPlayOn: (Boolean) -> Unit, brain: Boolean, onBrain: (Boolean) -> Unit,
) {
    var s by remember { mutableStateOf(stats()) }
    var on by remember { mutableStateOf(enabled) }
    var again by remember { mutableStateOf(playOn) }
    var smart by remember { mutableStateOf(brain) }
    LaunchedEffect(Unit) { while (true) { s = stats(); delay(1000) } }
    Scaffold(topBar = { TopAppBar(title = { Text("Запись каток") }, navigationIcon = { TextButton(onClick = onBack) { Text("Назад") } }) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Записывать, пока бот работает", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Switch(checked = on, onCheckedChange = { on = it; onToggle(it) })
                        }
                        Text("Каждая катка записывается сама, от начала до конца, пока бот работает: кадры экрана и всё, что бот видел, решил и куда нажал. После матча пишутся ещё 25 секунд — итоги и кнопки, — затем архив появляется в «Загрузки/MergeTacticsBot». Хранятся 10 последних.", style = MaterialTheme.typography.bodySmall)
                        Text(if (s.first > 0) "Идёт запись: кадров ${s.first}, событий ${s.second}" else "Сейчас запись не идёт", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("После катки играть дальше", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Switch(checked = again, onCheckedChange = { again = it; onPlayOn(it) })
                        }
                        Text("Бот сам нажимает «Выйти», затем «Играть ещё».", style = MaterialTheme.typography.bodySmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Новый стратег", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Switch(checked = smart, onCheckedChange = { smart = it; onBrain(it) })
                        }
                        Text("Сам выбирает состав и решает, что продать. Выключите, чтобы вернуть правила версии 0.12.0.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onShare, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Text(if (busy) "Собираю архив…" else "Отправить последнюю катку")
                        }
                        Button(onClick = onPack, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Text(if (busy) "Собираю архив…" else "Собрать пачку: последние 10 каток")
                        }
                        Text("Один архив до 30 МБ: сводка по каждой катке, вся хронология и самые важные кадры. Останется в «Загрузки/MergeTacticsBot», и сразу откроется окно отправки.", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = onClear, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Удалить все записи") }
                        if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Text("Пишется только сам матч, но уведомления поверх игры тоже попадут в кадр. Записи лежат только на телефоне, пока вы сами их не отправите.", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
