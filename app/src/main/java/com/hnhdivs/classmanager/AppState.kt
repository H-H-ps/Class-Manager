package com.hnhdivs.classmanager

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import kotlin.math.abs

class AppState(context: Context) {
    private val app: Context = context.applicationContext

    var students by mutableStateOf<List<Student>>(emptyList())
        private set
    var classes by mutableStateOf<List<ClassItem>>(emptyList())
        private set

    init {
        refresh()
    }

    /** يُستدعى عند فتح التطبيق/العودة إليه: يعيد التحميل ويحذف المنتهي ويعيد الجدولة. */
    fun refresh() {
        students = Store.loadStudents(app)
        classes = Store.loadClasses(app)
        purgeExpired()
        Reminders.rescheduleAll(app, classes)
    }

    /** حذف الحصص المؤقتة (ذات الحذف التلقائي) بعد مرور ساعة على موعدها. */
    fun purgeExpired() {
        val now = LocalDateTime.now()
        val expired = classes.filter { it.isExpired(now) }
        if (expired.isEmpty()) return
        expired.forEach { Reminders.cancel(app, it.id) }
        classes = classes.filterNot { it.isExpired(now) }
        Store.saveClasses(app, classes)
    }

    fun newId(): String = UUID.randomUUID().toString()

    fun student(id: String): Student? = students.firstOrNull { it.id == id }

    // ── الطلاب ──────────────────────────────────────────────────────────────
    fun addStudent(name: String): Student {
        val s = Student(id = newId(), name = name.trim())
        students = students + s
        Store.saveStudents(app, students)
        return s
    }

    fun updateStudent(updated: Student) {
        students = students.map { if (it.id == updated.id) updated else it }
        Store.saveStudents(app, students)
    }

    fun deleteStudent(id: String) {
        students = students.filterNot { it.id == id }
        val kept = mutableListOf<ClassItem>()
        classes.forEach { c ->
            if (id in c.studentIds) {
                val rest = c.studentIds - id
                if (rest.isEmpty()) Reminders.cancel(app, c.id) else kept.add(c.copy(studentIds = rest))
            } else {
                kept.add(c)
            }
        }
        classes = kept
        Store.saveStudents(app, students)
        Store.saveClasses(app, classes)
    }

    fun attendAll(classId: String) {
        val c = classes.firstOrNull { it.id == classId } ?: return
        students = students.map { if (it.id in c.studentIds) it.copy(attended = it.attended + 1) else it }
        Store.saveStudents(app, students)
    }

    // ── الحصص ───────────────────────────────────────────────────────────────
    /**
     * حفظ حصة جديدة أو معدّلة.
     * [names]: كل طلاب الحصة (id -> الاسم). الاسم الجديد يعدّل الطالب الموجود،
     * والـ id غير الموجود ينشئ طالباً جديداً.
     */
    fun saveClass(item: ClassItem, names: Map<String, String>) {
        val known = students.map { it.id }.toSet()
        val updated = students
            .map { s -> names[s.id]?.let { s.copy(name = it) } ?: s }
            .toMutableList()
        names.forEach { (id, name) -> if (id !in known) updated.add(Student(id = id, name = name)) }
        students = updated
        Store.saveStudents(app, students)

        classes = if (classes.any { it.id == item.id }) {
            classes.map { if (it.id == item.id) item else it }
        } else {
            classes + item
        }
        Store.saveClasses(app, classes)

        Reminders.cancel(app, item.id)
        Reminders.schedule(app, item)
    }

    fun deleteClass(id: String) {
        Reminders.cancel(app, id)
        classes = classes.filterNot { it.id == id }
        Store.saveClasses(app, classes)
    }

    fun setAutoDelete(id: String, value: Boolean) {
        classes = classes.map { if (it.id == id) it.copy(autoDelete = value) else it }
        Store.saveClasses(app, classes)
    }

    fun convertToPermanent(id: String) {
        var converted: ClassItem? = null
        classes = classes.map {
            if (it.id == id) {
                it.copy(temporary = false, epochDay = 0L, autoDelete = true).also { c -> converted = c }
            } else it
        }
        Store.saveClasses(app, classes)
        converted?.let {
            Reminders.cancel(app, it.id)
            Reminders.schedule(app, it)
        }
    }

    /** الحصص المتعارضة (قريبة من نفس الوقت بأقل من مدة الحصة) مع الموعد المطلوب. */
    fun conflictsFor(
        dayId: Int,
        minute: Int,
        temporary: Boolean,
        date: LocalDate,
        excludeId: String?,
    ): List<ClassItem> {
        val now = LocalDateTime.now()
        return classes.filter { c ->
            if (c.id == excludeId) return@filter false
            if (c.isPast(now)) return@filter false
            if (abs(c.minuteOfDay - minute) >= CLASS_DURATION_MIN) return@filter false
            when {
                !temporary && !c.temporary -> c.dayId == dayId
                temporary && !c.temporary -> c.dayId == dayIdOf(date)
                temporary && c.temporary -> c.date == date
                else -> false
            }
        }
    }

    // ── العدّادات ───────────────────────────────────────────────────────────
    /** الحصص الدائمة + المؤقتة التي تقع في الأسبوع الحالي (الأحد–السبت). */
    fun weeklyMinutes(): Int {
        val today = LocalDate.now()
        val weekStart = today.minusDays((today.dayOfWeek.value % 7).toLong())
        val weekEnd = weekStart.plusDays(6)
        val count = classes.count { !it.temporary || (it.date >= weekStart && it.date <= weekEnd) }
        return count * CLASS_DURATION_MIN
    }
}
