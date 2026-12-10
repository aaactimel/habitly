@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.habitly.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.*
import com.habitly.app.domain.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable fun HomeScreen(s: AppState, today: LocalDate, busy: Boolean, complete: (String) -> Unit, edit: (Habit) -> Unit, create: () -> Unit, manage: () -> Unit, undo: (String) -> Unit, streak: () -> Unit) {
    val done = s.done(today)
    val tasks = s.habits.filter { (!it.archived || (it.autoArchivedBy != null && done.any { c -> c.id == it.autoArchivedBy })) && !it.deleted && Engine.due(it, today) }.sortedWith(compareBy<Habit> { h -> done.any { it.habitId == h.id } }.thenBy { it.order })
    val bonus = Engine.bonus(s, today)
    val haptic = LocalHapticFeedback.current
    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            val background = if (bonus) Brush.linearGradient(listOf(Color(0xFF6652BF), Color(0xFFAC71DE))) else Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary.copy(alpha = .08f)))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(background).padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ВАШ БАЛАНС", style = MaterialTheme.typography.labelMedium, color = if (bonus) Color.White.copy(alpha = .8f) else MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    if (bonus) Text("×2 до полуночи", style = MaterialTheme.typography.labelLarge, color = Color.White) else Icon(Icons.Outlined.Eco, null, tint = MaterialTheme.colorScheme.primary)
                }
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnimatedContent(s.balance, label = "balance", modifier = Modifier.weight(1f, false)) { value -> Text(xp(value), style = MaterialTheme.typography.displayLarge, fontSize = if (xp(value).length > 10) 26.sp else 38.sp, color = if (bonus) Color.White else MaterialTheme.colorScheme.onSurface, maxLines = 1) }
                    Text("XP", Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.titleMedium, color = if (bonus) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("За день: ${xp(s.dailyCredit(today))} / 1 000 XP на баланс", style = MaterialTheme.typography.bodySmall, color = if (bonus) Color.White.copy(alpha = .8f) else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Panel(Modifier.clip(RoundedCornerShape(26.dp)).clickable(onClickLabel = "Открыть серию и награды", onClick = streak)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.LocalFireDepartment, "Стрик", tint = Color(0xFFF19A45), modifier = Modifier.size(30.dp))
                    Text(" ${Engine.streak(s, today).first}", style = MaterialTheme.typography.headlineSmall)
                    Text("  ${dayWord(Engine.streak(s, today).first)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Outlined.AcUnit, "Заморозки", tint = Color(0xFF63B9E9), modifier = Modifier.size(22.dp))
                    AnimatedContent(s.freezes, label = "freezes") { Text(" $it/2", style = MaterialTheme.typography.titleMedium) }
                    Icon(Icons.Outlined.ChevronRight, null, Modifier.padding(start = 8.dp).size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val completed = tasks.count { h -> done.any { it.habitId == h.id } }
                val progress by animateFloatAsState(if (tasks.isEmpty()) 0f else completed.toFloat() / tasks.size, spring(stiffness = Spring.StiffnessLow), label = "progress")
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape), gapSize = 0.dp, drawStopIndicator = {})
                Text(if (tasks.isEmpty()) "Сегодня можно выдохнуть" else "$completed из ${tasks.size} · маленькие шаги каждый день", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (today.toString() < s.maxDate) item { Text("Дата телефона раньше ${s.maxDate}. Начисления приостановлены до этой даты.", color = MaterialTheme.colorScheme.error) }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Сегодня", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = manage) { Text("Все задачи") }
            }
        }
        if (tasks.isEmpty()) item { EmptyState("Место для хорошего", "Добавьте привычку или отдохните сегодня") }
        items(tasks, key = { it.id }) { habit ->
            val c = done.firstOrNull { it.habitId == habit.id }
            Surface(Modifier.fillMaxWidth().animateItem().clip(RoundedCornerShape(22.dp)).combinedClickable(onClick = { edit(habit) }, onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); edit(habit) }), color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(22.dp)) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.alpha(if (c == null) 1f else .55f)) { Glyph(habit.icon, Color(habit.color)) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (habit.targetCount > 0) Text("${s.completions.count { !it.voided && it.habitId == habit.id }}/${habit.targetCount} выполнений", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(habit.name, style = MaterialTheme.typography.titleMedium, color = if (c == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (c != null) (if (c.creditedXp == c.xp) "+${c.xp} XP · готово" else "${c.xp} XP · на баланс +${c.creditedXp}") else "+${Engine.projectedXp(s, habit, today)} XP", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); if (c == null) complete(habit.id) else undo(c.id) }, enabled = !busy && today.toString() >= s.maxDate) {
                        AnimatedContent(c != null, label = "completed") { checked ->
                            Icon(if (checked) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, if (checked) "Отменить выполнение ${habit.name}" else "Выполнить ${habit.name}", Modifier.size(32.dp), tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        }
        item { OutlinedButton(onClick = create, modifier = Modifier.fillMaxWidth().height(52.dp), enabled = s.habits.count { !it.archived } < 15) { Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(8.dp)); Text(if (s.habits.count { !it.archived } >= 15) "15 из 15 активных задач" else "Новая привычка") } }
    }
}

