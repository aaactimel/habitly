@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.habitly.app.ui

import com.habitly.app.BuildConfig
import com.habitly.app.REPOSITORY_URL
import com.habitly.app.AppLanguage
import androidx.compose.ui.platform.LocalResources

import com.habitly.app.R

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
    val resources = LocalResources.current
    Text(resources.getString(R.string.color), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Palette.forEachIndexed { index, c ->
            IconButton(onClick = { setColor(c) }, modifier = Modifier.size(44.dp).semantics { contentDescription = resources.getString(R.string.color_number, index + 1); selected = c == color }.border(if (c == color) 3.dp else 0.dp, if (c == color) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)) {
                Surface(Modifier.size(30.dp), color = Color(c), shape = CircleShape) { androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) }
            }
        }
    }
    var expanded by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) { Glyph(icon, Color(color)); Spacer(Modifier.width(12.dp)); TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) resources.getString(R.string.collapse_icons) else resources.getString(R.string.choose_icon)) } }
    if (expanded) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Glyphs.forEachIndexed { index, glyph ->
            FilledTonalIconButton(onClick = { setIcon(index) }, colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = if (icon == index) Color(color).copy(alpha = .25f) else MaterialTheme.colorScheme.background)) { Icon(glyph, resources.getString(GlyphNameIds[index]), tint = if (icon == index) Color(color) else MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable fun HabitEditor(h: Habit?, state: AppState, today: LocalDate, close: () -> Unit, save: (Habit) -> Unit, archive: (Habit) -> Unit, delete: (Habit) -> Unit) {
    val resources = LocalResources.current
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
            Text(if (h == null) resources.getString(R.string.new_habit) else resources.getString(R.string.your_habit), style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(name, { if (it.length <= 80) name = it }, label = { Text(resources.getString(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Appearance(icon, color, { icon = it }, { color = it })
            OutlinedTextField(reward, { if (it.length <= 4) reward = it.filter(Char::isDigit) }, label = { Text(resources.getString(R.string.reward_range, maxReward)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), isError = reward.isNotBlank() && reward.toIntOrNull() !in 1..maxReward, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(30, 50, 100, 200).filter { it <= maxReward }.forEach { n -> FilterChip(selected = reward == n.toString(), onClick = { reward = n.toString() }, label = { Text(n.toString()) }) } }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !finite && every == "1", onClick = { finite = false; every = "1" }, label = { Text(resources.getString(R.string.daily)) })
                FilterChip(selected = !finite && every != "1", onClick = { finite = false; every = "3" }, label = { Text(resources.getString(R.string.every_x_days)) })
                FilterChip(selected = finite, onClick = { finite = true; every = "1"; if ((reward.toIntOrNull() ?: 0) > 100) reward = "100" }, label = { Text(resources.getString(R.string.finite_task)) })
            }
            if (finite) {
                OutlinedTextField(count, { if (it.length <= 2) count = it.filter(Char::isDigit) }, label = { Text(resources.getString(R.string.completion_target)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(resources.getString(R.string.completion_target_hint, state.completions.count { !it.voided && it.habitId == h?.id }), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (every != "1") OutlinedTextField(every, { if (it.length <= 5) every = it.filter(Char::isDigit) }, label = { Text(resources.getString(R.string.interval_range)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = {
                val d = LocalDate.parse(start)
                DatePickerDialog(context, pickerTheme, { _, y, m, date -> start = LocalDate.of(y, m + 1, date).toString() }, d.year, d.monthValue - 1, d.dayOfMonth).apply {
                    datePicker.minDate = LocalDate.of(2000, 1, 1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                    datePicker.maxDate = LocalDate.of(2200, 12, 31).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                }.show()
            }, modifier = Modifier.fillMaxWidth()) { Text(resources.getString(R.string.start_date, LocalDate.parse(start).format(DateTimeFormatter.ofPattern(resources.getString(R.string.habit_date_pattern))))) }
            if (h != null) Text(resources.getString(R.string.schedule_edit_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = {
                val effective = if (h == null) today else today.plusDays(1)
                val revision = Schedule(effective.toString(), start, every.toInt(), enabled = h?.archived != true)
                val oldSchedules = h?.schedules ?: emptyList()
                val changed = oldSchedules.lastOrNull()?.let { it.start != start || it.every != every.toInt() } ?: true
                val schedules = if (changed) oldSchedules.filter { it.effective < effective.toString() } + revision else oldSchedules
                save(Habit(id = h?.id ?: newId(), name = name.trim(), reward = reward.toInt(), icon = icon, color = color, created = h?.created ?: today.toString(), schedules = schedules, archived = h?.archived ?: false, order = h?.order ?: ((state.habits.maxOfOrNull { it.order } ?: -1) + 1), targetCount = if (finite) count.toInt() else 0, autoArchivedBy = h?.autoArchivedBy))
                close()
            }, enabled = valid, modifier = Modifier.fillMaxWidth().height(54.dp)) { Text(resources.getString(R.string.save)) }
            if (h != null && !h.archived) TextButton(onClick = { archive(h); close() }, modifier = Modifier.fillMaxWidth()) { Text(resources.getString(R.string.archive_habit)) }
            if (h != null) TextButton(onClick = { deleting = true }, modifier = Modifier.fillMaxWidth()) { Text(resources.getString(R.string.delete_habit), color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (deleting && h != null) DeleteHabitDialog(h, { deleting = false }, { delete(h); close() })
}

@Composable fun DeleteHabitDialog(habit: Habit, close: () -> Unit, confirm: () -> Unit) {
    val resources = LocalResources.current
    AlertDialog(onDismissRequest = close, title = { Text(resources.getString(R.string.delete_habit_title)) },
        text = { Text(resources.getString(R.string.delete_habit_body, habit.name)) },
        confirmButton = { TextButton(onClick = confirm) { Text(resources.getString(R.string.delete), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = close) { Text(resources.getString(R.string.cancel)) } })
}

@Composable fun ProductEditor(p: Product?, today: LocalDate, close: () -> Unit, save: (Product) -> Unit, delete: (Product) -> Unit) {
    val resources = LocalResources.current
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
            Text(if (p == null) resources.getString(R.string.new_reward) else resources.getString(R.string.your_reward), style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(name, { if (it.length <= 80) name = it }, label = { Text(resources.getString(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Appearance(icon, color, { icon = it }, { color = it })
            OutlinedTextField(price, { if (it.length <= 13) price = it.filter(Char::isDigit) }, label = { Text(resources.getString(R.string.xp_cost)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, isError = price.isNotBlank() && price.toLongOrNull() !in 1..Engine.MAX_PRICE, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(dailyLimit, { if (it.length <= 3) dailyLimit = it.filter(Char::isDigit) }, label = { Text(resources.getString(R.string.purchases_per_day)) }, supportingText = { Text(resources.getString(R.string.purchase_limit_hint)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, isError = dailyLimit.toIntOrNull() !in 0..100, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(description, { if (it.length <= 500) description = it }, label = { Text(resources.getString(R.string.description_optional)) }, modifier = Modifier.fillMaxWidth(), maxLines = 4)
            Button(onClick = { save(Product(p?.id ?: newId(), name.trim(), price.toLong(), description.trim(), icon, color, p?.created ?: today.toString(), p?.archived ?: false, dailyLimit.toInt())); close() }, enabled = valid, modifier = Modifier.fillMaxWidth().height(54.dp)) { Text(resources.getString(R.string.save)) }
            if (p != null) {
                TextButton(onClick = { save(p.copy(archived = !p.archived)); close() }, modifier = Modifier.fillMaxWidth()) { Text(if (p.archived) resources.getString(R.string.restore) else resources.getString(R.string.archive_action)) }
                TextButton(onClick = { deleting = true }, modifier = Modifier.fillMaxWidth()) { Text(resources.getString(R.string.delete_product), color = MaterialTheme.colorScheme.error) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (deleting && p != null) AlertDialog(onDismissRequest = { deleting = false }, title = { Text(resources.getString(R.string.delete_reward_title)) }, text = { Text(resources.getString(R.string.purchase_history_preserved)) }, confirmButton = { TextButton(onClick = { delete(p); close() }) { Text(resources.getString(R.string.delete)) } }, dismissButton = { TextButton(onClick = { deleting = false }) { Text(resources.getString(R.string.cancel)) } })
}

@Composable fun SettingsScreen(s: AppState, theme: (String) -> Unit, reminders: (Boolean) -> Unit, time: () -> Unit, export: () -> Unit, import: () -> Unit, manage: () -> Unit, licenses: () -> Unit) {
    val resources = LocalResources.current
    val activity = androidx.activity.compose.LocalActivity.current
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Panel {
            Text(resources.getString(R.string.language), style = MaterialTheme.typography.titleLarge)
            val languages = mapOf(
                AppLanguage.ENGLISH to R.string.language_english,
                AppLanguage.RUSSIAN to R.string.language_russian
            )
            val selected = AppLanguage.selected(LocalContext.current)
            var expanded by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(expanded, { expanded = it }) {
                OutlinedTextField(
                    value = resources.getString(languages.getValue(selected)),
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }
                )
                ExposedDropdownMenu(expanded, { expanded = false }) {
                    languages.forEach { (tag, label) ->
                        DropdownMenuItem(
                            text = { Text(resources.getString(label)) },
                            onClick = {
                                expanded = false
                                activity?.let { AppLanguage.select(it, tag) }
                            }
                        )
                    }
                }
            }
        }
        Panel {
            Text(resources.getString(R.string.mood), style = MaterialTheme.typography.titleLarge)
            listOf("light" to resources.getString(R.string.theme_light), "dark" to resources.getString(R.string.theme_dark), "tokyo" to resources.getString(R.string.theme_tokyo), "oled" to resources.getString(R.string.theme_oled), "system" to resources.getString(R.string.theme_system)).forEach { (key, title) ->
                Row(Modifier.fillMaxWidth().clickable { theme(key) }, verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = s.preferences.theme == key, onClick = { theme(key) }); Text(title) }
            }
        }
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(resources.getString(R.string.reminders), style = MaterialTheme.typography.titleMedium); Text(resources.getString(R.string.unfinished_tasks_only), style = MaterialTheme.typography.bodySmall) }; Switch(checked = s.preferences.reminders, onCheckedChange = reminders) }
            TextButton(onClick = time, enabled = s.preferences.reminders) { Text(resources.getString(R.string.reminder_time, s.preferences.hour, s.preferences.minute)) }
            Text(resources.getString(R.string.reminder_delay_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Panel {
            Text(resources.getString(R.string.your_data), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = manage) { Text(resources.getString(R.string.manage_tasks)) }
            TextButton(onClick = export) { Text(resources.getString(R.string.export_json)) }
            TextButton(onClick = import) { Text(resources.getString(R.string.import_json)) }
            Text(resources.getString(R.string.local_data_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Panel {
            Text(resources.getString(R.string.created_by), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { runCatching { uriHandler.openUri("https://openai.com") } }) { Text(resources.getString(R.string.openai_link)) }
            TextButton(onClick = { runCatching { uriHandler.openUri(REPOSITORY_URL) } }) {
                Text(resources.getString(R.string.star_link))
            }
        }
        TextButton(onClick = licenses, modifier = Modifier.fillMaxWidth()) { Text(resources.getString(R.string.about_version, BuildConfig.VERSION_NAME)) }
    }
}
