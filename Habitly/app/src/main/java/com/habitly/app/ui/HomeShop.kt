@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.habitly.app.ui

import androidx.compose.ui.platform.LocalResources

import com.habitly.app.R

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

@Composable fun HomeScreen(s: AppState, today: LocalDate, busy: Boolean, complete: (String) -> Unit, edit: (Habit) -> Unit, create: () -> Unit, manage: () -> Unit, undo: (String) -> Unit, streak: () -> Unit) {
    val resources = LocalResources.current
    val done = s.done(today)
    val tasks = s.habits.filter { (!it.archived || (it.autoArchivedBy != null && done.any { c -> c.id == it.autoArchivedBy })) && !it.deleted && Engine.due(it, today) }.sortedWith(compareBy<Habit> { h -> done.any { it.habitId == h.id } }.thenBy { it.order })
    val bonus = Engine.bonus(s, today)
    val haptic = LocalHapticFeedback.current
    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            val background = if (bonus) Brush.linearGradient(listOf(Color(0xFF6652BF), Color(0xFFAC71DE))) else Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary.copy(alpha = .08f)))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(background).padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(resources.getString(R.string.balance_heading), style = MaterialTheme.typography.labelMedium, color = if (bonus) Color.White.copy(alpha = .8f) else MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    if (bonus) Text(resources.getString(R.string.double_until_midnight), style = MaterialTheme.typography.labelLarge, color = Color.White) else Icon(Icons.Outlined.Eco, null, tint = MaterialTheme.colorScheme.primary)
                }
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnimatedContent(s.balance, label = "balance", modifier = Modifier.weight(1f, false)) { value -> Text(resources.xp(value), style = MaterialTheme.typography.displayLarge, fontSize = if (resources.xp(value).length > 10) 26.sp else 38.sp, color = if (bonus) Color.White else MaterialTheme.colorScheme.onSurface, maxLines = 1) }
                    Text(resources.getString(R.string.xp_unit), Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.titleMedium, color = if (bonus) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(resources.getString(R.string.daily_credit, resources.xp(s.dailyCredit(today))), style = MaterialTheme.typography.bodySmall, color = if (bonus) Color.White.copy(alpha = .8f) else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Panel(Modifier.clip(RoundedCornerShape(26.dp)).clickable(onClickLabel = resources.getString(R.string.open_streak), onClick = streak)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.LocalFireDepartment, resources.getString(R.string.streak_label), tint = Color(0xFFF19A45), modifier = Modifier.size(30.dp))
                    Text(resources.getString(R.string.leading_count, Engine.streak(s, today).first), style = MaterialTheme.typography.headlineSmall)
                    Text(resources.getString(R.string.leading_day_word, resources.dayWord(Engine.streak(s, today).first)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Outlined.AcUnit, resources.getString(R.string.freezes), tint = Color(0xFF63B9E9), modifier = Modifier.size(22.dp))
                    AnimatedContent(s.freezes, label = "freezes") { Text(resources.getString(R.string.freeze_stock, it), style = MaterialTheme.typography.titleMedium) }
                    Icon(Icons.Outlined.ChevronRight, null, Modifier.padding(start = 8.dp).size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val completed = tasks.count { h -> done.any { it.habitId == h.id } }
                val progress by animateFloatAsState(if (tasks.isEmpty()) 0f else completed.toFloat() / tasks.size, spring(stiffness = Spring.StiffnessLow), label = "progress")
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape), gapSize = 0.dp, drawStopIndicator = {})
                Text(if (tasks.isEmpty()) resources.getString(R.string.rest_day) else resources.getString(R.string.daily_progress, completed, tasks.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (today.toString() < s.maxDate) item { Text(resources.getString(R.string.date_before_history, s.maxDate), color = MaterialTheme.colorScheme.error) }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(resources.getString(R.string.today), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = manage) { Text(resources.getString(R.string.all_tasks)) }
            }
        }
        if (tasks.isEmpty()) item { EmptyState(resources.getString(R.string.empty_home_title), resources.getString(R.string.empty_home_hint)) }
        items(tasks, key = { it.id }) { habit ->
            val c = done.firstOrNull { it.habitId == habit.id }
            Surface(Modifier.fillMaxWidth().animateItem().clip(RoundedCornerShape(22.dp)).combinedClickable(onClick = { edit(habit) }, onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); edit(habit) }), color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(22.dp)) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.alpha(if (c == null) 1f else .55f)) { Glyph(habit.icon, Color(habit.color)) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (habit.targetCount > 0) Text(resources.getString(R.string.completions_count, s.completions.count { !it.voided && it.habitId == habit.id }, habit.targetCount), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(habit.name, style = MaterialTheme.typography.titleMedium, color = if (c == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (c != null) (if (c.creditedXp == c.xp) resources.getString(R.string.completed_xp, c.xp) else resources.getString(R.string.credited_xp, c.xp, c.creditedXp)) else resources.getString(R.string.xp_gain, Engine.projectedXp(s, habit, today)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); if (c == null) complete(habit.id) else undo(c.id) }, enabled = !busy && today.toString() >= s.maxDate) {
                        AnimatedContent(c != null, label = "completed") { checked ->
                            Icon(if (checked) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, if (checked) resources.getString(R.string.undo_named_task, habit.name) else resources.getString(R.string.complete_named_task, habit.name), Modifier.size(32.dp), tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        }
        item { OutlinedButton(onClick = create, modifier = Modifier.fillMaxWidth().height(52.dp), enabled = s.habits.count { !it.archived } < 15) { Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(8.dp)); Text(if (s.habits.count { !it.archived } >= 15) resources.getString(R.string.active_slots_full) else resources.getString(R.string.new_habit)) } }
    }
}

@Composable fun ShopScreen(s: AppState, today: LocalDate, buy: (Product) -> Unit, edit: (Product) -> Unit, create: () -> Unit, history: () -> Unit) {
    val resources = LocalResources.current
    val freeze = Product("freeze", resources.getString(R.string.freeze), Engine.freezePrice(today), resources.getString(R.string.freeze_description, s.freezes), 40, 0xFF63B9E9, s.started, dailyLimit = 1)
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(resources.getString(R.string.shop_heading), style = MaterialTheme.typography.titleLarge); Text(resources.getString(R.string.xp_available, resources.xp(s.balance)), color = MaterialTheme.colorScheme.onSurfaceVariant) }; IconButton(onClick = history) { Icon(Icons.Outlined.History, resources.getString(R.string.purchase_history)) } } }
        items(listOf(freeze) + s.products.filterNot { it.archived }, key = { it.id }) { p ->
            Surface(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).combinedClickable(onClick = { buy(p) }, onLongClick = { if (p.id != "freeze") edit(p) }), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Glyph(p.icon, Color(p.color), 52.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        if (p.id == "freeze" && p.price == 3750L) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text(resources.getString(R.string.freeze_regular_price), textDecoration = TextDecoration.LineThrough, style = MaterialTheme.typography.bodySmall); Text(resources.getString(R.string.freeze_discount), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium) }
                        Text(resources.getString(R.string.xp_amount, resources.xp(p.price)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (p.dailyLimit == 0) resources.getString(R.string.unlimited_per_day) else resources.getString(R.string.today_count, s.purchasesToday(p.id, today), p.dailyLimit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (p.id == "freeze") Text(resources.getString(R.string.freeze_inventory, s.freezes), style = MaterialTheme.typography.bodySmall)
                    }
                    if (p.id != "freeze") IconButton(onClick = { edit(p) }) { Icon(Icons.Outlined.Edit, resources.getString(R.string.edit_named_product, p.name), Modifier.size(20.dp)) }
                }
            }
        }
        item { OutlinedButton(onClick = create, enabled = s.products.count { !it.archived } < 29, modifier = Modifier.fillMaxWidth().height(52.dp)) { Icon(Icons.Outlined.Add, null); Text(resources.getString(R.string.add_custom_reward)) } }
        if (s.products.any { it.archived }) {
            item { Text(resources.getString(R.string.archive), style = MaterialTheme.typography.titleLarge) }
            items(s.products.filter { it.archived }, key = { "arch${it.id}" }) { p -> TextButton(onClick = { edit(p) }) { Text(p.name + resources.getString(R.string.restore_suffix)) } }
        }
    }
}

