package com.habitly.app.ui

import androidx.compose.ui.platform.LocalResources

import com.habitly.app.R

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.habitly.app.domain.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable fun StreakScreen(s: AppState, today: LocalDate, busy: Boolean, claim: (Int) -> Unit) {
    val resources = LocalResources.current
    val (current, best) = Engine.streak(s, today)
    val next = Engine.MILESTONE_DAYS.firstOrNull { goal -> s.milestones.none { it.days == goal } }
    val accent = MaterialTheme.colorScheme.primary
    val dateFormat = DateTimeFormatter.ofPattern(resources.getString(R.string.achievement_date_pattern), resources.configuration.locales[0])
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(accent.copy(alpha = .19f), accent.copy(alpha = .05f)))).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.LocalFireDepartment, null, Modifier.size(42.dp), Color(0xFFF19A45))
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AnimatedContent(current, label = "streakDays") { Text(it.toString(), style = MaterialTheme.typography.displayLarge) }
                    Text(resources.dayWord(current), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
                }
                Text(resources.getString(R.string.best_streak_summary, best, resources.dayWord(best)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AcUnit, null, tint = Color(0xFF63B9E9))
                    Text(resources.getString(R.string.freeze_count, s.freezes), style = MaterialTheme.typography.labelLarge)
                }
                next?.let { goal ->
                    val progress by animateFloatAsState((current.toFloat() / goal).coerceIn(0f, 1f), label = "milestoneProgress")
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), gapSize = 0.dp, drawStopIndicator = {})
                    Text(resources.getString(R.string.next_milestone, goal, resources.dayWord(goal)), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Text(resources.getString(R.string.milestones_heading), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(resources.getString(R.string.milestone_rules), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(Engine.MILESTONE_DAYS, key = { it }) { goal ->
            val milestone = s.milestones.firstOrNull { it.days == goal }
            val claimed = milestone?.claimedDate != null
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Glyph(if (claimed) 0 else 39, if (milestone != null) accent else MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(resources.getString(R.string.day_count, goal, resources.dayWord(goal)), style = MaterialTheme.typography.titleLarge)
                        Text(resources.getString(R.string.milestone_prize, resources.xp(if (claimed) milestone!!.rewardXp else Engine.milestoneXp(goal))), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (claimed) Icon(Icons.Outlined.CheckCircle, resources.getString(R.string.reward_claimed), tint = accent)
                }
                when {
                    claimed -> Text(resources.getString(R.string.claimed_on, LocalDate.parse(milestone!!.claimedDate).format(dateFormat)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    milestone != null -> {
                        Text(resources.getString(R.string.unlocked_on, LocalDate.parse(milestone.unlockedDate).format(dateFormat)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (s.freezes == 2) Text(resources.getString(R.string.freeze_limit_hint), style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { claim(goal) }, enabled = !busy && s.freezes < 2 && today.toString() >= s.maxDate, modifier = Modifier.fillMaxWidth()) { Text(resources.getString(R.string.claim_reward)) }
                    }
                    else -> Text(resources.getString(R.string.reach_streak, goal, resources.dayWord(goal)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { Text(resources.getString(R.string.streak_rules), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
