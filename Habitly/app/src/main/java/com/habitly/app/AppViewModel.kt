package com.habitly.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.habitly.app.domain.*
import com.habitly.app.notifications.Reminders
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.security.SecureRandom
import java.time.LocalDate

data class Notice(val text: String, val undo: String? = null)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    val repo = (app as HabitlyApplication).repository
    val state = repo.states.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val appearance = repo.appearance.stateIn(viewModelScope, SharingStarted.Eagerly, "light")
    val busy = MutableStateFlow(false)
    val notices = MutableSharedFlow<Notice>(extraBufferCapacity = 10)
    private val random = SecureRandom()
    fun showClockWarningOnce() {
        if (getApplication<HabitlyApplication>().claimClockWarning()) message("Затемнение экрана предотвращается")
    }
    fun message(text: String) { notices.tryEmit(Notice(text)) }
    fun action(block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try { block() } catch (e: Exception) { message(e.message ?: "Не удалось сохранить изменения") }
            finally { busy.value = false }
        }
    }
    fun refresh() = viewModelScope.launch {
        try {
            val before = repo.read(); val after = repo.refresh()
            if (after.freezeEvents.size > before.freezeEvents.size) {
                val recent = after.freezeEvents.drop(before.freezeEvents.size)
                message(if (recent.any { it.delta < 0 }) "Заморозка защитила пропущенный день ❄" else "Запас заморозок обновлён ❄")
            }
        } catch (e: Exception) { message(e.message ?: "Ошибка чтения данных") }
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
            day.toString() !in before!!.bonusDates && day.toString() in after.bonusDates -> " · Удвоение XP до полуночи!"
            after.milestones.any { m -> before!!.milestones.none { it.days == m.days } } -> " · Открыта награда за серию 🔥"
            celebrated -> " · Все задачи выполнены ✨"
            else -> ""
        }
        val reward = if (c.creditedXp < c.xp) "Не переусердствуйте! +${c.xp} XP в статистику, +${c.creditedXp} на баланс" else "+${c.xp} XP"
        notices.emit(Notice("$reward$extra", c.id))
    }
    fun undo(id: String) = action { repo.mutate { Engine.undo(it, id, LocalDate.now(), System.currentTimeMillis()) }; message("Отметка отменена") }
    fun claimMilestone(days: Int) = action {
        repo.mutate { Engine.claimMilestone(it, days, LocalDate.now(), System.currentTimeMillis()) }
        message("Веха $days ${com.habitly.app.ui.dayWord(days)}: +${Engine.milestoneXp(days)} XP и +1 заморозка ❄")
    }
    fun deleteHabit(h: Habit) = action {
        repo.mutate { Engine.deleteHabit(it, h.id, LocalDate.now()) }
        message("Привычка удалена. История и XP сохранены")
    }
    fun save(habit: Habit) = action { repo.mutate { Engine.saveHabit(Engine.advance(it, LocalDate.now()), habit, LocalDate.now()) }; message("Задача сохранена") }
    fun save(p: Product) = action { repo.mutate { Engine.writable(it, LocalDate.now()); Engine.saveProduct(it, p) }; message("Награда сохранена") }
    fun archive(h: Habit, archived: Boolean) = action {
        val day = LocalDate.now()
        repo.mutate { old ->
            val s = Engine.advance(old, day)
            val current = s.habits.first { it.id == h.id }
            val last = current.schedules.last()
            val revision = last.copy(effective = day.plusDays(1).toString(), enabled = !archived)
            Engine.saveHabit(s, current.copy(archived = archived, autoArchivedBy = null, schedules = current.schedules.filter { it.effective < revision.effective } + revision), day)
        }
        message(if (archived) "Задача в архиве. История сохранена" else "Задача восстановлена со следующего дня")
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
    fun delete(p: Product) = action { repo.mutate { s -> s.copy(products = s.products.filterNot { it.id == p.id }) }; message("Товар удалён. Покупки сохранены") }
    fun buy(p: Product, token: String) = action { repo.mutate { Engine.buy(it, p.id, token, LocalDate.now(), System.currentTimeMillis()) }; message("Награда ваша ✨") }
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
    fun importState(s: AppState) = action { repo.replace(s); repo.refresh(); Reminders.schedule(getApplication(), s.preferences); message("Резервная копия восстановлена") }
}
