package com.habitly.app.domain

import com.habitly.app.R

import kotlinx.serialization.Serializable

@Serializable data class Pomodoro(
    val workMinutes: Int = 30, val breakMinutes: Int = 5, val cycles: Int = 3,
    val phase: String = "work", val cycle: Int = 1, val running: Boolean = false,
    val remainingMs: Long = 30 * 60_000L, val wallDeadline: Long = 0,
    val elapsedDeadline: Long = 0, val bootCount: Int = -1,
    val longBreakEnabled: Boolean = false, val longBreakMinutes: Int = 15, val longBreakEvery: Int = 4,
    val sessionId: String = newId(), val completedWorks: Int = 0, val rewardAfter: Long = 0
)
data class TimerTime(val wall: Long, val elapsed: Long, val bootCount: Int)
data class FinishedWork(val cycle: Int, val ordinal: Int, val time: Long)
data class TimerAdvance(val timer: Pomodoro, val finished: List<FinishedWork>)

object PomodoroRules {
    fun duration(p: Pomodoro) = when (p.phase) { "break" -> p.breakMinutes; "longBreak" -> p.longBreakMinutes; else -> p.workMinutes } * 60_000L
    private fun delta(p: Pomodoro, now: TimerTime): Long =
        (if (p.bootCount >= 0 && p.bootCount == now.bootCount) p.elapsedDeadline - now.elapsed
        else p.wallDeadline - now.wall).coerceAtMost(p.remainingMs)
    fun remaining(p: Pomodoro, now: TimerTime) = if (p.running) delta(p, now).coerceAtLeast(0) else p.remainingMs
    fun configure(work: Int, rest: Int, cycles: Int, longEnabled: Boolean = false, longMinutes: Int = 15, longEvery: Int = 4): Pomodoro {
        checkRule(work in 1..180 && rest in 1..120 && cycles in 1..100 && longMinutes in 1..180 && longEvery in 1..100, R.string.invalid_timer_settings)
        return Pomodoro(workMinutes = work, breakMinutes = rest, cycles = cycles, remainingMs = work * 60_000L,
            longBreakEnabled = longEnabled, longBreakMinutes = longMinutes, longBreakEvery = longEvery)
    }
    fun reset(p: Pomodoro) = configure(p.workMinutes, p.breakMinutes, p.cycles, p.longBreakEnabled, p.longBreakMinutes, p.longBreakEvery)
    private fun next(p: Pomodoro): Pomodoro {
        if (p.phase == "work" && p.cycle >= p.cycles)
            return p.copy(phase = "finished", running = false, remainingMs = 0, wallDeadline = 0, elapsedDeadline = 0, bootCount = -1)
        val phase = if (p.phase != "work") "work" else if (p.longBreakEnabled && p.cycle % p.longBreakEvery == 0) "longBreak" else "break"
        val n = p.copy(phase = phase, cycle = p.cycle + if (p.phase == "work") 0 else 1)
        return n.copy(remainingMs = duration(n))
    }
    fun progress(input: Pomodoro, now: TimerTime): TimerAdvance {
        if (!input.running) return TimerAdvance(input, emptyList())
        var p = input
        var left = delta(p, now)
        val events = mutableListOf<FinishedWork>()
        while (left <= 0) {
            if (p.phase == "work") {
                p = p.copy(completedWorks = p.completedWorks + 1)
                events += FinishedWork(p.cycle, p.completedWorks, now.wall + left)
            }
            p = next(p)
            if (p.phase == "finished") return TimerAdvance(p, events)
            left += duration(p)
        }
        if (p != input || p.bootCount != now.bootCount)
            p = p.copy(remainingMs = left, wallDeadline = now.wall + left, elapsedDeadline = now.elapsed + left, bootCount = now.bootCount)
        return TimerAdvance(p, events)
    }
    fun advance(p: Pomodoro, now: TimerTime) = progress(p, now).timer
    // Repository settles elapsed phases and rewards before these commands.
    fun skip(p: Pomodoro, now: TimerTime): Pomodoro {
        if (p.phase == "finished") return p
        val n = next(p)
        return if (!n.running) n.copy(wallDeadline = 0, elapsedDeadline = 0, bootCount = -1)
        else n.copy(wallDeadline = now.wall + n.remainingMs, elapsedDeadline = now.elapsed + n.remainingMs, bootCount = now.bootCount)
    }
    fun toggle(input: Pomodoro, now: TimerTime): Pomodoro {
        var p = input
        if (p.running) return p.copy(running = false, remainingMs = remaining(p, now), wallDeadline = 0, elapsedDeadline = 0, bootCount = -1)
        if (p.phase == "finished") p = reset(p)
        return p.copy(running = true, wallDeadline = now.wall + p.remainingMs, elapsedDeadline = now.elapsed + p.remainingMs, bootCount = now.bootCount)
    }
    fun validate(p: Pomodoro) {
        require(p.workMinutes in 1..180 && p.breakMinutes in 1..120 && p.cycles in 1..100)
        require(p.longBreakMinutes in 1..180 && p.longBreakEvery in 1..100 && p.sessionId.isNotBlank() && p.sessionId.length <= 100 && p.completedWorks in 0..p.cycle && p.rewardAfter >= 0)
        require(p.cycle in 1..p.cycles && p.phase in setOf("work", "break", "longBreak", "finished"))
        require(p.remainingMs in 0..duration(p) && p.bootCount >= -1)
        if (p.phase == "break" || p.phase == "longBreak") require(p.cycle < p.cycles)
        if (p.phase == "longBreak") require(p.longBreakEnabled && p.cycle % p.longBreakEvery == 0)
        if (p.phase == "finished") require(p.cycle == p.cycles && !p.running && p.remainingMs == 0L)
        if (p.running) require(p.wallDeadline in 1..7_300_000_000_000L && p.elapsedDeadline in 1..7_300_000_000_000L)
        else require(p.wallDeadline == 0L && p.elapsedDeadline == 0L)
    }
}
