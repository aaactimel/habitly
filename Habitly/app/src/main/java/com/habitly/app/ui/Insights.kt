package com.habitly.app.ui

import androidx.compose.ui.platform.LocalResources

import com.habitly.app.R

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
import kotlin.math.roundToInt

@Composable fun CalendarScreen(s: AppState, today: LocalDate) {
    val resources = LocalResources.current
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selected by remember { mutableStateOf(today) }
    val accent = MaterialTheme.colorScheme.primary
    val done = s.done(selected)
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Panel {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { month = month.minusMonths(1) }, enabled = month.year > 2000) { Icon(Icons.Outlined.ChevronLeft, resources.getString(R.string.previous_month)) }
                    Text(month.atDay(1).format(DateTimeFormatter.ofPattern(resources.getString(R.string.calendar_month_pattern), resources.configuration.locales[0])).replaceFirstChar { it.titlecase(resources.configuration.locales[0]) }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    IconButton(onClick = { month = month.plusMonths(1) }, enabled = month.year < 2200) { Icon(Icons.Outlined.ChevronRight, resources.getString(R.string.next_month)) }
                }
                Row { listOf(resources.getString(R.string.monday_short), resources.getString(R.string.tuesday_short), resources.getString(R.string.wednesday_short), resources.getString(R.string.thursday_short), resources.getString(R.string.friday_short), resources.getString(R.string.saturday_short), resources.getString(R.string.sunday_short)).forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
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
                                Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(fill).border(if (selected == date || date == today) 2.dp else 0.dp, if (selected == date) MaterialTheme.colorScheme.onSurface else if (date == today) accent else Color.Transparent, RoundedCornerShape(10.dp)).clickable { selected = date }.semantics { contentDescription = resources.getString(R.string.calendar_cell, date, value) }, contentAlignment = Alignment.Center) {
                                    Text(n.toString(), style = MaterialTheme.typography.labelMedium, color = if (date > today) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .35f) else if (level == 4) Color(0xFF173009) else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(0.toString(), style = MaterialTheme.typography.labelSmall)
                    listOf(.05f, .2f, .4f, .65f, 1f).forEach { alpha -> Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(accent.copy(alpha = alpha))) }
                    Text(resources.getString(R.string.heatmap_max), style = MaterialTheme.typography.labelSmall)
                }
                Text(resources.getString(R.string.heatmap_scale), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Panel {
                Text(selected.format(DateTimeFormatter.ofPattern(resources.getString(R.string.calendar_day_pattern), resources.configuration.locales[0])), style = MaterialTheme.typography.titleLarge)
                Text(resources.getString(R.string.day_summary, resources.xp(s.xp(selected)), done.size), style = MaterialTheme.typography.titleMedium)
                if (s.days.any { it.date == selected.toString() && it.frozen }) Text(resources.getString(R.string.day_frozen), color = Color(0xFF63B9E9))
                if (selected.toString() in s.bonusDates) Text(resources.getString(R.string.day_bonus), color = MaterialTheme.colorScheme.secondary)
                if (done.isEmpty()) Text(if (selected > today) resources.getString(R.string.future_day) else resources.getString(R.string.empty_day), color = MaterialTheme.colorScheme.onSurfaceVariant)
                done.forEach { c -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Glyph(c.icon, Color(c.color), 36.dp); Text(c.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text(resources.getString(R.string.positive_amount, resources.xp(c.xp)), style = MaterialTheme.typography.labelLarge) } }
                s.timerRewards.filter { it.date == selected.toString() }.forEach { r -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Glyph(37, accent, 36.dp); Text(resources.getString(R.string.pomodoro_cycle, r.cycle), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text(resources.getString(R.string.positive_amount, resources.xp(r.xp)), style = MaterialTheme.typography.labelLarge) } }
                s.milestones.filter { it.claimedDate == selected.toString() }.forEach { m -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Glyph(39, accent, 36.dp); Text(resources.getString(R.string.streak_milestone, m.days, resources.dayWord(m.days)), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text(resources.getString(R.string.positive_amount, resources.xp(m.rewardXp)), style = MaterialTheme.typography.labelLarge) } }
            }
        }
    }
}

