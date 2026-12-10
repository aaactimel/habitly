package com.habitly.app.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

object Engine {
    const val MAX_PRICE = 1_000_000_000_000L
    const val MILESTONE_XP = 5000L
    const val DAILY_XP_LIMIT = 1000L
    val MILESTONE_DAYS = listOf(3, 7, 14, 30, 120, 365)
    fun nextRate(previous: Int, earned: Long): Int = when {
        earned >= 1000 -> -2000
        earned >= 500 -> 0
        previous > 0 -> minOf(5000, previous + (500 - earned).toInt() * 25)
        else -> 1000
    }
    fun dailyRate(s: AppState, day: LocalDate): Int {
        var date = LocalDate.parse(s.rateStarted)
        var rate = 0
        val totals = (s.completions.filterNot { it.voided }.map { it.date to it.xp } + s.timerRewards.map { it.date to it.xp })
            .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
        while (date < day) { rate = nextRate(rate, totals[date.toString()] ?: 0); date = date.plusDays(1) }
        return if (rate > 0 && (totals[day.toString()] ?: 0) >= 500) 0 else rate
    }
    fun adjustedXp(base: Long, rate: Int) = ((base * (10000 + rate) + 5000) / 10000).coerceAtLeast(1)
    fun taskXp(base: Int, doubled: Boolean, rate: Int, finite: Boolean) = adjustedXp(base.toLong() * if (doubled) 2 else 1, rate).coerceAtMost(if (finite) 100 else Long.MAX_VALUE)
    fun projectedXp(s: AppState, h: Habit, day: LocalDate): Long = s.completions.lastOrNull { it.habitId == h.id && it.date == day.toString() }?.xp?.coerceAtMost(if (h.targetCount > 0) 100 else Long.MAX_VALUE)
        ?: taskXp(h.reward, bonus(s, day), dailyRate(s, day), h.targetCount > 0)
    fun settleTimer(input: AppState, now: TimerTime, today: LocalDate, zone: java.time.ZoneId): AppState {
        if (today.toString() < input.maxDate) return input
        val progress = PomodoroRules.progress(input.pomodoro, now)
        var s = input
        for (event in progress.finished) {
            val id = "timer:${input.pomodoro.sessionId}:${event.cycle}"
            if (event.time <= input.pomodoro.rewardAfter || s.timerRewards.any { it.id == id }) continue
            val date = java.time.Instant.ofEpochMilli(event.time).atZone(zone).toLocalDate()
                .coerceIn(LocalDate.parse(s.maxDate), today)
            s = advance(s, date)
            val rate = dailyRate(s, date)
            val base = 10 + (event.ordinal - 1) * 5
            val xp = adjustedXp(base.toLong(), rate)
            val credit = minOf(xp, (DAILY_XP_LIMIT - s.dailyCredit(date)).coerceAtLeast(0))
            val reward = TimerReward(id, input.pomodoro.sessionId, event.cycle, event.ordinal, date.toString(), event.time, base, xp, credit, rate)
            s = s.copy(timerRewards = s.timerRewards + reward, ledger = s.ledger + Ledger(ref = id, kind = "pomodoro", amount = credit, date = date.toString(), time = event.time))
            s = award(s, date)
        }
        return advance(s.copy(pomodoro = progress.timer), today)
    }
    fun milestoneXp(days: Int) = MILESTONE_XP + MILESTONE_DAYS.indexOf(days).coerceAtLeast(0) * 500L
    fun due(habit: Habit, day: LocalDate): Boolean {
        if (day < LocalDate.parse(habit.created)) return false
        val revision = habit.schedules.lastOrNull { LocalDate.parse(it.effective) <= day } ?: return false
        val start = LocalDate.parse(revision.start)
        return revision.enabled && day >= start && ChronoUnit.DAYS.between(start, day) % revision.every == 0L
    }
    fun probability(n: Int) = 0.03 * ((n + 1) / 2)
    fun freezePrice(date: LocalDate): Long = if (date.dayOfMonth in setOf(10, 20, 23)) 3750 else 5000
    fun bonus(state: AppState, day: LocalDate) = day.toString() in state.bonusDates && day.toString() == state.maxDate
    fun writable(state: AppState, day: LocalDate) = checkRule(day.toString() >= state.maxDate, "Дата телефона переведена назад. Операции станут доступны ${state.maxDate}.")

