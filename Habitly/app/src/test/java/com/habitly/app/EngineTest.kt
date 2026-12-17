package com.habitly.app

import com.habitly.app.domain.*
import com.habitly.app.backup.Backup
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class EngineTest {
    private val d = LocalDate.of(2026, 1, 1)
    private fun initial(count: Int = 1, reward: Int = 100): AppState {
        var s = AppState.fresh(d)
        repeat(count) { i -> s = Engine.saveHabit(s, Habit(id = "h$i", name = "Задача $i", reward = reward, created = d.toString(), schedules = listOf(Schedule(d.toString(), d.toString(), 1))), d) }
        return s
    }
    private fun complete(s: AppState, day: LocalDate = d, id: String = "h0", roll: Double = .99) = Engine.complete(s, id, day, 123456789L, roll)
    private fun product(s: AppState, price: Long = 50) = Engine.saveProduct(s, Product(id = "p", name = "Награда", price = price, created = d.toString()))

    @Test fun scheduleUsesCalendarDays() {
        val h = initial().habits.first().copy(schedules = listOf(Schedule(d.toString(), d.toString(), 3)))
        assertTrue(Engine.due(h, d)); assertFalse(Engine.due(h, d.plusDays(1))); assertFalse(Engine.due(h, d.plusDays(2))); assertTrue(Engine.due(h, d.plusDays(3))); assertFalse(Engine.due(h, d.minusDays(3)))
    }
    @Test fun futureStartIsNotDue() {
        val h = initial().habits.first().copy(schedules = listOf(Schedule(d.toString(), d.plusDays(5).toString(), 1)))
        assertFalse(Engine.due(h, d)); assertTrue(Engine.due(h, d.plusDays(5)))
    }
    @Test fun leapYearSchedule() {
        val start = LocalDate.of(2024, 2, 28)
        val h = Habit(name = "Leap", created = start.toString(), schedules = listOf(Schedule(start.toString(), start.toString(), 2)))
        assertTrue(Engine.due(h, LocalDate.of(2024, 3, 1)))
    }
    @Test fun multipleTasksCountAsOneStreakDay() {
        var s = complete(initial(2)); s = complete(s, id = "h1")
        assertEquals(1, Engine.streak(s, d).first)
    }
    @Test fun consecutiveDaysIncreaseStreak() {
        var s = initial()
        repeat(5) { s = complete(s, d.plusDays(it.toLong())) }
        assertEquals(5, Engine.streak(s, d.plusDays(4)).first)
    }
    @Test fun freezePreservesButDoesNotIncreaseStreak() {
        val s = complete(complete(initial()), d.plusDays(2))
        assertEquals(2, Engine.streak(s, d.plusDays(2)).first); assertEquals(0, s.freezes)
        assertTrue(s.days.first { it.date == d.plusDays(1).toString() }.frozen)
    }
    @Test fun secondMissResetsWhenNoFreezes() {
        val s = complete(complete(initial()), d.plusDays(3))
        assertEquals(1, Engine.streak(s, d.plusDays(3)).first)
    }
    @Test fun neutralDaysNeitherConsumeNorReset() {
        val start = initial(); val h = start.habits.first().copy(schedules = listOf(Schedule(d.toString(), d.toString(), 3)))
        val s = complete(complete(start.copy(habits = listOf(h))), d.plusDays(3))
        assertEquals(2, Engine.streak(s, d.plusDays(3)).first); assertEquals(1, s.freezes)
    }
    @Test fun allMissedDaysAreProcessedOnce() {
        val s = Engine.advance(initial(), d.plusDays(5))
        assertEquals(5, s.days.size); assertEquals(1, s.freezeEvents.count { it.reason == "missed" })
        assertEquals(s, Engine.advance(s, d.plusDays(5)))
    }
    @Test fun weeklyGrantAtSevenCalendarDays() {
        val s = Engine.advance(AppState.fresh(d), d.plusDays(7))
        assertEquals(2, s.freezes); assertEquals(d.plusDays(14).toString(), s.nextGrant)
    }
    @Test fun grantAtCapacityDoesNotStockpile() {
        val s = Engine.advance(AppState.fresh(d), d.plusDays(28))
        assertEquals(2, s.freezes); assertEquals(4, s.freezeEvents.size); assertEquals(3, s.freezeEvents.count { it.delta == 0 })
    }
    @Test fun skippedWeeksApplyInChronologicalOrder() {
        val s = Engine.advance(initial(), d.plusDays(22))
        assertEquals(22, s.days.size); assertEquals(4, s.days.count { it.frozen }); assertEquals(0, s.freezes)
    }
    private fun fundedForFreeze(): AppState {
        var state = initial(3, 500)
        repeat(6) { day ->
            repeat(3) { state = complete(state, d.plusDays(day.toLong()), "h$it") }
        }
        return state
    }

    @Test fun purchaseDoesNotMoveGrantTimer() {
        var s = fundedForFreeze()
        val next = s.nextGrant; s = Engine.buy(s, "freeze", "token", d.plusDays(5), 123456789)
        assertEquals(next, s.nextGrant); assertEquals(2, s.freezes)
    }
    @Test fun discountOnExactlyThreeDates() {
        for (n in 1..31) assertEquals(if (n in listOf(10, 20, 23)) 3750L else 5000L, Engine.freezePrice(d.withDayOfMonth(n)))
    }
    @Test fun bonusProbabilityExamples() {
        listOf(1 to .03, 2 to .03, 3 to .06, 5 to .09, 10 to .15, 15 to .24).forEach { (n, expected) -> assertEquals(expected, Engine.probability(n), .0000001) }
    }
    @Test fun activationTaskIsNotDoubled() {
        val s = complete(initial(), roll = 0.0)
        assertEquals(100L, s.balance); assertTrue(Engine.bonus(s, d))
    }
    @Test fun followingTaskIsDoubled() {
        val s = complete(complete(initial(2), roll = 0.0), id = "h1")
        assertEquals(300L, s.balance); assertEquals(200L, s.done(d).last().xp)
    }
    @Test fun midnightEndsBonus() {
        val s = complete(complete(initial(), roll = 0.0), d.plusDays(1))
        assertEquals(210L, s.balance); assertFalse(Engine.bonus(s, d.plusDays(1)))
    }
    @Test fun bonusSurvivesSerialization() {
        val s = complete(initial(), roll = 0.0)
        assertTrue(Engine.bonus(Backup.decode(Backup.encode(s)), d))
    }
    @Test fun duplicateCompletionIsIdempotent() {
        val s = complete(initial()); assertEquals(s, complete(s)); assertEquals(1, s.ledger.size)
    }
    @Test fun purchaseKeepsHistoricalEarnedXp() {
        val s = Engine.buy(product(complete(initial())), "p", "token", d, 123456789)
        assertEquals(50L, s.balance); assertEquals(100L, s.earned); assertEquals(50L, s.spent)
    }
    @Test fun doublePurchaseTokenIsIdempotent() {
        val s = Engine.buy(product(complete(initial())), "p", "same", d, 123456789)
        assertEquals(s, Engine.buy(s, "p", "same", d, 123456789))
    }
    @Test(expected = RuleViolation::class) fun insufficientBalanceIsRejected() { Engine.buy(product(initial()), "p", "token", d, 123456789) }
    @Test(expected = RuleViolation::class) fun fullFreezeInventoryRejectsPurchase() { Engine.buy(initial().copy(freezes = 2), "freeze", "token", d, 123456789) }
    @Test fun undoUsesActualDoubledAmount() {
        val s = complete(complete(initial(2), roll = 0.0), id = "h1")
        val undone = Engine.undo(s, s.done(d).last().id, d, 123456790)
        assertEquals(100L, undone.balance); assertEquals(-200L, undone.ledger.last().amount)
    }
    @Test fun doubleUndoIsIdempotent() {
        val s = complete(initial()); val id = s.done(d).first().id
        val undone = Engine.undo(s, id, d, 123456790); assertEquals(undone, Engine.undo(undone, id, d, 123456791))
    }
    @Test fun undoUpdatesStreak() {
        val s = complete(initial()); assertEquals(0, Engine.streak(Engine.undo(s, s.done(d).first().id, d, 123456790), d).first)
    }
    @Test(expected = RuleViolation::class) fun undoCannotMakeBalanceNegative() {
        val s = Engine.buy(product(complete(initial())), "p", "token", d, 123456789)
        Engine.undo(s, s.done(d).first().id, d, 123456790)
    }
    @Test fun undoCannotRerollBonus() {
        val s = complete(initial()); val undone = Engine.undo(s, s.done(d).first().id, d, 123456790)
        assertFalse(Engine.bonus(complete(undone, roll = 0.0), d))
    }
    @Test fun recompletionPreservesOriginalXp() {
        val s = complete(initial(), roll = 0.0); val undone = Engine.undo(s, s.done(d).first().id, d, 123456790)
        assertEquals(100L, complete(undone).balance)
    }
    @Test fun rewardEditDoesNotRewriteHistory() {
        var s = complete(initial()); s = Engine.saveHabit(s, s.habits.first().copy(reward = 500), d)
        assertEquals(100L, s.earned)
    }
    @Test fun archivedSchedulePreservesPast() {
        val h = initial().habits.first().let { it.copy(archived = true, schedules = it.schedules + Schedule(d.plusDays(1).toString(), d.toString(), 1, false)) }
        assertTrue(Engine.due(h, d)); assertFalse(Engine.due(h, d.plusDays(1)))
    }
    @Test(expected = RuleViolation::class) fun sixteenthHabitRejected() { Engine.saveHabit(initial(15), initial().habits.first().copy(id = "sixteenth"), d) }
    @Test fun archivedHabitFreesSlot() {
        val s = initial(15).let { it.copy(habits = it.habits.mapIndexed { i, h -> h.copy(archived = i == 0) }) }
        assertEquals(15, Engine.saveHabit(s, s.habits.first().copy(id = "new", archived = false), d).habits.count { !it.archived })
    }
    @Test(expected = RuleViolation::class) fun thirtiethCustomProductRejected() {
        var s = initial(); repeat(30) { s = Engine.saveProduct(s, Product(id = "p$it", name = "Reward", price = 1, created = d.toString())) }
    }
    @Test(expected = RuleViolation::class) fun hugePriceRejected() { product(initial(), Long.MAX_VALUE) }
    @Test(expected = RuleViolation::class) fun negativeRewardRejected() { Engine.saveHabit(initial(), initial().habits.first().copy(reward = -1), d) }
    @Test fun clockRollbackDoesNotReplayCalendar() {
        val s = Engine.advance(initial(), d.plusDays(10)); assertEquals(s, Engine.advance(s, d.plusDays(2)))
    }
    @Test(expected = RuleViolation::class) fun rollbackCannotEarnAgain() { complete(Engine.advance(initial(), d.plusDays(2)), d) }
    @Test fun backupRoundTripWithAllOperations() {
        var s = fundedForFreeze()
        s = Engine.buy(s, "freeze", "token", d.plusDays(5), 123456789)
        s = Engine.advance(s, d.plusDays(20))
        assertEquals(s, Backup.decode(Backup.encode(s)))
    }
    @Test(expected = IllegalArgumentException::class) fun corruptBackupRejected() { Backup.decode("{broken") }
    @Test(expected = IllegalArgumentException::class) fun incompatibleBackupRejected() { Backup.decode(Backup.encode(initial().copy(formatVersion = 99))) }
    @Test(expected = IllegalArgumentException::class) fun forgedLedgerRejected() { val s = complete(initial()); Backup.validate(s.copy(ledger = s.ledger + s.ledger.first().copy(id = "extra"))) }
    @Test(expected = IllegalArgumentException::class) fun duplicateBackupCompletionsRejected() { val s = complete(initial()); Backup.validate(s.copy(completions = s.completions + s.completions.first().copy(id = "duplicate"))) }
    @Test fun weekMilestoneGetsPersistentDate() {
        var s = initial(); repeat(7) { s = complete(s, d.plusDays(it.toLong())) }
        assertEquals(d.plusDays(6).toString(), s.achievements.first { it.key == "streak7" }.date)
    }
    @Test fun randomYearLedgerAndInventoryStayConsistent() {
        val random = java.util.Random(42)
        var s = product(initial(3, 50))
        repeat(365) { i ->
            val date = d.plusDays(i.toLong()); s = Engine.advance(s, date)
            repeat(3) { n -> if (random.nextBoolean()) s = complete(s, date, "h$n", random.nextDouble()) }
            if (s.balance >= 50 && random.nextBoolean()) s = Engine.buy(s, "p", "purchase$i", date, 123456789)
            assertTrue(s.balance >= 0); assertTrue(s.freezes in 0..2); assertEquals(s.balance, s.ledger.sumOf { it.amount })
        }
        assertEquals(s, Backup.decode(Backup.encode(s)))
    }
}
