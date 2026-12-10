package com.habitly.app.notifications

import com.habitly.app.R

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.habitly.app.*
import com.habitly.app.domain.*
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object Reminders {
    fun schedule(context: Context, p: Preferences, append: Boolean = false) {
        val wm = WorkManager.getInstance(context)
        if (!p.reminders) { wm.cancelUniqueWork("habitly-reminder"); NotificationManagerCompat.from(context).cancel(7); return }
        val now = ZonedDateTime.now()
        var next = now.withHour(p.hour).withMinute(p.minute).withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val work = OneTimeWorkRequestBuilder<ReminderWorker>().setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS).build()
        wm.enqueueUniqueWork("habitly-reminder", if (append) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE, work)
    }
}
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val resources = AppLanguage.localized(applicationContext).resources
        val repo = (applicationContext as HabitlyApplication).repository
        return try {
            val now = ZonedDateTime.now(); val day = now.toLocalDate()
            val s = repo.refresh()
            if (!s.preferences.reminders) return Result.success()
            val remaining = s.habits.count { !it.archived && Engine.due(it, day) && s.done(day).none { c -> c.habitId == it.id } }
            val allowed = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            val afterTime = now.hour * 60 + now.minute >= s.preferences.hour * 60 + s.preferences.minute
            if (allowed && remaining > 0 && afterTime && s.lastReminder != day.toString() && day.toString() >= s.maxDate) {
                // Claim date before notifying: a process restart cannot post the same reminder twice.
                repo.mutate { it.copy(lastReminder = day.toString()) }
                val manager = applicationContext.getSystemService(NotificationManager::class.java)
                manager.createNotificationChannel(NotificationChannel("habits", resources.getString(R.string.reminders), NotificationManager.IMPORTANCE_DEFAULT))
                val intent = PendingIntent.getActivity(applicationContext, 0, Intent(applicationContext, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val notification = NotificationCompat.Builder(applicationContext, "habits").setSmallIcon(com.habitly.app.R.drawable.ic_notification).setContentTitle(resources.getString(R.string.reminder_title))
                    .setContentText(resources.getString(R.string.reminder_body, remaining)).setContentIntent(intent).setAutoCancel(true).build()
                manager.notify(7, notification)
            }
            Reminders.schedule(applicationContext, s.preferences, append = true)
            Result.success()
        } catch (_: Exception) { Result.retry() }
    }
}
