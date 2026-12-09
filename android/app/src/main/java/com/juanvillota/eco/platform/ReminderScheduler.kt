package com.juanvillota.eco.platform

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.juanvillota.eco.core.Reminder
import com.juanvillota.eco.core.ReminderStore

/**
 * Schedules reminders on AlarmManager. Exact alarms are used when the system
 * allows them; otherwise the app degrades to inexact alarms without failing.
 */
class ReminderScheduler(
    private val context: Context,
    private val store: ReminderStore,
) {
    private val alarmManager: AlarmManager? =
        context.getSystemService(AlarmManager::class.java)

    fun schedule(reminder: Reminder) {
        val manager = alarmManager ?: return
        val triggerAt = maxOf(System.currentTimeMillis() + 1_000L, reminder.dueAt)
        val pending = pendingIntent(reminder.id, reminder.text, reminder.kind)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            manager.canScheduleExactAlarms()
        runCatching {
            if (exact) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        }.onFailure {
            runCatching {
                manager.set(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        }
    }

    fun cancel(id: Int) {
        alarmManager?.cancel(pendingIntent(id, "", "recordatorio"))
    }

    fun rescheduleAll() {
        store.pending().forEach(::schedule)
    }

    private fun pendingIntent(id: Int, text: String, kind: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_REMINDER
            putExtra(ReminderReceiver.EXTRA_ID, id)
            putExtra(ReminderReceiver.EXTRA_TEXT, text)
            putExtra(ReminderReceiver.EXTRA_KIND, kind)
        }
        return PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
