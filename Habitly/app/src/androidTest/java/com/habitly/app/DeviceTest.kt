package com.habitly.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.habitly.app.domain.*
import com.habitly.app.backup.Backup
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.time.LocalDate
import java.io.File

@RunWith(AndroidJUnit4::class)
class DeviceTest {
    companion object {
        @BeforeClass @JvmStatic
        fun configureTestDevice() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                context.getSystemService(android.app.LocaleManager::class.java).applicationLocales =
                    android.os.LocaleList.forLanguageTags(AppLanguage.RUSSIAN)
            } else {
                context.getSharedPreferences("app_language", 0).edit().putString("language", AppLanguage.RUSSIAN).apply()
            }
            context.getSharedPreferences("prompts", 0).edit().putBoolean("star_shown", true).apply()
        }
    }

    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val today get() = LocalDate.now()
    private val repo get() = (compose.activity.application as HabitlyApplication).repository
    @Before fun clean() { runBlocking { repo.replace(AppState.fresh(today)) }; compose.waitForIdle() }
    private fun habit(name: String = "Читать книгу") = Habit(id = "book", name = name, icon = 8, reward = 100, created = today.toString(), schedules = listOf(Schedule(today.toString(), today.toString(), 1)))
    private fun seed() { runBlocking { repo.mutate { Engine.saveHabit(it, habit(), today) } }; compose.waitForIdle() }
    private fun screenshot(name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        File(compose.activity.filesDir, "$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
    @Test fun createCompleteUndoAndPersist() {
        compose.onNodeWithText("Новая привычка").performClick()
        compose.onNodeWithText("Название").performTextInput("Прогулка")
        compose.onNodeWithText("Сохранить").performScrollTo().performClick()
        compose.waitUntil(5000) { runBlocking { repo.read().habits.size == 1 } }
        compose.onNodeWithContentDescription("Выполнить Прогулка").performClick()
        compose.waitUntil(5000) { runBlocking { repo.read().earned == 50L } }
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Отменить выполнение Прогулка").assertExists().performClick()
        compose.waitUntil(5000) { runBlocking { repo.read().balance == 0L } }
    }
    @Test fun concurrentCompletionsCommitExactlyOnce() {
        seed()
        runBlocking {
            coroutineScope { (1..20).map { async(Dispatchers.IO) { repo.mutate { Engine.complete(it, "book", today, System.currentTimeMillis(), .99) } } }.awaitAll() }
            val s = repo.read(); assertEquals(100L, s.balance); assertEquals(1, s.completions.size); assertEquals(1, s.ledger.size)
        }
    }
    @Test fun createRewardBuyAndViewHistory() {
        seed()
        runBlocking { repo.mutate { Engine.complete(it, "book", today, System.currentTimeMillis(), .99) } }
        compose.waitForIdle()
        compose.onNodeWithText("Магазин").performClick()
        compose.onNodeWithText("Своя награда", substring = true).performClick()
        compose.onNodeWithText("Название").performTextInput("Чашка какао")
        compose.onNodeWithText("Стоимость в XP").performTextReplacement("80")
        compose.onNodeWithText("Сохранить").performScrollTo().performClick()
        compose.waitUntil(5000) { runBlocking { repo.read().products.size == 1 } }
        compose.onNodeWithText("Чашка какао").performClick()
        compose.onNodeWithText("Получить награду").performClick()
        compose.waitUntil(5000) { runBlocking { repo.read().purchases.size == 1 } }
        runBlocking { assertEquals(20L, repo.read().balance); assertEquals(100L, repo.read().earned) }
        compose.onNodeWithContentDescription("История покупок и XP").performClick()
        compose.onNodeWithText("Чашка какао").assertExists()
    }
    @Test fun concurrentPurchaseTokenCommitsExactlyOnce() {
        seed()
        runBlocking {
            repo.mutate { Engine.saveProduct(Engine.complete(it, "book", today, System.currentTimeMillis(), .99), Product(id = "tea", name = "Чай", price = 50, created = today.toString())) }
            coroutineScope { (1..20).map { async(Dispatchers.IO) { repo.mutate { Engine.buy(it, "tea", "same-token", today, System.currentTimeMillis()) } } }.awaitAll() }
            val s = repo.read(); assertEquals(50L, s.balance); assertEquals(100L, s.earned); assertEquals(1, s.purchases.size)
        }
    }
    @Test fun failedTransactionDoesNotChangeStoredState() {
        seed()
        runBlocking {
            val before = repo.read()
            try { repo.mutate { Engine.complete(it, "book", today, System.currentTimeMillis(), .99); error("simulated failure") } } catch (_: IllegalStateException) { }
            assertEquals(before, repo.read())
        }
    }
    @Test fun invalidImportLeavesDatabaseUntouched() {
        seed()
        runBlocking {
            val before = repo.read()
            try { repo.replace(before.copy(freezes = 99)) } catch (_: IllegalArgumentException) { }
            assertEquals(before, repo.read())
            repo.replace(Backup.decode(Backup.encode(before)))
            assertEquals(before, repo.read())
        }
    }
    @Test fun allScreensAndThemesRender() {
        seed()
        runBlocking {
            repo.mutate { old ->
                var s = old
                listOf(Triple("Выпить воду", 6, 0xFF36A3C7), Triple("Тренировка", 1, 0xFFE88969), Triple("Изучать Kotlin", 10, 0xFF8A72DE)).forEachIndexed { i, (name, icon, color) ->
                    s = Engine.saveHabit(s, habit(name).copy(id = "habit$i", icon = icon, color = color, reward = 50, order = i + 1), today)
                }
                s = Engine.complete(s, "book", today, System.currentTimeMillis(), .99)
                Engine.saveProduct(s, Product(name = "30 минут YouTube", price = 250, icon = 29, created = today.toString()))
            }
        }
        compose.waitForIdle(); screenshot("home-light")
        compose.onNodeWithText("Календарь").performClick(); compose.waitForIdle(); screenshot("calendar")
        compose.onNodeWithText("Статистика").performClick(); compose.waitForIdle(); screenshot("statistics")
        compose.onNodeWithText("Магазин").performClick(); compose.waitForIdle(); screenshot("shop")
        compose.onNodeWithContentDescription("Настройки").performClick()
        compose.onNodeWithText("Dark · Forest Night").performClick(); compose.waitForIdle()
        compose.onNodeWithContentDescription("Назад").performClick(); compose.onNodeWithText("Сегодня").performClick(); compose.waitForIdle(); screenshot("home-dark")
        compose.onNodeWithContentDescription("Настройки").performClick(); compose.onNodeWithText("Tokyo Night").performClick(); compose.waitForIdle()
        compose.onNodeWithContentDescription("Назад").performClick(); compose.waitForIdle(); screenshot("home-tokyo")
    }
}
