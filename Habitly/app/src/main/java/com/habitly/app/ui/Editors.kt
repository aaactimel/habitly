@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.habitly.app.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.habitly.app.domain.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable private fun Appearance(icon: Int, color: Long, setIcon: (Int) -> Unit, setColor: (Long) -> Unit) {
    Text("Цвет", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Palette.forEachIndexed { index, c ->
            IconButton(onClick = { setColor(c) }, modifier = Modifier.size(44.dp).semantics { contentDescription = "Цвет ${index + 1}"; selected = c == color }.border(if (c == color) 3.dp else 0.dp, if (c == color) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)) {
                Surface(Modifier.size(30.dp), color = Color(c), shape = CircleShape) { androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) }
            }
        }
    }
    var expanded by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) { Glyph(icon, Color(color)); Spacer(Modifier.width(12.dp)); TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Свернуть иконки" else "Выбрать иконку · 48") } }
    if (expanded) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Glyphs.forEachIndexed { index, glyph ->
            FilledTonalIconButton(onClick = { setIcon(index) }, colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = if (icon == index) Color(color).copy(alpha = .25f) else MaterialTheme.colorScheme.background)) { Icon(glyph, GlyphNames[index], tint = if (icon == index) Color(color) else MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable fun HabitEditor(h: Habit?, state: AppState, today: LocalDate, close: () -> Unit, save: (Habit) -> Unit, archive: (Habit) -> Unit, delete: (Habit) -> Unit) {
    var deleting by remember { mutableStateOf(false) }
    var name by rememberSaveable(h?.id) { mutableStateOf(h?.name ?: "") }
    var reward by rememberSaveable(h?.id) { mutableStateOf(h?.reward?.toString() ?: "50") }
    var every by rememberSaveable(h?.id) { mutableStateOf(h?.schedules?.last()?.every?.toString() ?: "1") }
    var finite by rememberSaveable(h?.id) { mutableStateOf((h?.targetCount ?: 0) > 0) }
    var count by rememberSaveable(h?.id) { mutableStateOf(h?.targetCount?.takeIf { it > 0 }?.toString() ?: "1") }
    val maxReward = if (finite) 100 else 500
    var start by rememberSaveable(h?.id) { mutableStateOf(h?.schedules?.last()?.start ?: today.toString()) }
    var icon by rememberSaveable(h?.id) { mutableIntStateOf(h?.icon ?: 0) }
    var color by rememberSaveable(h?.id) { mutableLongStateOf(h?.color ?: Palette.first()) }
    val context = LocalContext.current
    val pickerTheme = if (MaterialTheme.colorScheme.background.luminance() < .5f) android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert
    val valid = name.trim().isNotBlank() && reward.toIntOrNull() in 1..maxReward && every.toIntOrNull() in 1..36500 && (!finite || count.toIntOrNull() in 1..99)
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = close, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).imePadding().navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (h == null) "Новая привычка" else "Ваша привычка", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(name, { if (it.length <= 80) name = it }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Appearance(icon, color, { icon = it }, { color = it })
            OutlinedTextField(reward, { if (it.length <= 4) reward = it.filter(Char::isDigit) }, label = { Text("Награда · 1–$maxReward XP") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), isError = reward.isNotBlank() && reward.toIntOrNull() !in 1..maxReward, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(30, 50, 100, 200).filter { it <= maxReward }.forEach { n -> FilterChip(selected = reward == n.toString(), onClick = { reward = n.toString() }, label = { Text("$n") }) } }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !finite && every == "1", onClick = { finite = false; every = "1" }, label = { Text("Каждый день") })
                FilterChip(selected = !finite && every != "1", onClick = { finite = false; every = "3" }, label = { Text("Каждые X дней") })
                FilterChip(selected = finite, onClick = { finite = true; every = "1"; if ((reward.toIntOrNull() ?: 0) > 100) reward = "100" }, label = { Text("Х раз") })
            }
            if (finite) {
                OutlinedTextField(count, { if (it.length <= 2) count = it.filter(Char::isDigit) }, label = { Text("Всего выполнений · 1–99") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("По одному выполнению в день, затем в архив. До 100 XP за выполнение, включая бонусы. Уже выполнено: ${state.completions.count { !it.voided && it.habitId == h?.id }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (every != "1") OutlinedTextField(every, { if (it.length <= 5) every = it.filter(Char::isDigit) }, label = { Text("Интервал · 1–36500 дней") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = {
                val d = LocalDate.parse(start)
                DatePickerDialog(context, pickerTheme, { _, y, m, date -> start = LocalDate.of(y, m + 1, date).toString() }, d.year, d.monthValue - 1, d.dayOfMonth).apply {
                    datePicker.minDate = LocalDate.of(2000, 1, 1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                    datePicker.maxDate = LocalDate.of(2200, 12, 31).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                }.show()
            }, modifier = Modifier.fillMaxWidth()) { Text("Начало: ${LocalDate.parse(start).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))}") }
            if (h != null) Text("Изменение расписания действует с завтрашнего дня. Прошлые XP сохранятся.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = {
                val effective = if (h == null) today else today.plusDays(1)
                val revision = Schedule(effective.toString(), start, every.toInt(), enabled = h?.archived != true)
                val oldSchedules = h?.schedules ?: emptyList()
                val changed = oldSchedules.lastOrNull()?.let { it.start != start || it.every != every.toInt() } ?: true
                val schedules = if (changed) oldSchedules.filter { it.effective < effective.toString() } + revision else oldSchedules
                save(Habit(id = h?.id ?: newId(), name = name.trim(), reward = reward.toInt(), icon = icon, color = color, created = h?.created ?: today.toString(), schedules = schedules, archived = h?.archived ?: false, order = h?.order ?: ((state.habits.maxOfOrNull { it.order } ?: -1) + 1), targetCount = if (finite) count.toInt() else 0, autoArchivedBy = h?.autoArchivedBy))
                close()
            }, enabled = valid, modifier = Modifier.fillMaxWidth().height(54.dp)) { Text("Сохранить") }
            if (h != null && !h.archived) TextButton(onClick = { archive(h); close() }, modifier = Modifier.fillMaxWidth()) { Text("Архивировать привычку") }
            if (h != null) TextButton(onClick = { deleting = true }, modifier = Modifier.fillMaxWidth()) { Text("Удалить привычку", color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (deleting && h != null) DeleteHabitDialog(h, { deleting = false }, { delete(h); close() })
}

@Composable fun DeleteHabitDialog(habit: Habit, close: () -> Unit, confirm: () -> Unit) {
    AlertDialog(onDismissRequest = close, title = { Text("Удалить привычку?") },
        text = { Text("«${habit.name}» исчезнет из списка и архива. История выполнения, XP и статистика сохранятся. Восстановить привычку будет нельзя.") },
        confirmButton = { TextButton(onClick = confirm) { Text("Удалить", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = close) { Text("Отмена") } })
}

@Composable fun ProductEditor(p: Product?, today: LocalDate, close: () -> Unit, save: (Product) -> Unit, delete: (Product) -> Unit) {
    var name by rememberSaveable(p?.id) { mutableStateOf(p?.name ?: "") }
    var price by rememberSaveable(p?.id) { mutableStateOf(p?.price?.toString() ?: "500") }
    var dailyLimit by rememberSaveable(p?.id) { mutableStateOf(p?.dailyLimit?.toString() ?: "0") }
    var description by rememberSaveable(p?.id) { mutableStateOf(p?.description ?: "") }
    var icon by rememberSaveable(p?.id) { mutableIntStateOf(p?.icon ?: 33) }
    var color by rememberSaveable(p?.id) { mutableLongStateOf(p?.color ?: Palette[4]) }
    var deleting by remember { mutableStateOf(false) }
    val valid = name.trim().isNotBlank() && price.toLongOrNull() in 1..Engine.MAX_PRICE && dailyLimit.toIntOrNull() in 0..100
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).imePadding().navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (p == null) "Своя награда" else "Ваша награда", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(name, { if (it.length <= 80) name = it }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Appearance(icon, color, { icon = it }, { color = it })
            OutlinedTextField(price, { if (it.length <= 13) price = it.filter(Char::isDigit) }, label = { Text("Стоимость в XP") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, isError = price.isNotBlank() && price.toLongOrNull() !in 1..Engine.MAX_PRICE, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(dailyLimit, { if (it.length <= 3) dailyLimit = it.filter(Char::isDigit) }, label = { Text("Покупок в день · 0–100") }, supportingText = { Text("0 — без ограничений. Сброс каждый день в 00:00.") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, isError = dailyLimit.toIntOrNull() !in 0..100, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(description, { if (it.length <= 500) description = it }, label = { Text("Описание · необязательно") }, modifier = Modifier.fillMaxWidth(), maxLines = 4)
            Button(onClick = { save(Product(p?.id ?: newId(), name.trim(), price.toLong(), description.trim(), icon, color, p?.created ?: today.toString(), p?.archived ?: false, dailyLimit.toInt())); close() }, enabled = valid, modifier = Modifier.fillMaxWidth().height(54.dp)) { Text("Сохранить") }
            if (p != null) {
                TextButton(onClick = { save(p.copy(archived = !p.archived)); close() }, modifier = Modifier.fillMaxWidth()) { Text(if (p.archived) "Восстановить" else "В архив") }
                TextButton(onClick = { deleting = true }, modifier = Modifier.fillMaxWidth()) { Text("Удалить товар", color = MaterialTheme.colorScheme.error) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (deleting && p != null) AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Удалить награду?") }, text = { Text("История покупок сохранится.") }, confirmButton = { TextButton(onClick = { delete(p); close() }) { Text("Удалить") } }, dismissButton = { TextButton(onClick = { deleting = false }) { Text("Отмена") } })
}

@Composable fun SettingsScreen(s: AppState, theme: (String) -> Unit, reminders: (Boolean) -> Unit, time: () -> Unit, export: () -> Unit, import: () -> Unit, manage: () -> Unit, licenses: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Panel {
            Text("Ваше настроение", style = MaterialTheme.typography.titleLarge)
            listOf("light" to "Light · Duolingo", "dark" to "Dark · Forest Night", "tokyo" to "Tokyo Night", "oled" to "OLED Black", "system" to "Как в системе").forEach { (key, title) ->
                Row(Modifier.fillMaxWidth().clickable { theme(key) }, verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = s.preferences.theme == key, onClick = { theme(key) }); Text(title) }
            }
        }
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Напоминания", style = MaterialTheme.typography.titleMedium); Text("Только о незавершённых задачах", style = MaterialTheme.typography.bodySmall) }; Switch(checked = s.preferences.reminders, onCheckedChange = reminders) }
            TextButton(onClick = time, enabled = s.preferences.reminders) { Text("Время: %02d:%02d".format(s.preferences.hour, s.preferences.minute)) }
            Text("Android может немного отложить уведомление для экономии батареи.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Panel {
            Text("Ваши данные", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = manage) { Text("Задачи, порядок и архив") }
            TextButton(onClick = export) { Text("Экспортировать JSON") }
            TextButton(onClick = import) { Text("Восстановить из JSON") }
            Text("Данные хранятся на этом устройстве. Сохраняйте копию перед удалением приложения.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Panel {
            Text("Написано полностью Codex", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { runCatching { uriHandler.openUri("https://openai.com") } }) { Text("openai.com ↗") }
        }
        TextButton(onClick = licenses, modifier = Modifier.fillMaxWidth()) { Text("Habitly 1.3.0 · О приложении и лицензии") }
    }
}
