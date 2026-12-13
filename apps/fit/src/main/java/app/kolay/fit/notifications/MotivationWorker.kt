package app.kolay.fit.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.kolay.fit.MainActivity
import app.kolay.fit.R
import app.kolay.fit.data.StateStorage
import app.kolay.fit.model.AppLanguage
import java.time.LocalDate

class MotivationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val state = StateStorage.load(applicationContext)
        val profile = state.profile
        if (!profile.onboardingCompleted) return Result.success()

        val todayIso = LocalDate.now().toString()
        val alreadyWorkedOut = state.workoutLogs.any { it.dateIso == todayIso }
        if (alreadyWorkedOut) return Result.success()

        val mode = inputData.getString(KEY_MODE) ?: MODE_DAILY
        val lang = state.language
        val streak = state.gamification.currentStreak

        if (mode == MODE_EVENING && (!profile.eveningStreakNudgeEnabled || streak <= 0)) {
            return Result.success()
        }
        if (mode == MODE_DAILY && !profile.reminderEnabled) {
            return Result.success()
        }

        ReminderScheduler.ensureChannels(applicationContext, lang)

        val (channelId, title, body, notifId) = if (mode == MODE_EVENING) {
            val t = if (lang == AppLanguage.TR) {
                "$streak günlük serin tehlikede!"
            } else {
                "Your $streak-day streak is at risk!"
            }
            val b = if (lang == AppLanguage.TR) {
                "10 dakikalık hızlı bir esneme veya kısa bir kalori kaydı bile serini kurtarır."
            } else {
                "Even a 10-min express flow or quick check-in saves your streak tonight."
            }
            Quad(ReminderScheduler.CHANNEL_STREAK, t, b, 2002)
        } else {
            val dayTitle = state.activeProgram?.let { prog ->
                val idx = prog.totalCompletedSessions % prog.days.size.coerceAtLeast(1)
                prog.days.getOrNull(idx)?.title?.text(lang)
            }
            val t = if (lang == AppLanguage.TR) {
                if (streak > 0) "Antrenman Vakti · $streak günlük seri" else "Hareket Zamanı · Kolay Fit"
            } else {
                if (streak > 0) "Workout Time · $streak-day streak" else "Time to Move · Kolay Fit"
            }
            val b = if (lang == AppLanguage.TR) {
                dayTitle?.let { "Bugün sırada: $it. Sadece başlaman yeterli!" }
                    ?: "Kısa bir seansla günün enerjisini yakala."
            } else {
                dayTitle?.let { "Up next: $it. Just start the first set!" }
                    ?: "Lock in today's momentum with a quick session."
            }
            Quad(ReminderScheduler.CHANNEL_REMINDERS, t, b, 2001)
        }

        showNotification(applicationContext, channelId, title, body, notifId)
        return Result.success()
    }

    private data class Quad(
        val channelId: String,
        val title: String,
        val body: String,
        val notifId: Int
    )

    companion object {
        const val KEY_MODE = "mode"
        const val MODE_DAILY = "daily"
        const val MODE_EVENING = "evening"

        fun showNotification(
            context: Context,
            channelId: String,
            title: String,
            body: String,
            notifId: Int
        ): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return false
            }

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notifId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_stat_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            return try {
                NotificationManagerCompat.from(context).notify(notifId, notification)
                true
            } catch (_: SecurityException) {
                false
            }
        }
    }
}
