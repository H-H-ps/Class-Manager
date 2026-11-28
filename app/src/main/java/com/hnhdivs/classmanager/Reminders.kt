package com.hnhdivs.classmanager

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * التذكيرات تعتمد على AlarmManager (منبّه النظام المحلي)، لذلك تعمل بدون إنترنت
 * وحتى لو كان التطبيق مغلقاً. كل منبّه يُطلق مرة واحدة، وعند إطلاقه يُجدول
 * الموعد التالي (أسبوعياً للحصص الدائمة).
 */
object Reminders {
    const val CHANNEL_ID = "class_reminders"
    const val EXTRA_CLASS_ID = "class_id"
    const val TEST_ID = "__test__"
    private const val ACTION = "com.hnhdivs.classmanager.REMINDER"

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "تذكيرات الحصص",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "تنبيه قبل موعد الحصة بـ 30 دقيقة"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 250, 250, 250)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    /** وقت إطلاق التذكير القادم (قبل الحصة بـ 30 دقيقة) أو null إن لم يعد له معنى. */
    fun nextTriggerMillis(item: ClassItem, now: LocalDateTime = LocalDateTime.now()): Long? {
        val zone = ZoneId.systemDefault()
        if (item.temporary) {
            val t = item.start.minusMinutes(REMINDER_LEAD_MIN)
            return if (t.isAfter(now)) t.atZone(zone).toInstant().toEpochMilli() else null
        }
        val today = now.toLocalDate()
        for (i in 0..7) {
            val date = today.plusDays(i.toLong())
            if (dayIdOf(date) != item.dayId) continue
            val t = date.atTime(item.minuteOfDay / 60, item.minuteOfDay % 60)
                .minusMinutes(REMINDER_LEAD_MIN)
            if (t.isAfter(now)) return t.atZone(zone).toInstant().toEpochMilli()
        }
        return null
    }

    private fun pending(ctx: Context, classId: String): PendingIntent {
        val intent = Intent(ctx, ReminderReceiver::class.java).apply {
            action = ACTION
            data = Uri.parse("classmanager://class/$classId")
            putExtra(EXTRA_CLASS_ID, classId)
        }
        return PendingIntent.getBroadcast(
            ctx,
            classId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun setAlarm(ctx: Context, classId: String, triggerAt: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = pending(ctx, classId)
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    fun schedule(ctx: Context, item: ClassItem) {
        val trigger = nextTriggerMillis(item)
        if (trigger == null) {
            cancel(ctx, item.id)
            return
        }
        setAlarm(ctx, item.id, trigger)
    }

    fun cancel(ctx: Context, classId: String) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.cancel(pending(ctx, classId))
    }

    fun rescheduleAll(ctx: Context, classes: List<ClassItem>) {
        classes.forEach { schedule(ctx, it) }
    }

    /** إشعار تجريبي بعد دقيقة للتأكد أن التذكير يعمل بدون إنترنت. */
    fun scheduleTest(ctx: Context) {
        setAlarm(ctx, TEST_ID, System.currentTimeMillis() + 60_000L)
    }

    fun notify(ctx: Context, notificationId: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        ensureChannel(ctx)
        val open = PendingIntent.getActivity(
            ctx,
            0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(notificationId, n)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(Reminders.EXTRA_CLASS_ID) ?: return

        if (id == Reminders.TEST_ID) {
            Reminders.notify(context, 1, "اختبار التذكير ✅", "التذكيرات تعمل بدون إنترنت.")
            return
        }

        val item = Store.loadClasses(context).firstOrNull { it.id == id } ?: return
        val students = Store.loadStudents(context)
        val names = item.studentIds.mapNotNull { sid -> students.firstOrNull { it.id == sid }?.name }
        val who = if (item.groupName.isNotBlank()) "مجموعة ${item.groupName}" else names.joinToString("، ")
        val title = if (item.temporary) "موعد حصة مؤقتة قريب ⏱" else "موعد حصة قريب 📚"
        val body = "لديك حصة مع $who بعد نصف ساعة (الساعة ${formatTime(item.minuteOfDay)})."
        Reminders.notify(context, id.hashCode(), title, body)

        // الحصص الدائمة: جدولة الأسبوع القادم. المؤقتة تنتهي بعد إطلاقها.
        if (!item.temporary) Reminders.schedule(context, item)
    }
}

/** إعادة جدولة كل التذكيرات بعد إعادة تشغيل الهاتف أو تغيير الوقت/المنطقة الزمنية. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val now = LocalDateTime.now()
        val all = Store.loadClasses(context)
        val alive = all.filterNot { it.isExpired(now) }
        if (alive.size != all.size) Store.saveClasses(context, alive)
        Reminders.ensureChannel(context)
        Reminders.rescheduleAll(context, alive)
    }
}
