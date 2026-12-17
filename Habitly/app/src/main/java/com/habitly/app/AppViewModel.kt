package com.habitly.app

import com.habitly.app.ui.dayWord
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.habitly.app.domain.*
import com.habitly.app.notifications.Reminders
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.security.SecureRandom
import java.time.LocalDate

data class Notice(val text: String, val undo: String? = null)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val resources get() = AppLanguage.localized(getApplication()).resources
    val repo = (app as HabitlyApplication).repository
    val state = repo.states.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val appearance = repo.appearance.stateIn(viewModelScope, SharingStarted.Eagerly, "light")
    val busy = MutableStateFlow(false)
    val notices = MutableSharedFlow<Notice>(extraBufferCapacity = 10)
    private val update = MutableStateFlow<String?>(null)
    val availableUpdate = update.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            update.value = checkRelease(BuildConfig.VERSION_NAME)
        }
    }

    fun postponeUpdate() {
        update.value = null
    }

    private val random = SecureRandom()
    fun showClockWarningOnce() {
        if (getApplication<HabitlyApplication>().claimClockWarning()) message(resources.getString(R.string.screen_stays_on))
    }
    fun message(text: String) { notices.tryEmit(Notice(text)) }
    fun action(block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try { block() } catch (e: Exception) { message(if (e is RuleViolation) resources.getString(e.reason, *e.arguments) else resources.getString(R.string.save_failed)) }
            finally { busy.value = false }
        }
    }
    fun refresh() = viewModelScope.launch {
        try {
            val before = repo.read(); val after = repo.refresh()
            if (after.freezeEvents.size > before.freezeEvents.size) {
                val recent = after.freezeEvents.drop(before.freezeEvents.size)
                message(if (recent.any { it.delta < 0 }) resources.getString(R.string.freeze_protected) else resources.getString(R.string.freeze_replenished))
            }
        } catch (e: Exception) { message(if (e is RuleViolation) resources.getString(e.reason, *e.arguments) else resources.getString(R.string.read_failed)) }
    }
    fun complete(id: String) = action {
        val day = LocalDate.now()
        var before: AppState? = null
        var celebrated = false
        val after = repo.mutate { old ->
            before = old
            var next = Engine.complete(old, id, day, System.currentTimeMillis(), random.nextDouble())
            val tasks = next.habits.filter { !it.archived && Engine.due(it, day) }
            if (tasks.isNotEmpty() && tasks.all { h -> next.done(day).any { it.habitId == h.id } } && day.toString() !in next.celebrated) {
                next = next.copy(celebrated = next.celebrated + day.toString()); celebrated = true
            }
            next
        }
        val c = after.done(day).first { it.habitId == id }
        val extra = when {
            day.toString() !in before!!.bonusDates && day.toString() in after.bonusDates -> resources.getString(R.string.bonus_unlocked)
            after.milestones.any { m -> before!!.milestones.none { it.days == m.days } } -> resources.getString(R.string.milestone_unlocked)
            celebrated -> resources.getString(R.string.all_tasks_done)
            else -> ""
        }
        val reward = if (c.creditedXp < c.xp) resources.getString(R.string.earned_with_limit, c.xp, c.creditedXp) else resources.getString(R.string.xp_gain, c.xp)
        notices.emit(Notice(reward + extra, c.id))
    }
    fun undo(id: String) = action { repo.mutate { Engine.undo(it, id, LocalDate.now(), System.currentTimeMillis()) }; message(resources.getString(R.string.completion_undone)) }
    fun claimMilestone(days: Int) = action {
        repo.mutate { Engine.claimMilestone(it, days, LocalDate.now(), System.currentTimeMillis()) }
        message(resources.getString(R.string.milestone_reward, days, resources.dayWord(days), Engine.milestoneXp(days)))
    }
    fun deleteHabit(h: Habit) = action {
        repo.mutate { Engine.deleteHabit(it, h.id, LocalDate.now()) }
        message(resources.getString(R.string.habit_deleted))
    }
    fun save(habit: Habit) = action { repo.mutate { Engine.saveHabit(Engine.advance(it, LocalDate.now()), habit, LocalDate.now()) }; message(resources.getString(R.string.task_saved)) }
    fun save(p: Product) = action { repo.mutate { Engine.writable(it, LocalDate.now()); Engine.saveProduct(it, p) }; message(resources.getString(R.string.reward_saved)) }
    fun archive(h: Habit, archived: Boolean) = action {
        val day = LocalDate.now()
        repo.mutate { old ->
            val s = Engine.advance(old, day)
            val current = s.habits.first { it.id == h.id }
            val last = current.schedules.last()
            val revision = last.copy(effective = day.plusDays(1).toString(), enabled = !archived)
            Engine.saveHabit(s, current.copy(archived = archived, autoArchivedBy = null, schedules = current.schedules.filter { it.effective < revision.effective } + revision), day)
        }
        message(if (archived) resources.getString(R.string.task_archived) else resources.getString(R.string.task_restored))
    }
    fun move(h: Habit, offset: Int) = action {
        repo.mutate { s ->
            val sorted = s.habits.filterNot { it.archived }.sortedBy { it.order }.toMutableList()
            val index = sorted.indexOfFirst { it.id == h.id }
            val to = (index + offset).coerceIn(0, sorted.lastIndex)
            sorted.add(to, sorted.removeAt(index))
            s.copy(habits = s.habits.filter { it.archived } + sorted.mapIndexed { i, item -> item.copy(order = i) })
        }
    }
    fun delete(p: Product) = action { repo.mutate { s -> s.copy(products = s.products.filterNot { it.id == p.id }) }; message(resources.getString(R.string.product_deleted)) }
    fun buy(p: Product, token: String) = action { repo.mutate { Engine.buy(it, p.id, token, LocalDate.now(), System.currentTimeMillis(), p.name) }; message(resources.getString(R.string.reward_received)) }
    fun settings(p: Preferences) = action { repo.preferences(p); Reminders.schedule(getApplication(), p) }
    fun timerTime() = repo.timerTime()
    fun toggleTimer() = action { repo.mutate { it.copy(pomodoro = PomodoroRules.toggle(it.pomodoro, timerTime())) } }
    fun skipTimer() = action { repo.mutate { it.copy(pomodoro = PomodoroRules.skip(it.pomodoro, timerTime())) } }
    fun resetTimer() = action { repo.mutate { it.copy(pomodoro = PomodoroRules.reset(it.pomodoro)) } }
    fun configureTimer(work: Int, rest: Int, cycles: Int, longEnabled: Boolean, longMinutes: Int, longEvery: Int) = action {
        val timer = PomodoroRules.configure(work, rest, cycles, longEnabled, longMinutes, longEvery)
        repo.mutate { it.copy(pomodoro = timer) }
    }
    fun syncTimer() = action { repo.mutate { it } }
    fun importState(s: AppState) = action { repo.replace(s); repo.refresh(); Reminders.schedule(getApplication(), s.preferences); message(resources.getString(R.string.backup_restored)) }
}
