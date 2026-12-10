package com.habitly.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.habitly.app.domain.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val ru = Locale.forLanguageTag("ru")
@Composable fun CalendarScreen(s: AppState, today: LocalDate) {
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selected by remember { mutableStateOf(today) }
    val accent = MaterialTheme.colorScheme.primary
    val done = s.done(selected)
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Panel {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { month = month.minusMonths(1) }, enabled = month.year > 2000) { Icon(Icons.Outlined.ChevronLeft, "Предыдущий месяц") }
                    Text(month.atDay(1).format(DateTimeFormatter.ofPattern("LLLL yyyy", ru)).replaceFirstChar { it.titlecase(ru) }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    IconButton(onClick = { month = month.plusMonths(1) }, enabled = month.year < 2200) { Icon(Icons.Outlined.ChevronRight, "Следующий месяц") }
                }
                Row { listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                val offset = month.atDay(1).dayOfWeek.value - 1
                val rows = (offset + month.lengthOfMonth() + 6) / 7
                repeat(rows) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        repeat(7) { col ->
                            val n = row * 7 + col - offset + 1
                            if (n !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f).aspectRatio(1f)) else {
                                val date = month.atDay(n); val value = s.xp(date)
                                val level = when { value == 0L -> 0; value < 250 -> 1; value < 500 -> 2; value < 1000 -> 3; else -> 4 }
                                val fill = if (level == 0) MaterialTheme.colorScheme.background else accent.copy(alpha = listOf(0f, .2f, .4f, .65f, 1f)[level])
                                Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(fill).border(if (selected == date || date == today) 2.dp else 0.dp, if (selected == date) MaterialTheme.colorScheme.onSurface else if (date == today) accent else Color.Transparent, RoundedCornerShape(10.dp)).clickable { selected = date }.semantics { contentDescription = "$date, $value XP" }, contentAlignment = Alignment.Center) {
                                    Text("$n", style = MaterialTheme.typography.labelMedium, color = if (date > today) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .35f) else if (level == 4) Color(0xFF173009) else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("0", style = MaterialTheme.typography.labelSmall)
                    listOf(.05f, .2f, .4f, .65f, 1f).forEach { alpha -> Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(accent.copy(alpha = alpha))) }
                    Text("1 000+ XP", style = MaterialTheme.typography.labelSmall)
                }
                Text("Постоянная шкала: 0 · 1–249 · 250–499 · 500–999 · 1 000+ XP", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Panel {
                Text(selected.format(DateTimeFormatter.ofPattern("d MMMM", ru)), style = MaterialTheme.typography.titleLarge)
                Text("${xp(s.xp(selected))} XP · ${done.size} выполнено", style = MaterialTheme.typography.titleMedium)
                if (s.days.any { it.date == selected.toString() && it.frozen }) Text("❄ Стрик сохранён заморозкой", color = Color(0xFF63B9E9))
                if (selected.toString() in s.bonusDates) Text("×2 · в этот день выпал бонус", color = MaterialTheme.colorScheme.secondary)
                if (done.isEmpty()) Text(if (selected > today) "Всё ещё впереди" else "Нет выполненных задач", color = MaterialTheme.colorScheme.onSurfaceVariant)
                done.forEach { c -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Glyph(c.icon, Color(c.color), 36.dp); Text(c.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text("+${c.xp}", style = MaterialTheme.typography.labelLarge) } }
                s.timerRewards.filter { it.date == selected.toString() }.forEach { r -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Glyph(37, accent, 36.dp); Text("Помодоро · цикл ${r.cycle}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text("+${r.xp}", style = MaterialTheme.typography.labelLarge) } }
                s.milestones.filter { it.claimedDate == selected.toString() }.forEach { m -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Glyph(39, accent, 36.dp); Text("Веха серии · ${m.days} ${dayWord(m.days)}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text("+${xp(m.rewardXp)}", style = MaterialTheme.typography.labelLarge) } }
            }
        }
    }
}

@Composable fun StatsScreen(s: AppState, today: LocalDate, streak: () -> Unit) {
    val dates = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val values = dates.map { s.xp(it) }
    val achievements = listOf("first" to "Первый шаг", "xp1000" to "Первая тысяча XP", "xp10000" to "10 000 XP", "purchase" to "Первая награда")
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Сегодня" to s.xp(today), "7 дней" to values.sum(), "Всего" to s.earned).forEach { (label, value) ->
                    Surface(Modifier.weight(1f), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(xp(value), style = MaterialTheme.typography.titleMedium, fontFamily = HeadFont, fontSize = if (xp(value).length > 7) 11.sp else 16.sp); Text("XP", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                    }
                }
            }
        }
        item { Text("Статистика включает весь опыт, в том числе сверх дневного лимита баланса.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { Panel { Text("Ваш ритм", style = MaterialTheme.typography.titleLarge); XpChart(dates, values) } }
        item {
            Panel {
                val best = Engine.streak(s, today).second
                val metrics = listOf("Среднее за день" to "${xp(values.sum() / 7)} XP", "Выполнено за неделю" to dates.sumOf { s.done(it).size }.toString(), "Лучший стрик" to "$best ${dayWord(best)}", "Баланс" to "${xp(s.balance)} XP", "Потрачено" to "${xp(s.spent)} XP", "Покупок" to s.purchases.size.toString())
                metrics.forEach { (label, value) -> Row(Modifier.fillMaxWidth()) { Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(value, style = MaterialTheme.typography.labelLarge) } }
            }
        }
        item { OutlinedButton(onClick = streak, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.LocalFireDepartment, null); Text("  Серия и награды за вехи") } }
        item { Text("Маленькие победы", style = MaterialTheme.typography.headlineSmall) }
        items(achievements, key = { it.first }) { (key, label) ->
            val achieved = s.achievements.firstOrNull { it.key == key }
            Panel { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) { Glyph(if (key.startsWith("streak")) 41 else 39, if (achieved != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant); Column(Modifier.weight(1f)) { Text(label, style = MaterialTheme.typography.titleMedium); Text(achieved?.let { LocalDate.parse(it.date).format(DateTimeFormatter.ofPattern("d MMM yyyy", ru)) } ?: "Ещё впереди", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }; if (achieved != null) Icon(Icons.Outlined.Check, "Получено", tint = MaterialTheme.colorScheme.primary) } }
        }
    }
}

@Composable private fun XpChart(dates: List<LocalDate>, values: List<Long>) {
    var selected by remember { mutableIntStateOf(6) }
    val accent = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val progress = remember { Animatable(0f) }
    LaunchedEffect(values) { progress.snapTo(0f); progress.animateTo(1f, tween(650)) }
    Text("${dates[selected].format(DateTimeFormatter.ofPattern("d MMM", ru))} · ${xp(values[selected])} XP", style = MaterialTheme.typography.titleMedium, color = accent)
    Canvas(Modifier.fillMaxWidth().height(180.dp).semantics { contentDescription = dates.zip(values).joinToString { "${it.first}: ${it.second} XP" } }.pointerInput(values) { detectTapGestures { offset -> selected = ((offset.x - 12.dp.toPx()) / (size.width - 24.dp.toPx()) * 6).roundToInt().coerceIn(0, 6) } }) {
        val left = 12.dp.toPx(); val bottom = size.height - 12.dp.toPx(); val width = size.width - left * 2
        val max = values.max().coerceAtLeast(1).toFloat()
        repeat(4) { i -> val y = 12.dp.toPx() + (bottom - 12.dp.toPx()) * i / 3; drawLine(grid, Offset(left, y), Offset(size.width - left, y), 1.dp.toPx()) }
        val points = values.mapIndexed { i, v -> Offset(left + i * width / 6, bottom - (bottom - 12.dp.toPx()) * v / max * progress.value) }
        val path = Path().apply { moveTo(points[0].x, points[0].y); for (i in 1..6) { val a = points[i - 1]; val b = points[i]; val mid = (a.x + b.x) / 2; cubicTo(mid, a.y, mid, b.y, b.x, b.y) } }
        val fill = Path().apply { addPath(path); lineTo(points.last().x, bottom); lineTo(points.first().x, bottom); close() }
        drawPath(fill, Brush.verticalGradient(listOf(accent.copy(alpha = .25f), accent.copy(alpha = .01f))))
        drawPath(path, accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        points.forEachIndexed { i, p -> drawCircle(accent, if (i == selected) 6.dp.toPx() else 3.dp.toPx(), p) }
        drawCircle(Color.White, 2.5.dp.toPx(), points[selected])
    }
    Row(Modifier.fillMaxWidth()) { dates.forEachIndexed { i, d -> TextButton(onClick = { selected = i }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text(d.format(DateTimeFormatter.ofPattern("EE", ru)), fontSize = 11.sp, color = if (selected == i) accent else MaterialTheme.colorScheme.onSurfaceVariant) } } }
}
