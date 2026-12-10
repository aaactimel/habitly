package com.habitly.app.backup

import com.habitly.app.R

import com.habitly.app.domain.*
import kotlinx.serialization.json.Json
import java.time.LocalDate

object Backup {
    const val MAX_BYTES = 16 * 1024 * 1024
    val json = Json { encodeDefaults = true; ignoreUnknownKeys = false }
    fun upgrade(s: AppState): AppState = if (s.formatVersion >= 4) s else s.copy(formatVersion = 4,
        rateStarted = maxOf(LocalDate.now().toString(), s.maxDate), pomodoro = s.pomodoro.copy(rewardAfter = System.currentTimeMillis()))
    fun encode(s: AppState): String = json.encodeToString(AppState.serializer(), s)
    fun decode(text: String): AppState {
        checkRule(text.toByteArray().size <= MAX_BYTES, R.string.backup_too_large)
        val s = json.decodeFromString(AppState.serializer(), text)
        validate(s)
        return Engine.unlockMilestones(upgrade(s).let { it.copy(pomodoro = it.pomodoro.copy(bootCount = -1)) }, LocalDate.parse(s.maxDate))
    }
    fun validate(s: AppState) {
        fun date(v: String): LocalDate {
            val d = LocalDate.parse(v)
            checkRule(d.year in 2000..2200 && d.toString() == v, R.string.invalid_date)
            return d
        }
        fun unique(ids: List<String>) { checkRule(ids.all { it.isNotBlank() && it.length <= 150 } && ids.distinct().size == ids.size, R.string.duplicate_ids) }
        checkRule(s.formatVersion in 1..4, R.string.unsupported_backup)
        if (s.formatVersion == 1) require(s.milestones.isEmpty() && s.habits.none { it.deleted })
        PomodoroRules.validate(s.pomodoro)
        val start = date(s.started); val max = date(s.maxDate)
        require(date(s.rateStarted) >= start)
        require(start <= max && date(s.processedThrough) == max.minusDays(1))
        require(date(s.nextGrant) > max && date(s.nextGrant) <= max.plusDays(7))
        require(s.freezes in 0..2 && s.habits.count { !it.archived } <= 15 && s.products.count { !it.archived } <= 29)
        require(s.milestones.size <= Engine.MILESTONE_DAYS.size && s.milestones.map { it.days }.distinct().size == s.milestones.size)
        s.milestones.forEach { m ->
            require(m.days in Engine.MILESTONE_DAYS && date(m.unlockedDate) in start..max)
            require(m.rewardXp == 5000L || m.rewardXp == Engine.milestoneXp(m.days))
            require((m.claimedDate == null) == (m.claimedTime == null))
            m.claimedDate?.let { require(date(it) in date(m.unlockedDate)..max && m.claimedTime!! > 0) }
        }
        require(s.habits.size <= 10000 && s.products.size <= 10000 && s.completions.size <= 100000)
        unique(s.habits.map { it.id }); unique(s.products.map { it.id }); unique(s.completions.map { it.id }); unique(s.purchases.map { it.id }); unique(s.ledger.map { it.id }); unique(s.freezeEvents.map { it.id })
        fun appearance(name: String, icon: Int, color: Long) { require(name.isNotBlank() && name.length <= 80 && icon in 0..47 && color in 0xFF000000..0xFFFFFFFF) }
        s.habits.forEach { h ->
            require(!h.deleted || h.archived)
            require(h.targetCount in 0..99 && (h.targetCount == 0 || h.reward <= 100))
            h.autoArchivedBy?.let { id -> require(h.archived && s.completions.any { it.id == id && it.habitId == h.id && !it.voided }) }
            require(h.archived || h.targetCount == 0 || s.completions.count { !it.voided && it.habitId == h.id } < h.targetCount)
            appearance(h.name, h.icon, h.color); require(h.reward in 1..500 && h.schedules.isNotEmpty()); require(date(h.created) in start..max)
            require(h.schedules.map { it.effective } == h.schedules.map { it.effective }.sorted())
            h.schedules.forEach { require(it.every in 1..36500); require(date(it.effective) in date(h.created)..max.plusDays(1)); date(it.start) }
        }
        s.products.forEach { appearance(it.name, it.icon, it.color); require(it.id != "freeze" && it.price in 1..Engine.MAX_PRICE && it.description.length <= 500 && it.dailyLimit in 0..100); date(it.created) }
        s.completions.forEach {
            appearance(it.name, it.icon, it.color); require(date(it.date) in start..max && it.time > 0 && it.base in 1..500)
            if (it.rateBps == null) require(it.xp in setOf(it.base.toLong(), it.base * 2L))
            else { require(it.rateBps in -2000..5000); require(it.xp == Engine.taskXp(it.base, it.doubleXp, it.rateBps, it.finite)) }
            if (it.finite) require(it.base <= 100 && it.xp <= 100)
            require(it.creditedXp in 0..it.xp && (it.limitApplied || it.creditedXp == it.xp))
            require(s.habits.any { h -> h.id == it.habitId })
        }
        unique(s.timerRewards.map { it.id })
        s.timerRewards.forEach { r ->
            require(r.sessionId.isNotBlank() && r.sessionId.length <= 100 && r.id == "timer:${r.sessionId}:${r.cycle}")
            require(r.cycle in 1..100 && r.ordinal in 1..r.cycle && r.base == 10 + (r.ordinal - 1) * 5)
            require(date(r.date) in start..max && r.time > 0 && r.rateBps in -2000..5000)
            require(r.xp == Engine.adjustedXp(r.base.toLong(), r.rateBps) && r.creditedXp in 0..r.xp)
        }
        s.timerRewards.groupBy { it.sessionId }.values.forEach { group ->
            require(group.map { it.ordinal }.distinct().size == group.size)
            require(group.map { it.cycle } == group.map { it.cycle }.sorted())
        }
        val active = s.completions.filterNot { it.voided }
        val activeDates = active.map { it.date }.toSet()
        val habitIds = s.habits.map { it.id }.toSet()
        val completionKeys = s.completions.map { "${it.habitId}:${it.date}" }.toSet()
        require(active.map { "${it.habitId}:${it.date}" }.distinct().size == active.size)
        val purchaseCounts = mutableMapOf<Pair<String, String>, Int>()
        s.purchases.forEach { p ->
            require(p.dailyLimit in 0..100)
            val key = p.productId to p.date
            val previous = purchaseCounts[key] ?: 0
            require(p.dailyLimit == 0 || previous < p.dailyLimit)
            if (p.productId == "freeze") require(p.dailyLimit in 0..1)
            purchaseCounts[key] = previous + 1
        }
        s.purchases.forEach { appearance(it.name, it.icon, it.color); require(it.price in 1..Engine.MAX_PRICE && date(it.date) in start..max && it.time > 0) }
        s.ledger.forEach { require(it.kind in setOf("earn", "undo", "purchase", "milestone", "pomodoro") && date(it.date) in start..max && it.time > 0) }
        val ledgerByRef = s.ledger.groupBy { it.ref }
        s.completions.forEach { c ->
            val entries = ledgerByRef[c.id].orEmpty()
            require(entries.count { it.kind == "earn" && it.amount == c.creditedXp && it.date == c.date } == 1)
            require(entries.count { it.kind == "undo" && it.amount == -c.creditedXp && it.date == c.date } == if (c.voided) 1 else 0)
        }
        s.purchases.forEach { p -> require(ledgerByRef[p.id].orEmpty().count { it.kind == "purchase" && it.amount == -p.price && it.date == p.date } == 1) }
        s.timerRewards.forEach { r -> require(ledgerByRef[r.id].orEmpty().count { it.kind == "pomodoro" && it.amount == r.creditedXp && it.date == r.date && it.time == r.time } == 1) }
        val claimedMilestones = s.milestones.filter { it.claimedDate != null }
        claimedMilestones.forEach { m ->
            require(ledgerByRef["milestone:${m.days}"].orEmpty().count { it.kind == "milestone" && it.amount == m.rewardXp && it.date == m.claimedDate && it.time == m.claimedTime } == 1)
        }
        require(s.ledger.size == s.completions.size + s.completions.count { it.voided } + s.purchases.size + claimedMilestones.size + s.timerRewards.size)
        require(s.balance >= 0 && s.ledger.sumOf { it.amount } == s.balance)
        var runningBalance = 0L
        val creditsByDate = mutableMapOf<String, Long>()
        val completionsById = s.completions.associateBy { it.id }
        s.ledger.forEach { tx ->
            runningBalance = Math.addExact(runningBalance, tx.amount); require(runningBalance >= 0)
            if (tx.kind == "pomodoro") {
                val r = s.timerRewards.first { it.id == tx.ref }
                val credited = creditsByDate[tx.date] ?: 0
                require(tx.amount == minOf(r.xp, (Engine.DAILY_XP_LIMIT - credited).coerceAtLeast(0)))
                creditsByDate[tx.date] = credited + tx.amount
            }
            if (tx.kind == "earn" || tx.kind == "undo") {
                val c = completionsById.getValue(tx.ref)
                val credited = creditsByDate[tx.date] ?: 0
                if (tx.kind == "earn" && c.limitApplied)
                    require(tx.amount == minOf(c.xp, (Engine.DAILY_XP_LIMIT - credited).coerceAtLeast(0)))
                creditsByDate[tx.date] = credited + tx.amount
                require(creditsByDate.getValue(tx.date) >= 0)
            }
        }
        require(s.days.map { it.date }.distinct().size == s.days.size && s.days.map { it.date } == s.days.map { it.date }.sorted())
        require(s.days.size.toLong() == java.time.temporal.ChronoUnit.DAYS.between(start, max))
        s.days.forEachIndexed { index, d ->
            require(date(d.date) == start.plusDays(index.toLong()))
            require(d.active == (d.date in activeDates) && (!d.frozen || (d.scheduled && !d.active)))
            require(d.scheduled == s.habits.any { Engine.due(it, date(d.date)) })
        }
        var inventory = 1
        s.freezeEvents.forEach { e ->
            require(date(e.date) in start..max && e.delta in -1..1 && e.reason in setOf("weekly", "missed", "purchase", "milestone"))
            inventory += e.delta; require(inventory in 0..2)
        }
        require(inventory == s.freezes)
        // Reconstruct grants, purchases and missed-day protection from independent source records.
        var expectedInventory = 1
        var day = start
        var grant = start.plusDays(7)
        val expectedEvents = mutableMapOf<String, FreezeEvent>()
        val freezePurchases = s.purchases.filter { it.productId == "freeze" }.groupBy { it.date }
        val freezeRewards = claimedMilestones.groupBy { it.claimedDate }
        while (day <= max) {
            if (day == grant) {
                val delta = if (expectedInventory < 2) 1 else 0
                expectedInventory += delta
                expectedEvents["grant:$day"] = FreezeEvent("grant:$day", day.toString(), delta, "weekly")
                grant = grant.plusDays(7)
            }
            freezePurchases[day.toString()].orEmpty().forEach { p ->
                val legacyPrice = if (day.dayOfMonth in setOf(10, 20, 23)) 1125L else 1500L
                require((p.price == Engine.freezePrice(day) || (p.dailyLimit == 0 && p.price == legacyPrice)) && expectedInventory < 2)
                expectedInventory++
                expectedEvents["buy:${p.id}"] = FreezeEvent("buy:${p.id}", day.toString(), 1, "purchase")
            }
            freezeRewards[day.toString()].orEmpty().forEach { m ->
                require(expectedInventory < 2)
                expectedInventory++
                val id = "milestone:${m.days}"
                expectedEvents[id] = FreezeEvent(id, day.toString(), 1, "milestone")
            }
            if (day < max) {
                val record = s.days[java.time.temporal.ChronoUnit.DAYS.between(start, day).toInt()]
                val frozen = record.scheduled && !record.active && expectedInventory > 0
                require(record.frozen == frozen)
                if (frozen) {
                    expectedInventory--
                    expectedEvents["use:$day"] = FreezeEvent("use:$day", day.toString(), -1, "missed")
                }
            }
            day = day.plusDays(1)
        }
        require(expectedInventory == s.freezes && grant.toString() == s.nextGrant)
        require(expectedEvents == s.freezeEvents.associateBy { it.id })
        s.bonusDates.forEach { require(date(it) in start..max) }
        require(s.bonusDates.all { d -> s.completions.any { it.date == d } })
        s.celebrated.forEach { require(date(it) in start..max) }
        require(s.trials == completionKeys)
        require(s.preferences.theme in setOf("light", "dark", "tokyo", "oled", "system") && s.preferences.hour in 0..23 && s.preferences.minute in 0..59)
        unique(s.achievements.map { it.key }); s.achievements.forEach { require(it.key in setOf("first", "streak7", "streak30", "streak100", "xp1000", "xp10000", "purchase")); require(date(it.date) in start..max) }
        s.lastReminder?.let { require(date(it) in start..max) }
    }
}
