package app.kolay.fit.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import app.kolay.fit.model.AppLanguage
import app.kolay.fit.model.UserProfile
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

object ReminderScheduler {
    const val CHANNEL_REMINDERS = "kolay_fit_reminders"
    const val CHANNEL_STREAK = "kolay_fit_streak"

    private const val WORK_DAILY = "kolay_fit_daily_reminder"
    private const val WORK_EVENING = "kolay_fit_evening_streak"

    fun ensureChannels(context: Context, lang: AppLanguage) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val tr = lang == AppLanguage.TR
        val reminderChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            if (tr) "Antrenman hatırlatmaları" else "Workout Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = if (tr) "Günlük antrenman hatırlatmaları" else "Daily scheduled workout motivation notifications"
        }

        val streakChannel = NotificationChannel(
            CHANNEL_STREAK,
            if (tr) "Seri hatırlatmaları" else "Streak Rescue Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = if (tr) "Serini sürdürmek için akşam hatırlatmaları" else "Evening reminders when your active streak is still incomplete"
        }

        manager.createNotificationChannel(reminderChannel)
        manager.createNotificationChannel(streakChannel)
    }

    fun syncSchedule(context: Context, profile: UserProfile, lang: AppLanguage) {
        ensureChannels(context, lang)
        val wm = WorkManager.getInstance(context)

        if (profile.onboardingCompleted && profile.reminderEnabled) {
            val delayMin = minutesUntilNext(profile.reminderHour, profile.reminderMinute)
            val req = PeriodicWorkRequestBuilder<MotivationWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(delayMin, TimeUnit.MINUTES)
                .setInputData(workDataOf(MotivationWorker.KEY_MODE to MotivationWorker.MODE_DAILY))
                .build()
            wm.enqueueUniquePeriodicWork(WORK_DAILY, ExistingPeriodicWorkPolicy.UPDATE, req)
        } else {
            wm.cancelUniqueWork(WORK_DAILY)
        }

        if (profile.onboardingCompleted && profile.eveningStreakNudgeEnabled) {
            val delayMin = minutesUntilNext(20, 0)
            val req = PeriodicWorkRequestBuilder<MotivationWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(delayMin, TimeUnit.MINUTES)
                .setInputData(workDataOf(MotivationWorker.KEY_MODE to MotivationWorker.MODE_EVENING))
                .build()
            wm.enqueueUniquePeriodicWork(WORK_EVENING, ExistingPeriodicWorkPolicy.UPDATE, req)
        } else {
            wm.cancelUniqueWork(WORK_EVENING)
        }
    }

    fun sendTestNotification(context: Context, lang: AppLanguage, streak: Int): Boolean {
        ensureChannels(context, lang)
        val title = if (lang == AppLanguage.TR) {
            "Kolay Fit · Seri Ateşi Yanıyor!"
        } else {
            "Kolay Fit · Keep the Flame Alive!"
        }
        val body = if (lang == AppLanguage.TR) {
            if (streak > 0) "$streak günlük serin harika gidiyor. Hatırlatıcıların aktif!"
            else "Günlük antrenman ve seri hatırlatıcıların hazır!"
        } else {
            if (streak > 0) "Your $streak-day streak is thriving. Reminders are active!"
            else "Your daily workout & streak reminders are ready!"
        }
        return MotivationWorker.showNotification(context, CHANNEL_REMINDERS, title, body, 2099)
    }

    private fun minutesUntilNext(hour: Int, minute: Int): Long {
        val now = LocalDateTime.now()
        var target = now.withHour(hour.coerceIn(0, 23)).withMinute(minute.coerceIn(0, 59)).withSecond(0)
        if (!target.isAfter(now)) {
            target = target.plusDays(1)
        }
        return Duration.between(now, target).toMinutes().coerceAtLeast(1L)
    }
}
