package com.hnhdivs.classmanager

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/** مدة الحصة الافتراضية بالدقائق (تُستخدم للتضارب وللحذف التلقائي وحساب الساعات). */
const val CLASS_DURATION_MIN = 60

/** التذكير قبل موعد الحصة بـ 30 دقيقة. */
const val REMINDER_LEAD_MIN = 30L

const val CURRENCY = "ل.س"

data class Student(
    val id: String,
    val name: String,
    val price: Long = 0L,
    val attended: Int = 0,
    val paid: Int = 0,
) {
    val owed: Long get() = price * attended
    val paidAmount: Long get() = price * paid

    /** موجب = عليه دفع، سالب = سلفة. */
    val balance: Long get() = owed - paidAmount
}

data class ClassItem(
    val id: String,
    /** 1 = الأحد ... 7 = السبت */
    val dayId: Int,
    val minuteOfDay: Int,
    val studentIds: List<String>,
    val groupName: String = "",
    val temporary: Boolean = false,
    /** للحصص المؤقتة فقط: تاريخ الحصة (LocalDate.toEpochDay) */
    val epochDay: Long = 0L,
    /** للحصص المؤقتة فقط: حذف تلقائي بعد ساعة من موعدها */
    val autoDelete: Boolean = true,
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(epochDay)
    val start: LocalDateTime get() = date.atTime(minuteOfDay / 60, minuteOfDay % 60)

    fun isExpired(now: LocalDateTime): Boolean =
        temporary && autoDelete && now.isAfter(start.plusMinutes(CLASS_DURATION_MIN.toLong()))

    fun isPast(now: LocalDateTime): Boolean =
        temporary && now.isAfter(start.plusMinutes(CLASS_DURATION_MIN.toLong()))

    fun title(students: List<Student>): String {
        if (groupName.isNotBlank()) return groupName
        return studentIds
            .mapNotNull { id -> students.firstOrNull { it.id == id }?.name }
            .joinToString("، ")
    }
}

class DayInfo(val id: Int, val arabic: String)

val DAYS = listOf(
    DayInfo(1, "الأحد"),
    DayInfo(2, "الإثنين"),
    DayInfo(3, "الثلاثاء"),
    DayInfo(4, "الأربعاء"),
    DayInfo(5, "الخميس"),
    DayInfo(6, "الجمعة"),
    DayInfo(7, "السبت"),
)

fun dayName(dayId: Int): String = DAYS.firstOrNull { it.id == dayId }?.arabic ?: ""

/** الأحد = 1 ... السبت = 7 */
fun dayIdOf(date: LocalDate): Int = date.dayOfWeek.value % 7 + 1

fun dayOfWeekOf(dayId: Int): DayOfWeek = DayOfWeek.of((dayId + 5) % 7 + 1)

fun todayDayId(): Int = dayIdOf(LocalDate.now())

/** أقرب تاريخ (اليوم أو بعده) يوافق يوم الأسبوع المطلوب. */
fun nextDateFor(dayId: Int): LocalDate {
    val today = LocalDate.now()
    for (i in 0..6) {
        val d = today.plusDays(i.toLong())
        if (dayIdOf(d) == dayId) return d
    }
    return today
}

fun fmt(pattern: String, vararg args: Any): String = String.format(Locale.US, pattern, *args)

fun formatTime(minuteOfDay: Int): String {
    val h = minuteOfDay / 60
    val m = minuteOfDay % 60
    val suffix = if (h >= 12) "م" else "ص"
    val h12 = if (h % 12 == 0) 12 else h % 12
    return fmt("%d:%02d %s", h12, m, suffix)
}

fun formatMoney(n: Long): String = fmt("%,d", n)

fun shortDate(date: LocalDate): String = fmt("%02d/%02d", date.dayOfMonth, date.monthValue)

fun fullDateLabel(date: LocalDate): String =
    "${dayName(dayIdOf(date))} ${fmt("%02d/%02d/%d", date.dayOfMonth, date.monthValue, date.year)}"