    /** A high-water mark prevents calendar event replay after clock/timezone rollback. */
    fun advance(input: AppState, today: LocalDate): AppState {
        if (today.toString() < input.maxDate) return input
        var s = input
        var day = LocalDate.parse(s.processedThrough).plusDays(1)
        var next = LocalDate.parse(s.nextGrant)
        fun grant(on: LocalDate) {
            while (next <= on) {
                val amount = if (s.freezes < 2) 1 else 0
                s = s.copy(freezes = s.freezes + amount, freezeEvents = s.freezeEvents + FreezeEvent("grant:$next", next.toString(), amount, "weekly"))
                next = next.plusDays(7)
            }
        }
        val records = s.days.toMutableList()
        while (day < today) {
            grant(day)
            val active = s.done(day).isNotEmpty()
            val scheduled = s.habits.any { due(it, day) }
            val frozen = scheduled && !active && s.freezes > 0
            if (frozen) s = s.copy(freezes = s.freezes - 1, freezeEvents = s.freezeEvents + FreezeEvent("use:$day", day.toString(), -1, "missed"))
            records += Day(day.toString(), active, scheduled, frozen)
            day = day.plusDays(1)
        }
        grant(today)
        return unlockMilestones(s.copy(days = records, processedThrough = today.minusDays(1).toString(), maxDate = today.toString(), nextGrant = next.toString()), today)
    }
    /** Reach dates are permanent, like achievements. Old histories unlock after upgrading. */
    fun unlockMilestones(s: AppState, today: LocalDate): AppState {
        val unlocked = s.milestones.associateBy { it.days }.toMutableMap()
        var streak = 0
        fun visit(date: String, active: Boolean, scheduled: Boolean, frozen: Boolean) {
            if (active) streak++ else if (scheduled && !frozen) streak = 0
            MILESTONE_DAYS.filter { it <= streak && it !in unlocked }.forEach { unlocked[it] = Milestone(it, date) }
        }
        s.days.forEach { visit(it.date, it.active, it.scheduled, it.frozen) }
        if (today.toString() > s.processedThrough && s.done(today).isNotEmpty()) visit(today.toString(), true, true, false)
        return s.copy(milestones = unlocked.values.sortedBy { it.days })
    }
    fun claimMilestone(input: AppState, threshold: Int, day: LocalDate, time: Long): AppState {
        writable(input, day)
        val s = advance(input, day)
        val milestone = s.milestones.firstOrNull { it.days == threshold } ?: throw RuleViolation("Эта веха ещё впереди")
        if (milestone.claimedDate != null) return s
        checkRule(s.freezes < 2, "Запас заморозок полон. Награда сохранена: заберите её, когда появится место.")
        val ref = "milestone:$threshold"
        return award(s.copy(
            milestones = s.milestones.map { if (it.days == threshold) it.copy(claimedDate = day.toString(), claimedTime = time, rewardXp = milestoneXp(threshold)) else it },
            ledger = s.ledger + Ledger(ref = ref, kind = "milestone", amount = milestoneXp(threshold), date = day.toString(), time = time),
            freezes = s.freezes + 1,
            freezeEvents = s.freezeEvents + FreezeEvent(ref, day.toString(), 1, "milestone")
        ), day)
    }
    fun deleteHabit(input: AppState, id: String, day: LocalDate): AppState {
        writable(input, day)
        val s = advance(input, day)
        val h = s.habits.firstOrNull { it.id == id } ?: throw RuleViolation("Задача не найдена")
        if (h.deleted) return s
        val effective = day.plusDays(1).toString()
        val history = h.schedules.filter { it.effective < effective } + h.schedules.last().copy(effective = effective, enabled = false)
        // Retain a hidden historical schedule so deletion cannot rewrite closed days or XP.
        return s.copy(habits = s.habits.map { if (it.id == id) it.copy(archived = true, deleted = true, autoArchivedBy = null, schedules = history) else it })
    }
    fun streak(s: AppState, today: LocalDate): Pair<Int, Int> {
        var current = 0
        var best = 0
        for (d in s.days) {
            if (d.active) current++ else if (d.scheduled && !d.frozen) current = 0
            best = maxOf(best, current)
        }
        if (s.done(today).isNotEmpty() && today.toString() > s.processedThrough) current++
        return current to maxOf(best, current)
    }
    fun complete(input: AppState, id: String, day: LocalDate, time: Long, roll: Double): AppState {
        writable(input, day)
        var s = advance(input, day)
        val task = s.habits.firstOrNull { it.id == id } ?: throw RuleViolation("Задача не найдена")
        checkRule(!task.archived && !task.deleted && due(task, day), "Задача не запланирована на сегодня")
        if (s.done(day).any { it.habitId == id }) return s
        val old = s.completions.lastOrNull { it.habitId == id && it.date == day.toString() }?.let {
            if (task.targetCount > 0 && it.xp > 100) it.copy(base = 100, xp = 100, rateBps = 0, doubleXp = false, finite = true) else it
        }
        // Re-completion after undo preserves the original reward; it cannot farm bonus trials.
        val rate = old?.rateBps ?: dailyRate(s, day)
        val xp = old?.xp ?: taskXp(task.reward, bonus(s, day), rate, task.targetCount > 0)
        val credited = minOf(xp, (DAILY_XP_LIMIT - s.dailyCredit(day)).coerceAtLeast(0))
        val c = Completion(habitId = id, date = day.toString(), time = time, name = task.name, icon = task.icon, color = task.color, base = old?.base ?: task.reward, xp = xp, creditedXp = credited, limitApplied = true, rateBps = if (old != null) old.rateBps else rate, doubleXp = old?.doubleXp ?: bonus(s, day), finite = old?.finite ?: (task.targetCount > 0))
        val key = "$id:$day"
        val activate = key !in s.trials && !bonus(s, day) && roll < probability(s.done(day).size + 1)
        s = s.copy(completions = s.completions + c, ledger = s.ledger + Ledger(ref = c.id, kind = "earn", amount = credited, date = day.toString(), time = time), trials = s.trials + key, bonusDates = if (activate) s.bonusDates + day.toString() else s.bonusDates)
        if (task.targetCount > 0 && s.completions.count { !it.voided && it.habitId == id } >= task.targetCount) {
            val effective = day.plusDays(1).toString()
            val schedules = task.schedules.filter { it.effective < effective } + task.schedules.last().copy(effective = effective, enabled = false)
            s = s.copy(habits = s.habits.map { if (it.id == id) it.copy(archived = true, autoArchivedBy = c.id, schedules = schedules) else it })
        }
        return award(s, day)
    }
    fun undo(input: AppState, completionId: String, day: LocalDate, time: Long): AppState {
        writable(input, day)
        val s = advance(input, day)
        val c = s.completions.firstOrNull { it.id == completionId } ?: throw RuleViolation("Отметка не найдена")
        if (c.voided) return s
        checkRule(c.date == day.toString(), "Отменить можно только сегодняшнюю отметку")
        checkRule(s.balance >= c.creditedXp, "Эти XP уже потрачены. Для отмены нужно ещё ${c.creditedXp - s.balance} XP.")
        val h = s.habits.first { it.id == c.habitId }
        val restore = h.autoArchivedBy == c.id && !h.deleted
        checkRule(!restore || s.habits.count { !it.archived } < 15, "Для отмены освободите место среди 15 активных задач")
        val habits = if (!restore) s.habits else s.habits.map {
            if (it.id != h.id) it else it.copy(archived = false, autoArchivedBy = null, schedules = it.schedules.dropLast(1) + it.schedules.last().copy(enabled = true))
        }
        return s.copy(habits = habits, completions = s.completions.map { if (it.id == c.id) it.copy(voided = true) else it }, ledger = s.ledger + Ledger(ref = c.id, kind = "undo", amount = -c.creditedXp, date = day.toString(), time = time))
    }
    fun buy(input: AppState, productId: String, token: String, day: LocalDate, time: Long): AppState {
        writable(input, day)
        var s = advance(input, day)
        if (s.purchases.any { it.id == token }) return s
        val system = productId == "freeze"
        val p = if (system) Product(id = "freeze", name = "Заморозка", price = freezePrice(day), icon = 40, color = 0xFF63B9E9, created = s.started, dailyLimit = 1) else s.products.firstOrNull { it.id == productId && !it.archived } ?: throw RuleViolation("Товар недоступен")
        checkRule(p.dailyLimit == 0 || s.purchasesToday(p.id, day) < p.dailyLimit, "Дневной лимит покупок исчерпан. Снова доступно после 00:00.")
        checkRule(!system || s.freezes < 2, "У вас уже 2 заморозки")
        checkRule(s.balance >= p.price, "Не хватает ${p.price - s.balance} XP")
        val purchase = Purchase(token, p.id, p.name, p.icon, p.color, p.price, day.toString(), time, p.dailyLimit)
        s = s.copy(purchases = s.purchases + purchase, ledger = s.ledger + Ledger(ref = token, kind = "purchase", amount = -p.price, date = day.toString(), time = time), freezes = s.freezes + if (system) 1 else 0, freezeEvents = if (system) s.freezeEvents + FreezeEvent("buy:$token", day.toString(), 1, "purchase") else s.freezeEvents)
        return award(s, day)
    }
    fun saveHabit(s: AppState, habit: Habit, day: LocalDate): AppState {
        writable(s, day)
        checkRule(!habit.deleted && s.habits.none { it.id == habit.id && it.deleted }, "Эта привычка удалена")
        checkRule(habit.name.isNotBlank() && habit.name.length <= 80, "Название: от 1 до 80 символов")
        checkRule(habit.targetCount in 0..99, "Количество выполнений: от 1 до 99")
        checkRule(habit.reward in 1..if (habit.targetCount > 0) 100 else 500, "Награда: до 100 XP для задач «Х раз», до 500 XP для привычек")
        checkRule(habit.archived || habit.targetCount == 0 || s.completions.count { !it.voided && it.habitId == habit.id } < habit.targetCount, "Лимит выполнений достигнут. Увеличьте количество перед восстановлением")
        checkRule(habit.schedules.all { it.every in 1..36500 }, "Период: от 1 до 36500 дней")
        checkRule(s.habits.count { !it.archived && it.id != habit.id } < 15 || habit.archived, "Можно иметь до 15 активных задач")
        return s.copy(habits = s.habits.filterNot { it.id == habit.id } + habit)
    }
    fun saveProduct(s: AppState, p: Product): AppState {
        checkRule(p.name.isNotBlank() && p.name.length <= 80 && p.description.length <= 500, "Проверьте название и описание")
        checkRule(p.price in 1..MAX_PRICE, "Цена: от 1 до 1 000 000 000 000 XP")
        checkRule(p.dailyLimit in 0..100, "Лимит: от 0 до 100 покупок в день; 0 — без ограничений")
        checkRule(s.products.count { !it.archived && it.id != p.id } < 29 || p.archived, "Можно иметь до 29 своих активных товаров")
        return s.copy(products = s.products.filterNot { it.id == p.id } + p)
    }
    fun award(s: AppState, day: LocalDate): AppState {
        val longest = streak(s, day).second
        val reached = buildList {
            if (s.completions.any { !it.voided }) add("first")
            for (n in listOf(7, 30, 100)) if (longest >= n) add("streak$n")
            for (n in listOf(1000, 10000)) if (s.earned >= n) add("xp$n")
            if (s.purchases.isNotEmpty()) add("purchase")
        }
        return unlockMilestones(s.copy(achievements = s.achievements + reached.filter { k -> s.achievements.none { it.key == k } }.map { Achievement(it, day.toString()) }), day)
    }
}
