package com.example.receiver

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.example.MainActivity

class TodoReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return

        val todoId = intent.getIntExtra("todo_id", 0)
        val action = intent.action

        when (action) {
            "com.example.receiver.ACTION_SNOOZE" -> {
                stopRingtone()
                
                val todoTitle = intent.getStringExtra("todo_title") ?: "Todo Reminder"
                val todoText = intent.getStringExtra("todo_desc") ?: "You have a task scheduled."
                scheduleSnooze(context, todoId, todoTitle, todoText)

                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.cancel(todoId)

                Toast.makeText(context, "Alarm snoozed for 5 minutes", Toast.LENGTH_SHORT).show()
            }
            "com.example.receiver.ACTION_DISMISS" -> {
                stopRingtone()

                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.cancel(todoId)

                Toast.makeText(context, "Alarm turned off", Toast.LENGTH_SHORT).show()
            }
            else -> {
                triggerAlarm(context, intent, todoId)
            }
        }
    }

    private fun triggerAlarm(context: Context, intent: Intent, todoId: Int) {
        val todoTitle = intent.getStringExtra("todo_title") ?: "Todo Reminder"
        val todoText = intent.getStringExtra("todo_desc") ?: "You have a task scheduled."

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "todo_alarms_channel"

        val alarmSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val channel = NotificationChannel(
                channelId,
                "Task Alarms & Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Louder and persistent notifications for scheduled task alarms"
                setSound(alarmSoundUri, audioAttributes)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 1000, 500, 1000, 500, 1000)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val clickIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            todoId,
            clickIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Prep action intents for Snooze and Dismiss
        val snoozeIntent = Intent(context, TodoReminderReceiver::class.java).apply {
            action = "com.example.receiver.ACTION_SNOOZE"
            putExtra("todo_id", todoId)
            putExtra("todo_title", todoTitle)
            putExtra("todo_desc", todoText)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            todoId + 100000,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, TodoReminderReceiver::class.java).apply {
            action = "com.example.receiver.ACTION_DISMISS"
            putExtra("todo_id", todoId)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            todoId + 200000,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val iconRes = android.R.drawable.ic_lock_idle_alarm

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(iconRes)
            .setContentTitle("⏰ Task Alarm Reminder")
            .setContentText("$todoTitle - $todoText")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setSound(alarmSoundUri)
            .setVibrate(longArrayOf(0, 1000, 500, 1000, 500, 1000))
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_lock_power_off, "Snooze (5m)", snoozePendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Turn Off", dismissPendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(todoId, notification)

        try {
            stopRingtone()
            val ringtone = RingtoneManager.getRingtone(context, alarmSoundUri)
            ringtone?.let {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    it.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                }
                currentRingtone = it
                it.play()
                
                // Play for 30 seconds then stop automatic
                Handler(Looper.getMainLooper()).postDelayed({
                    if (it.isPlaying) {
                        it.stop()
                    }
                    if (currentRingtone == it) {
                        currentRingtone = null
                    }
                }, 30000)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun scheduleSnooze(context: Context, id: Int, title: String, desc: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, TodoReminderReceiver::class.java).apply {
            putExtra("todo_id", id)
            putExtra("todo_title", title)
            putExtra("todo_desc", desc)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Snooze for 5 minutes
        val triggerTime = System.currentTimeMillis() + 300000

        try {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
        } catch (e: SecurityException) {
            alarmManager.set(AlarmManager.RTC, triggerTime, pendingIntent)
        }
    }

    companion object {
        private var currentRingtone: Ringtone? = null

        fun stopRingtone() {
            try {
                currentRingtone?.let {
                    if (it.isPlaying) {
                        it.stop()
                    }
                }
                currentRingtone = null
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
