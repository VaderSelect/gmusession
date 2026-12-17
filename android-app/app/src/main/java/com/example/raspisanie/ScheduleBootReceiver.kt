package com.example.raspisanie

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ScheduleBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (AppStorage.loadNotificationsEnabled(context)) {
            NotificationHelper.scheduleUpcoming(
                context,
                AppStorage.loadSchedule(context),
                AppStorage.loadReminderMinutes(context)
            )
        }
    }
}
