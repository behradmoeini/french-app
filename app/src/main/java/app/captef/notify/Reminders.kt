package app.captef.notify

import app.captef.i18n.tr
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
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.captef.data.ProgressStore
import app.captef.domain.Srs
import java.io.File
import okio.Path.Companion.toPath
import app.captef.MainActivity
import app.captef.R
import app.captef.domain.Game
import app.captef.domain.TextUtil
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** A gentle nudge a few times a day, only while today's goal is still open. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // Reads the progress file directly so that a background wake-up does not start the
        // whole app container (text-to-speech engine, HTTP client).
        val p = ProgressStore(File(applicationContext.filesDir, "progress.json").absolutePath.toPath(), null).value
        if (!p.settings.reminders || !p.settings.onboarded) return Result.success()
        // A background wake-up does not go through AppContainer.create, so set the interface language here.
        app.captef.i18n.AppLang.of(p.settings.lang)?.let { app.captef.i18n.I18n.lang = it }
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (hour < 9 || hour >= 22) return Result.success()
        val today = TextUtil.today()
        val log = Game.todayLog(p, today)
        if (log.xp >= p.settings.dailyGoalXp) return Result.success()
        val due = p.cards.values.count { Srs.isDue(it, today) }
        val streak = Game.currentStreak(p, today)
        val text = when {
            streak > 0 && log.xp == 0 -> tr("زنجیره‌ی $streak روزه‌ات منتظر است؛ فقط ۵ دقیقه!", "Your ${if (streak == 1) "1-day" else "$streak-day"} streak is waiting. Just 5 minutes!", "你连续 $streak 天的记录在等你，只要 5 分钟！")
            due > 0 -> tr("$due کارت آماده‌ی مرور است. ۵ دقیقه وقت داری؟", "$due ${if (due == 1) "card is" else "cards are"} ready for review. Got 5 minutes?", "$due 张卡片可以复习了。有 5 分钟吗？")
            else -> tr("یک درس کوتاه فرانسه؟ ۵ دقیقه کافی است.", "A short French lesson? 5 minutes is enough.", "来一节简短的法语课？5 分钟就够。")
        }
        notify(applicationContext, "Cap TEF", text)
        return Result.success()
    }

    companion object {
        private const val CHANNEL = "reminders"
        private const val WORK = "reminders"

        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) { wm.cancelUniqueWork(WORK); return }
            val req = PeriodicWorkRequestBuilder<ReminderWorker>(4, TimeUnit.HOURS).setInitialDelay(3, TimeUnit.HOURS).build()
            wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun notify(context: Context, title: String, text: String) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("یادآوری تمرین", "Practice reminders", "练习提醒"), NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title).setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open).setAutoCancel(true).build()
            try { NotificationManagerCompat.from(context).notify(1, n) } catch (_: SecurityException) {}
        }
    }
}