@Composable fun StatsScreen(s: AppState, today: LocalDate, streak: () -> Unit) {
    val resources = LocalResources.current
    val dates = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val values = dates.map { s.xp(it) }
    val achievements = listOf("first" to resources.getString(R.string.first_step), "xp1000" to resources.getString(R.string.first_thousand), "xp10000" to resources.getString(R.string.ten_thousand), "purchase" to resources.getString(R.string.first_reward))
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(resources.getString(R.string.today) to s.xp(today), resources.getString(R.string.seven_days) to values.sum(), resources.getString(R.string.total) to s.earned).forEach { (label, value) ->
                    Surface(Modifier.weight(1f), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(resources.xp(value), style = MaterialTheme.typography.titleMedium, fontFamily = HeadFont, fontSize = if (resources.xp(value).length > 7) 11.sp else 16.sp); Text(resources.getString(R.string.xp_unit), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                    }
                }
            }
        }
        item { Text(resources.getString(R.string.stats_limit_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { Panel { Text(resources.getString(R.string.your_rhythm), style = MaterialTheme.typography.titleLarge); XpChart(dates, values) } }
        item {
            Panel {
                val best = Engine.streak(s, today).second
                val metrics = listOf(resources.getString(R.string.daily_average) to resources.getString(R.string.xp_amount, resources.xp(values.sum() / 7)), resources.getString(R.string.weekly_completions) to dates.sumOf { s.done(it).size }.toString(), resources.getString(R.string.best_streak) to resources.getString(R.string.day_count, best, resources.dayWord(best)), resources.getString(R.string.balance) to resources.getString(R.string.xp_amount, resources.xp(s.balance)), resources.getString(R.string.spent) to resources.getString(R.string.xp_amount, resources.xp(s.spent)), resources.getString(R.string.purchase_count) to s.purchases.size.toString())
                metrics.forEach { (label, value) -> Row(Modifier.fillMaxWidth()) { Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(value, style = MaterialTheme.typography.labelLarge) } }
            }
        }
        item { OutlinedButton(onClick = streak, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.LocalFireDepartment, null); Text(resources.getString(R.string.view_milestones)) } }
        item { Text(resources.getString(R.string.small_victories), style = MaterialTheme.typography.headlineSmall) }
        items(achievements, key = { it.first }) { (key, label) ->
            val achieved = s.achievements.firstOrNull { it.key == key }
            Panel { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) { Glyph(if (key.startsWith("streak")) 41 else 39, if (achieved != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant); Column(Modifier.weight(1f)) { Text(label, style = MaterialTheme.typography.titleMedium); Text(achieved?.let { LocalDate.parse(it.date).format(DateTimeFormatter.ofPattern(resources.getString(R.string.achievement_date_pattern), resources.configuration.locales[0])) } ?: resources.getString(R.string.still_ahead), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }; if (achieved != null) Icon(Icons.Outlined.Check, resources.getString(R.string.received), tint = MaterialTheme.colorScheme.primary) } }
        }
    }
}

@Composable private fun XpChart(dates: List<LocalDate>, values: List<Long>) {
    val resources = LocalResources.current
    var selected by remember { mutableIntStateOf(6) }
    val accent = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val progress = remember { Animatable(0f) }
    LaunchedEffect(values) { progress.snapTo(0f); progress.animateTo(1f, tween(650)) }
    Text(resources.getString(R.string.chart_point, dates[selected].format(DateTimeFormatter.ofPattern(resources.getString(R.string.chart_date_pattern), resources.configuration.locales[0])), resources.xp(values[selected])), style = MaterialTheme.typography.titleMedium, color = accent)
    Canvas(Modifier.fillMaxWidth().height(180.dp).semantics { contentDescription = dates.zip(values).joinToString { resources.getString(R.string.chart_accessibility, it.first, it.second) } }.pointerInput(values) { detectTapGestures { offset -> selected = ((offset.x - 12.dp.toPx()) / (size.width - 24.dp.toPx()) * 6).roundToInt().coerceIn(0, 6) } }) {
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
    Row(Modifier.fillMaxWidth()) { dates.forEachIndexed { i, d -> TextButton(onClick = { selected = i }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text(d.format(DateTimeFormatter.ofPattern(resources.getString(R.string.weekday_pattern), resources.configuration.locales[0])), fontSize = 11.sp, color = if (selected == i) accent else MaterialTheme.colorScheme.onSurfaceVariant) } } }
}
