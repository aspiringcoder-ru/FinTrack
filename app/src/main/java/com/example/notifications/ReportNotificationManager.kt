package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.ReportPeriod
import com.example.data.model.ReportSchedule
import java.util.Calendar

object ReportNotificationManager {
    const val CHANNEL_ID = "fintrek_reports_channel"
    private const val PREFS_NAME = "fintrek_report_cache"
    private const val KEY_LATEST_TITLE = "latest_title"
    private const val KEY_LATEST_BODY = "latest_body"

    const val EXTRA_SCHEDULE_ID = "extra_schedule_id"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_PERIOD = "extra_period"
    const val EXTRA_HOUR = "extra_hour"
    const val EXTRA_MINUTE = "extra_minute"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Финансовые отчёты",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Настраиваемые сводные отчёты о доходах и расходах"
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun cacheLatestSummary(context: Context, title: String, body: String) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LATEST_TITLE, title)
            .putString(KEY_LATEST_BODY, body)
            .apply()
    }

    fun sendNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
    ): Boolean {
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("FinTrack")
            .setContentText("Финансовый отчёт готов")
            .build()

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setContentIntent(contentPending)
            .setAutoCancel(true)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun scheduleReport(context: Context, schedule: ReportSchedule) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val requestCode = schedule.id.hashCode()
        val intent = Intent(context, ReportAlarmReceiver::class.java).apply {
            putExtra(EXTRA_SCHEDULE_ID, schedule.id)
            putExtra(EXTRA_TITLE, schedule.title)
            putExtra(EXTRA_PERIOD, schedule.periodType)
            putExtra(EXTRA_HOUR, schedule.hour)
            putExtra(EXTRA_MINUTE, schedule.minute)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        if (!schedule.enabled) {
            alarmManager.cancel(pending)
            return
        }

        val triggerMs = computeNextTriggerMs(schedule.period, schedule.hour, schedule.minute)
        val intervalMs = when (schedule.period) {
            ReportPeriod.DAY -> AlarmManager.INTERVAL_DAY
            ReportPeriod.WEEK -> AlarmManager.INTERVAL_DAY * 7L
            ReportPeriod.MONTH -> AlarmManager.INTERVAL_DAY * 30L
            ReportPeriod.YEAR -> AlarmManager.INTERVAL_DAY * 365L
            ReportPeriod.CUSTOM -> AlarmManager.INTERVAL_DAY * 7L
        }

        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            triggerMs,
            intervalMs,
            pending,
        )

        // Save schedule metadata for boot reschedule
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existingIds = prefs.getStringSet("active_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
        existingIds.add(schedule.id)
        prefs.edit()
            .putStringSet("active_ids", existingIds)
            .putString("meta_${schedule.id}", "${schedule.title}|${schedule.periodType}|${schedule.hour}|${schedule.minute}")
            .apply()
    }

    fun cancelReport(context: Context, scheduleId: String) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, ReportAlarmReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            scheduleId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.cancel(pending)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existingIds = prefs.getStringSet("active_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
        existingIds.remove(scheduleId)
        prefs.edit().putStringSet("active_ids", existingIds).remove("meta_$scheduleId").apply()
    }

    private fun computeNextTriggerMs(period: ReportPeriod, hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= System.currentTimeMillis()) {
            when (period) {
                ReportPeriod.DAY -> cal.add(Calendar.DAY_OF_YEAR, 1)
                ReportPeriod.WEEK, ReportPeriod.CUSTOM -> cal.add(Calendar.DAY_OF_YEAR, 7)
                ReportPeriod.MONTH -> cal.add(Calendar.MONTH, 1)
                ReportPeriod.YEAR -> cal.add(Calendar.YEAR, 1)
            }
        }
        return cal.timeInMillis
    }

    internal fun readCachedSummary(context: Context): Pair<String, String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val title = prefs.getString(KEY_LATEST_TITLE, "FinTrack — Финансовый отчёт") ?: "FinTrack — Финансовый отчёт"
        val body = prefs.getString(KEY_LATEST_BODY, "Откройте приложение, чтобы посмотреть актуальную сводку доходов и расходов.")
            ?: "Откройте приложение, чтобы посмотреть актуальную сводку доходов и расходов."
        return title to body
    }

    internal fun rescheduleFromCache(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ids = prefs.getStringSet("active_ids", emptySet()) ?: return
        ids.forEach { id ->
            val raw = prefs.getString("meta_$id", null) ?: return@forEach
            val parts = raw.split("|")
            if (parts.size == 4) {
                scheduleReport(
                    context,
                    ReportSchedule(
                        id = id,
                        title = parts[0],
                        periodType = parts[1],
                        hour = parts[2].toIntOrNull() ?: 20,
                        minute = parts[3].toIntOrNull() ?: 0,
                        enabled = true,
                    )
                )
            }
        }
    }
}

class ReportAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scheduleId = intent.getStringExtra(ReportNotificationManager.EXTRA_SCHEDULE_ID) ?: "report"
        val title = intent.getStringExtra(ReportNotificationManager.EXTRA_TITLE)
        val (cachedTitle, cachedBody) = ReportNotificationManager.readCachedSummary(context)
        ReportNotificationManager.sendNotification(
            context = context,
            notificationId = scheduleId.hashCode(),
            title = title ?: cachedTitle,
            body = cachedBody,
        )
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            ReportNotificationManager.rescheduleFromCache(context)
        }
    }
}