@Composable fun ShopScreen(s: AppState, today: LocalDate, buy: (Product) -> Unit, edit: (Product) -> Unit, create: () -> Unit, history: () -> Unit) {
    val freeze = Product("freeze", "Заморозка", Engine.freezePrice(today), "Сохранит стрик при пропуске. Запас: ${s.freezes}/2", 40, 0xFF63B9E9, s.started, dailyLimit = 1)
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Награда за усилия", style = MaterialTheme.typography.titleLarge); Text("${xp(s.balance)} XP доступно", color = MaterialTheme.colorScheme.onSurfaceVariant) }; IconButton(onClick = history) { Icon(Icons.Outlined.History, "История покупок и XP") } } }
        items(listOf(freeze) + s.products.filterNot { it.archived }, key = { it.id }) { p ->
            Surface(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).combinedClickable(onClick = { buy(p) }, onLongClick = { if (p.id != "freeze") edit(p) }), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Glyph(p.icon, Color(p.color), 52.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        if (p.id == "freeze" && p.price == 3750L) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text("5000", textDecoration = TextDecoration.LineThrough, style = MaterialTheme.typography.bodySmall); Text("−25%", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium) }
                        Text("${xp(p.price)} XP", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (p.dailyLimit == 0) "Без дневного лимита" else "Сегодня: ${s.purchasesToday(p.id, today)}/${p.dailyLimit}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (p.id == "freeze") Text("${s.freezes}/2 в запасе", style = MaterialTheme.typography.bodySmall)
                    }
                    if (p.id != "freeze") IconButton(onClick = { edit(p) }) { Icon(Icons.Outlined.Edit, "Изменить ${p.name}", Modifier.size(20.dp)) }
                }
            }
        }
        item { OutlinedButton(onClick = create, enabled = s.products.count { !it.archived } < 29, modifier = Modifier.fillMaxWidth().height(52.dp)) { Icon(Icons.Outlined.Add, null); Text("  Своя награда") } }
        if (s.products.any { it.archived }) {
            item { Text("Архив", style = MaterialTheme.typography.titleLarge) }
            items(s.products.filter { it.archived }, key = { "arch${it.id}" }) { p -> TextButton(onClick = { edit(p) }) { Text(p.name + " · восстановить") } }
        }
    }
}

@Composable fun ManageScreen(s: AppState, edit: (Habit) -> Unit, archive: (Habit, Boolean) -> Unit, move: (Habit, Int) -> Unit, create: () -> Unit, delete: (Habit) -> Unit) {
    var deleting by remember { mutableStateOf<Habit?>(null) }
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("${s.habits.count { !it.archived }}/15 активных", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(s.habits.filterNot { it.deleted }.sortedWith(compareBy<Habit> { it.archived }.thenBy { it.order }), key = { it.id }) { h ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) { Glyph(h.icon, Color(h.color)); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(h.name, style = MaterialTheme.typography.titleMedium); Text(if (h.archived) "В архиве" else if (h.targetCount > 0) "${s.completions.count { !it.voided && it.habitId == h.id }}/${h.targetCount} выполнений · ${h.reward} XP" else "Каждые ${h.schedules.last().every} дн. · ${h.reward} XP", style = MaterialTheme.typography.bodySmall) }; IconButton(onClick = { edit(h) }) { Icon(Icons.Outlined.Edit, "Редактировать") } }
                Row { if (!h.archived) { IconButton(onClick = { move(h, -1) }) { Icon(Icons.Outlined.ArrowUpward, "Выше") }; IconButton(onClick = { move(h, 1) }) { Icon(Icons.Outlined.ArrowDownward, "Ниже") } }; Spacer(Modifier.weight(1f)); TextButton(onClick = { archive(h, !h.archived) }) { Text(if (h.archived) "Восстановить" else "В архив") }; IconButton(onClick = { deleting = h }) { Icon(Icons.Outlined.DeleteOutline, "Удалить ${h.name}", tint = MaterialTheme.colorScheme.error) } }
            }
        }
        item { OutlinedButton(onClick = create, enabled = s.habits.count { !it.archived } < 15, modifier = Modifier.fillMaxWidth()) { Text("Добавить привычку") } }
    }
    deleting?.let { h -> DeleteHabitDialog(h, { deleting = null }, { delete(h); deleting = null }) }
}

@Composable fun HistoryScreen(s: AppState) {
    var ledger by remember { mutableStateOf(false) }
    val format = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.forLanguageTag("ru"))
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { FilterChip(selected = !ledger, onClick = { ledger = false }, label = { Text("Покупки") }); FilterChip(selected = ledger, onClick = { ledger = true }, label = { Text("Все операции") }) } }
        if (ledger) {
            items(s.ledger.asReversed(), key = { it.id }) { tx ->
                val name = when (tx.kind) { "pomodoro" -> "Помодоро · рабочий цикл"; "milestone" -> "Веха серии · ${tx.ref.substringAfter(':')} дн."; "purchase" -> s.purchases.firstOrNull { it.id == tx.ref }?.name; else -> s.completions.firstOrNull { it.id == tx.ref }?.name }
                Panel { Text(name ?: "Операция", style = MaterialTheme.typography.titleMedium); Text("${if (tx.amount > 0) "+" else ""}${xp(tx.amount)} XP · ${if (tx.kind == "undo") "отмена · " else ""}${Instant.ofEpochMilli(tx.time).atZone(ZoneId.systemDefault()).format(format)}", style = MaterialTheme.typography.bodySmall) }
            }
        } else {
            if (s.purchases.isEmpty()) item { EmptyState("Награды впереди", "Ваши покупки появятся здесь", Icons.Outlined.CardGiftcard) }
            items(s.purchases.asReversed(), key = { it.id }) { p -> Panel { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Glyph(p.icon, Color(p.color)); Column(Modifier.weight(1f)) { Text(p.name, style = MaterialTheme.typography.titleMedium); Text(Instant.ofEpochMilli(p.time).atZone(ZoneId.systemDefault()).format(format), style = MaterialTheme.typography.bodySmall) }; Text("−${xp(p.price)}", style = MaterialTheme.typography.labelLarge) } } }
        }
    }
}
