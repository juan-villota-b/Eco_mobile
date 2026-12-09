package com.juanvillota.eco.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.juanvillota.eco.core.ReminderStore

/**
 * Fires when a reminder is due: removes it from the store, posts a
 * notification and notifies the running UI so it can speak the reminder.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REMINDER) return
        val id = intent.getIntExtra(EXTRA_ID, -1)
        val text = intent.getStringExtra(EXTRA_TEXT).orEmpty().ifBlank { "Recordatorio" }
        val kind = intent.getStringExtra(EXTRA_KIND).orEmpty().ifBlank { "recordatorio" }
        runCatching {
            val store = ReminderStore(context)
            if (id >= 0) store.cancelId(id)
        }.onFailure { Log.w(TAG, "No se pudo consumir el recordatorio", it) }

        NotificationHelper.showReminder(context, if (id >= 0) id else text.hashCode(), text, kind)
        context.sendBroadcast(
            Intent(ACTION_DUE).apply {
                setPackage(context.packageName)
                putExtra(EXTRA_ID, id)
                putExtra(EXTRA_TEXT, text)
                putExtra(EXTRA_KIND, kind)
            }
        )
    }

    companion object {
        private const val TAG = "EcoReminder"
        const val ACTION_REMINDER = "com.juanvillota.eco.REMINDER"
        const val ACTION_DUE = "com.juanvillota.eco.REMINDER_DUE"
        const val EXTRA_ID = "eco.reminder.id"
        const val EXTRA_TEXT = "eco.reminder.text"
        const val EXTRA_KIND = "eco.reminder.kind"
    }
}