@Composable fun ManageScreen(s: AppState, edit: (Habit) -> Unit, archive: (Habit, Boolean) -> Unit, move: (Habit, Int) -> Unit, create: () -> Unit, delete: (Habit) -> Unit) {
    val resources = LocalResources.current
    var deleting by remember { mutableStateOf<Habit?>(null) }
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text(resources.getString(R.string.active_task_count, s.habits.count { !it.archived }), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(s.habits.filterNot { it.deleted }.sortedWith(compareBy<Habit> { it.archived }.thenBy { it.order }), key = { it.id }) { h ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) { Glyph(h.icon, Color(h.color)); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(h.name, style = MaterialTheme.typography.titleMedium); Text(if (h.archived) resources.getString(R.string.archived) else if (h.targetCount > 0) resources.getString(R.string.finite_task_summary, s.completions.count { !it.voided && it.habitId == h.id }, h.targetCount, h.reward) else resources.getString(R.string.repeating_task_summary, h.schedules.last().every, h.reward), style = MaterialTheme.typography.bodySmall) }; IconButton(onClick = { edit(h) }) { Icon(Icons.Outlined.Edit, resources.getString(R.string.edit)) } }
                Row { if (!h.archived) { IconButton(onClick = { move(h, -1) }) { Icon(Icons.Outlined.ArrowUpward, resources.getString(R.string.move_up)) }; IconButton(onClick = { move(h, 1) }) { Icon(Icons.Outlined.ArrowDownward, resources.getString(R.string.move_down)) } }; Spacer(Modifier.weight(1f)); TextButton(onClick = { archive(h, !h.archived) }) { Text(if (h.archived) resources.getString(R.string.restore) else resources.getString(R.string.archive_action)) }; IconButton(onClick = { deleting = h }) { Icon(Icons.Outlined.DeleteOutline, resources.getString(R.string.delete_named_task, h.name), tint = MaterialTheme.colorScheme.error) } }
            }
        }
        item { OutlinedButton(onClick = create, enabled = s.habits.count { !it.archived } < 15, modifier = Modifier.fillMaxWidth()) { Text(resources.getString(R.string.add_habit)) } }
    }
    deleting?.let { h -> DeleteHabitDialog(h, { deleting = null }, { delete(h); deleting = null }) }
}

