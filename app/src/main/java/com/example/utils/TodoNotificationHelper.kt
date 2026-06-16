package com.example.utils

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.data.TodoItem
import com.example.receiver.TodoReminderReceiver

object TodoNotificationHelper {
    fun scheduleReminder(context: Context, item: TodoItem) {
        val reminderTime = item.reminderTime ?: return
        if (reminderTime <= System.currentTimeMillis()) return

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, TodoReminderReceiver::class.java).apply {
            putExtra("todo_id", item.id)
            putExtra("todo_title", item.title)
            putExtra("todo_desc", item.description.ifEmpty { "Reminder for your task: ${item.title}" })
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            item.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            alarmManager.set(AlarmManager.RTC_WAKEUP, reminderTime, pendingIntent)
        } catch (e: SecurityException) {
            // Fallback for strict OS background restriction modes
            alarmManager.set(AlarmManager.RTC, reminderTime, pendingIntent)
        }
    }

    fun cancelReminder(context: Context, item: TodoItem) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, TodoReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            item.id,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }
}
