package com.habitly.app.domain

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()
@Serializable data class Schedule(val effective: String, val start: String, val every: Int, val enabled: Boolean = true)
@Serializable data class Habit(
    val id: String = newId(), val name: String, val icon: Int = 0, val color: Long = 0xFF58CC02,
    val reward: Int = 50, val created: String, val schedules: List<Schedule>,
    val archived: Boolean = false, val order: Int = 0, val deleted: Boolean = false, val targetCount: Int = 0, val autoArchivedBy: String? = null
)
@Serializable data class Completion(
    val id: String = newId(), val habitId: String, val date: String, val time: Long,
    val name: String, val icon: Int, val color: Long, val base: Int, val xp: Long,
    val voided: Boolean = false, val creditedXp: Long = xp, val limitApplied: Boolean = false, val rateBps: Int? = null, val doubleXp: Boolean = false, val finite: Boolean = false
)
@Serializable data class Ledger(val id: String = newId(), val ref: String, val kind: String, val amount: Long, val date: String, val time: Long)
@Serializable data class Product(
    val id: String = newId(), val name: String, val price: Long, val description: String = "",
    val icon: Int = 0, val color: Long = 0xFF58CC02, val created: String, val archived: Boolean = false, val dailyLimit: Int = 0
)
@Serializable data class Purchase(
    val id: String, val productId: String, val name: String, val icon: Int, val color: Long,
    val price: Long, val date: String, val time: Long, val dailyLimit: Int = 0
)
@Serializable data class Day(val date: String, val active: Boolean, val scheduled: Boolean, val frozen: Boolean)
@Serializable data class FreezeEvent(val id: String, val date: String, val delta: Int, val reason: String)
@Serializable data class Achievement(val key: String, val date: String)
@Serializable data class Milestone(val days: Int, val unlockedDate: String, val claimedDate: String? = null, val claimedTime: Long? = null, val rewardXp: Long = 5000L)
@Serializable data class Preferences(val theme: String = "light", val reminders: Boolean = false, val hour: Int = 20, val minute: Int = 0)
@Serializable data class TimerReward(val id: String, val sessionId: String, val cycle: Int, val ordinal: Int,
    val date: String, val time: Long, val base: Int, val xp: Long, val creditedXp: Long, val rateBps: Int)
@Serializable data class AppState(
    val formatVersion: Int = 4, val started: String, val maxDate: String, val processedThrough: String,
    val freezes: Int = 1, val nextGrant: String,
    val habits: List<Habit> = emptyList(), val completions: List<Completion> = emptyList(),
    val ledger: List<Ledger> = emptyList(), val products: List<Product> = emptyList(),
    val purchases: List<Purchase> = emptyList(), val days: List<Day> = emptyList(),
    val freezeEvents: List<FreezeEvent> = emptyList(), val bonusDates: Set<String> = emptySet(),
    val trials: Set<String> = emptySet(), val celebrated: Set<String> = emptySet(),
    val achievements: List<Achievement> = emptyList(), val preferences: Preferences = Preferences(),
    val lastReminder: String? = null, val milestones: List<Milestone> = emptyList(), val pomodoro: Pomodoro = Pomodoro(),
    val timerRewards: List<TimerReward> = emptyList(), val rateStarted: String = maxDate
) {
    val earned: Long get() = completions.filterNot { it.voided }.sumOf { it.xp } + timerRewards.sumOf { it.xp } + milestones.filter { it.claimedDate != null }.sumOf { it.rewardXp }
    val spent: Long get() = purchases.sumOf { it.price }
    val balance: Long get() = completions.filterNot { it.voided }.sumOf { it.creditedXp } + timerRewards.sumOf { it.creditedXp } + milestones.filter { it.claimedDate != null }.sumOf { it.rewardXp } - spent
    fun done(date: LocalDate) = completions.filter { !it.voided && it.date == date.toString() }
    fun activityXp(date: LocalDate) = done(date).sumOf { it.xp } + timerRewards.filter { it.date == date.toString() }.sumOf { it.xp }
    fun xp(date: LocalDate) = activityXp(date) + milestones.filter { it.claimedDate == date.toString() }.sumOf { it.rewardXp }
    fun dailyCredit(date: LocalDate) = done(date).sumOf { it.creditedXp } + timerRewards.filter { it.date == date.toString() }.sumOf { it.creditedXp }
    fun purchasesToday(productId: String, date: LocalDate) = purchases.count { it.productId == productId && it.date == date.toString() }
    companion object {
        fun fresh(date: LocalDate) = AppState(started = date.toString(), maxDate = date.toString(), processedThrough = date.minusDays(1).toString(), nextGrant = date.plusDays(7).toString())
    }
}

class RuleViolation(@param:androidx.annotation.StringRes val reason: Int, vararg val arguments: Any) : IllegalArgumentException()

fun checkRule(value: Boolean, @androidx.annotation.StringRes reason: Int, vararg arguments: Any) {
    if (!value) throw RuleViolation(reason, *arguments)
}
