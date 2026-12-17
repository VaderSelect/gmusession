package com.example.raspisanie

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDateTime
import java.time.ZoneId

internal object NotificationHelper {
    private const val CHANNEL_ID = "schedule_reminders"
    private const val PREFS = "raspisanie_alarm_state"
    private const val KEY_ALARMS = "alarm_ids"
    private const val TEST_ALARM_ID = 991337

    fun showTest(context: Context): Boolean {
        createChannel(context)
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return false
        val notification = buildNotification(context, "Проверка уведомлений", "Уведомления приложения работают.")
        NotificationManagerCompat.from(context).notify(90001, notification)
        return true
    }

    fun scheduleUpcoming(context: Context, items: List<ScheduleItem>, leadMinutes: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val oldIds = prefs.getStringSet(KEY_ALARMS, emptySet()).orEmpty()
        oldIds.forEach { raw ->
            raw.toIntOrNull()?.let { id ->
                val oldIntent = PendingIntent.getBroadcast(
                    context, id, Intent(context, ScheduleNotificationReceiver::class.java),
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                oldIntent?.let { alarmManager.cancel(it); it.cancel() }
            }
        }
        val now = System.currentTimeMillis()
        val newIds = mutableSetOf<String>()
        items.forEach { item ->
            val triggerAt = LocalDateTime.of(item.date, item.startTime)
                .minusMinutes(leadMinutes.toLong())
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            if (triggerAt > now) {
                val requestId = (item.id xor (item.id ushr 32)).toInt()
                val intent = Intent(context, ScheduleNotificationReceiver::class.java).apply {
                    putExtra("title", item.title)
                    putExtra("message", "Начало в " + item.startTime + if (item.roomOrNote.isNotBlank()) " • " + item.roomOrNote else "")
                }
                val pending = PendingIntent.getBroadcast(
                    context, requestId, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                newIds.add(requestId.toString())
            }
        }
        prefs.edit().putStringSet(KEY_ALARMS, newIds).apply()
    }

    fun cancelScheduled(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getStringSet(KEY_ALARMS, emptySet()).orEmpty().forEach { raw ->
            raw.toIntOrNull()?.let { id ->
                val pending = PendingIntent.getBroadcast(
                    context, id, Intent(context, ScheduleNotificationReceiver::class.java),
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                pending?.let { alarmManager.cancel(it); it.cancel() }
            }
        }
        prefs.edit().remove(KEY_ALARMS).apply()
    }

    fun scheduleTestReminder(context: Context) {
        createChannel(context)
        val intent = Intent(context, ScheduleNotificationReceiver::class.java).apply {
            putExtra("title", "Тестовое напоминание")
            putExtra("message", "Проверка срабатывания напоминаний по времени прошла.")
        }
        val pending = PendingIntent.getBroadcast(
            context, TEST_ALARM_ID, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val at = System.currentTimeMillis() + 2 * 60 * 1000L
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
    }

    internal fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Напоминания расписания", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    internal fun buildNotification(context: Context, title: String, message: String): Notification {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val contentIntent = launch?.let {
            PendingIntent.getActivity(context, 90002, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, CHANNEL_ID)
            else Notification.Builder(context)
        builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(Notification.BigTextStyle().bigText(message))
            .setAutoCancel(true)
        if (contentIntent != null) builder.setContentIntent(contentIntent)
        return builder.build()
    }
}

class ScheduleNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NotificationHelper.createChannel(context)
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        val title = intent.getStringExtra("title") ?: "Напоминание о занятии"
        val message = intent.getStringExtra("message") ?: "Скоро начнётся событие по расписанию."
        val notification = NotificationHelper.buildNotification(context, title, message)
        NotificationManagerCompat.from(context).notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
    }
}