@Composable fun HistoryScreen(s: AppState) {
    val resources = LocalResources.current
    var ledger by remember { mutableStateOf(false) }
    val format = DateTimeFormatter.ofPattern(resources.getString(R.string.history_date_pattern), resources.configuration.locales[0])
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { FilterChip(selected = !ledger, onClick = { ledger = false }, label = { Text(resources.getString(R.string.purchases)) }); FilterChip(selected = ledger, onClick = { ledger = true }, label = { Text(resources.getString(R.string.all_transactions)) }) } }
        if (ledger) {
            items(s.ledger.asReversed(), key = { it.id }) { tx ->
                val name = when (tx.kind) { "pomodoro" -> resources.getString(R.string.pomodoro_work_cycle); "milestone" -> resources.getString(R.string.milestone_history, tx.ref.substringAfter(':')); "purchase" -> s.purchases.firstOrNull { it.id == tx.ref }?.let { if (it.productId == "freeze") resources.getString(R.string.freeze) else it.name }; else -> s.completions.firstOrNull { it.id == tx.ref }?.name }
                Panel { Text(name ?: resources.getString(R.string.transaction), style = MaterialTheme.typography.titleMedium); Text(resources.getString(R.string.transaction_summary, if (tx.amount > 0) resources.getString(R.string.positive_sign) else "", resources.xp(tx.amount), if (tx.kind == "undo") resources.getString(R.string.undo_prefix) else "", Instant.ofEpochMilli(tx.time).atZone(ZoneId.systemDefault()).format(format)), style = MaterialTheme.typography.bodySmall) }
            }
        } else {
            if (s.purchases.isEmpty()) item { EmptyState(resources.getString(R.string.future_rewards), resources.getString(R.string.purchases_placeholder), Icons.Outlined.CardGiftcard) }
            items(s.purchases.asReversed(), key = { it.id }) { p -> Panel { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Glyph(p.icon, Color(p.color)); Column(Modifier.weight(1f)) { Text(if (p.productId == "freeze") resources.getString(R.string.freeze) else p.name, style = MaterialTheme.typography.titleMedium); Text(Instant.ofEpochMilli(p.time).atZone(ZoneId.systemDefault()).format(format), style = MaterialTheme.typography.bodySmall) }; Text(resources.getString(R.string.negative_amount, resources.xp(p.price)), style = MaterialTheme.typography.labelLarge) } } }
        }
    }
}
