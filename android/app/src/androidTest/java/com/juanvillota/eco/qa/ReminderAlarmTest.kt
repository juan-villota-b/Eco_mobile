package com.juanvillota.eco.qa

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.juanvillota.eco.core.ReminderStore
import com.juanvillota.eco.platform.NotificationHelper
import com.juanvillota.eco.platform.ReminderScheduler
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end AlarmManager exercise: a reminder due in two seconds must be
 * removed from the store and surface as an active notification.
 *
 * The test grants SCHEDULE_EXACT_ALARM through appops first; without exact
 * alarms the scheduler degrades to inexact alarms and the timing assertion
 * would be meaningless, so the test is skipped in that case.
 */
@RunWith(AndroidJUnit4::class)
class ReminderAlarmTest {

    @get:Rule
    val notifications: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.POST_NOTIFICATIONS,
    )

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private var reminderId = -1

    @Before
    fun allowExactAlarms() {
        val packageName = context.packageName
        val descriptor = instrumentation.uiAutomation
            .executeShellCommand("appops set $packageName SCHEDULE_EXACT_ALARM allow")
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
        Thread.sleep(500)
        val manager = context.getSystemService(AlarmManager::class.java)
        Assume.assumeTrue(
            "SCHEDULE_EXACT_ALARM no permitido; se omitirá la prueba de alarma",
            manager.canScheduleExactAlarms(),
        )
    }

    @After
    fun cancelAlarm() {
        if (reminderId >= 0) {
            ReminderScheduler(context, ReminderStore(context)).cancel(reminderId)
        }
    }

    @Test
    fun dueReminderLeavesStoreAndPostsNotification() {
        val store = ReminderStore(context)
        val scheduler = ReminderScheduler(context, store)
        val reminder = store.addAt(
            "tomar agua QA",
            System.currentTimeMillis() + 2_000L,
        )
        reminderId = reminder.id
        scheduler.schedule(reminder)
        Log.i(TAG, "Programado recordatorio id=$reminderId para ${reminder.dueAt}")

        val manager = context.getSystemService(NotificationManager::class.java)
        val deadline = SystemClock.elapsedRealtime() + 15_000
        var pending = true
        var notified = false
        while (SystemClock.elapsedRealtime() < deadline) {
            pending = ReminderStore(context).pending().any { it.id == reminderId }
            notified = manager.activeNotifications.any { it.id == reminderId }
            if (!pending && notified) break
            Thread.sleep(250)
        }

        Log.i(TAG, "Resultado alarma id=$reminderId pending=$pending notified=$notified")
        assertTrue("El recordatorio $reminderId sigue pendiente en el store", !pending)
        assertTrue(
            "No hay notificación activa con id=$reminderId (canal ${NotificationHelper.CHANNEL_REMINDERS})",
            notified,
        )
        assertTrue(
            "POST_NOTIFICATIONS no está concedido",
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    private companion object {
        const val TAG = "EcoQaAlarm"
    }
}
