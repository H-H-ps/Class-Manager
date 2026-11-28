package com.hnhdivs.classmanager

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.Collator
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale

/** مسودة طالب داخل نافذة إضافة/تعديل الحصة (الاسم قابل للتعديل). */
private class Draft(val id: String, name: String, val isNew: Boolean) {
    var name by mutableStateOf(name)
}

// ════════════════════════════════════════════════════════════════════════════
//  إضافة / تعديل حصة
// ════════════════════════════════════════════════════════════════════════════
@Composable
fun ClassEditorDialog(
    state: AppState,
    existing: ClassItem?,
    defaultDay: Int,
    onDismiss: () -> Unit,
) {
    val today = LocalDate.now()
    var temporary by remember { mutableStateOf(existing?.temporary ?: false) }
    var dayId by remember { mutableIntStateOf(existing?.dayId ?: defaultDay) }
    var date by remember {
        mutableStateOf(if (existing != null && existing.temporary) existing.date else nextDateFor(defaultDay))
    }
    var minute by remember {
        mutableIntStateOf(existing?.minuteOfDay ?: (((LocalTime.now().hour + 1) % 24) * 60))
    }
    var group by remember { mutableStateOf(existing?.groupName ?: "") }
    var autoDelete by remember { mutableStateOf(existing?.autoDelete ?: true) }
    val drafts = remember {
        mutableStateListOf<Draft>().also { list ->
            existing?.studentIds?.forEach { sid ->
                state.student(sid)?.let { list.add(Draft(it.id, it.name, false)) }
            }
        }
    }
    var quickName by remember { mutableStateOf("") }
    var conflicts by remember { mutableStateOf<List<ClassItem>>(emptyList()) }

    val h24 = minute / 60
    val m = minute % 60
    val h12 = if (h24 % 12 == 0) 12 else h24 % 12
    val effectiveDay = if (temporary) dayIdOf(date) else dayId

    val startsInPast = temporary && date.atTime(h24, m).plusMinutes(CLASS_DURATION_MIN.toLong())
        .isBefore(LocalDateTime.now())
    val blockedByPast = startsInPast && autoDelete
    val valid = drafts.isNotEmpty() && drafts.all { it.name.isNotBlank() } && !blockedByPast

    val collator = remember { Collator.getInstance(Locale("ar")) }
    val available = state.students
        .filter { s -> drafts.none { it.id == s.id } }
        .sortedWith { a, b -> collator.compare(a.name, b.name) }

    fun doSave() {
        val item = ClassItem(
            id = existing?.id ?: state.newId(),
            dayId = effectiveDay,
            minuteOfDay = minute,
            studentIds = drafts.map { it.id },
            groupName = if (drafts.size >= 2) group.trim() else "",
            temporary = temporary,
            epochDay = if (temporary) date.toEpochDay() else 0L,
            autoDelete = if (temporary) autoDelete else true,
        )
        state.saveClass(item, drafts.associate { it.id to it.name.trim() })
        onDismiss()
    }

    fun trySave() {
        val found = state.conflictsFor(effectiveDay, minute, temporary, date, existing?.id)
        if (found.isEmpty()) doSave() else conflicts = found
    }

    fun shiftDate(days: Long) {
        val n = date.plusDays(days)
        date = if (n.isBefore(today)) today else n
    }

    BigDialog(onDismiss) {
        Text(
            if (existing == null) "حصة جديدة" else "تعديل الحصة",
            color = Palette.Text,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
        )

        // نوع الحصة (عند الإضافة فقط)
        if (existing == null) {
            SectionLabel("نوع الحصة")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("دائمة (أسبوعية)", !temporary, Modifier.weight(1f)) { temporary = false }
                Pill("⏱ مؤقتة", temporary, Modifier.weight(1f), selectedColor = Palette.Amber) {
                    temporary = true
                    date = nextDateFor(dayId)
                }
            }
        } else if (existing.temporary) {
            SectionLabel("⏱ حصة مؤقتة")
        }

        // اليوم أو التاريخ
        if (!temporary) {
            SectionLabel("اليوم")
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DAYS.forEach { d ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (dayId == d.id) Palette.Blue else Palette.Bg)
                            .clickable { dayId = d.id }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            d.arabic,
                            color = if (dayId == d.id) Color.White else Palette.Sub,
                            fontSize = 9.sp,
                            maxLines = 1,
                            softWrap = false,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        } else {
            SectionLabel("تاريخ الحصة")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallBtn("»", Palette.Amber, enabled = date.minusDays(7) >= today) { shiftDate(-7) }
                SmallBtn("›", Palette.Amber, enabled = date.minusDays(1) >= today) { shiftDate(-1) }
                Text(
                    fullDateLabel(date),
                    color = Palette.Text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                SmallBtn("‹", Palette.Amber) { shiftDate(1) }
                SmallBtn("«", Palette.Amber) { shiftDate(7) }
            }
        }

        // الوقت
        SectionLabel("الوقت")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Stepper(
                "ساعة", h12.toString(),
                onUp = { minute = (minute + 60) % 1440 },
                onDown = { minute = (minute - 60 + 1440) % 1440 },
            )
            Text(":", color = Palette.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp))
            Stepper(
                "دقيقة", fmt("%02d", m),
                onUp = { minute = h24 * 60 + (m + 5) % 60 },
                onDown = { minute = h24 * 60 + (m - 5 + 60) % 60 },
            )
            Spacer(Modifier.width(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("ص", h24 < 12, selectedColor = Palette.Blue) { minute = (h24 % 12) * 60 + m }
                Pill("م", h24 >= 12, selectedColor = Palette.Blue) { minute = (h24 % 12 + 12) * 60 + m }
            }
        }

        // خيارات الحصة المؤقتة
        if (temporary) {
            SectionLabel("خيارات المؤقتة")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Palette.Amber.copy(alpha = 0.10f))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("حذف تلقائي بعد ساعة من موعدها", color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (autoDelete) "ستُحذف الحصة وحدها بعد انتهائها" else "ستبقى الحصة محفوظة بعد انتهائها",
                        color = Palette.Sub,
                        fontSize = 12.sp,
                    )
                }
                Switch(checked = autoDelete, onCheckedChange = { autoDelete = it })
            }
            if (blockedByPast) {
                Text(
                    "⚠️ هذا الموعد انتهى بالفعل وسيُحذف فوراً. غيّر التاريخ/الوقت أو أوقف الحذف التلقائي.",
                    color = Palette.Red,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        // الطلاب (مجموعة)
        SectionLabel("الطلاب (يمكن إضافة أكثر من طالب لتكوين مجموعة)")
        drafts.forEachIndexed { index, d ->
            Row(
                modifier = Modifier.padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = d.name,
                    onValueChange = { d.name = it },
                    singleLine = true,
                    label = { Text(if (d.isNew) "طالب جديد" else "اسم الطالب (قابل للتعديل)") },
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { drafts.removeAt(index) }) {
                    Icon(Icons.Default.Close, contentDescription = "إزالة", tint = Palette.Red)
                }
            }
        }
        if (drafts.size >= 2) {
            OutlinedTextField(
                value = group,
                onValueChange = { group = it },
                singleLine = true,
                label = { Text("اسم المجموعة (اختياري)") },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (available.isNotEmpty()) {
            SectionLabel("إضافة طالب موجود")
            available.forEach { s ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Palette.Bg)
                        .clickable { drafts.add(Draft(s.id, s.name, false)) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(avatarColor(s.id)),
                        contentAlignment = Alignment.Center,
                    ) { Text(s.name.take(1), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(10.dp))
                    Text(s.name, color = Palette.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text("+", color = Palette.Blue, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        SectionLabel("طالب جديد")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = quickName,
                onValueChange = { quickName = it },
                singleLine = true,
                label = { Text("اسم الطالب") },
                modifier = Modifier.weight(1f),
            )
            ActionButton("إضافة", Palette.Green, enabled = quickName.isNotBlank()) {
                drafts.add(Draft(state.newId(), quickName.trim(), true))
                quickName = ""
            }
        }

        Spacer(Modifier.size(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionButton("إلغاء", Palette.Card2, Modifier.weight(1f), textColor = Palette.Sub) { onDismiss() }
            ActionButton("حفظ", Palette.Blue, Modifier.weight(1f), enabled = valid) { trySave() }
        }
    }

    if (conflicts.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { conflicts = emptyList() },
            containerColor = Palette.Card,
            title = { Text("⚠️ تنبيه: تضارب في المواعيد", color = Palette.Amber) },
            text = {
                Text(
                    "يوجد حصة في نفس الوقت تقريباً:\n" +
                        conflicts.joinToString("\n") {
                            "• ${it.title(state.students)} — ${formatTime(it.minuteOfDay)}" +
                                if (it.temporary) " (مؤقتة ${shortDate(it.date)})" else ""
                        } +
                        "\n\nهل تريد المتابعة والحفظ رغم ذلك؟",
                    color = Palette.Text,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    conflicts = emptyList()
                    doSave()
                }) { Text("متابعة", color = Palette.Amber, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { conflicts = emptyList() }) { Text("رجوع", color = Palette.Sub) }
            },
        )
    }
}

// ════════════════════════════════════════════════════════════════════════════
//  تفاصيل الحصة (عند النقر عليها)
// ════════════════════════════════════════════════════════════════════════════
@Composable
fun ClassDetailDialog(
    state: AppState,
    classId: String,
    onDismiss: () -> Unit,
    onEdit: (String) -> Unit,
) {
    val item = state.classes.firstOrNull { it.id == classId }
    if (item == null) {
        LaunchedEffect(classId) { onDismiss() }
        return
    }
    var confirmDelete by remember { mutableStateOf(false) }
    var convertConflicts by remember { mutableStateOf<List<ClassItem>>(emptyList()) }
    val members = item.studentIds.mapNotNull { state.student(it) }
    val past = item.isPast(LocalDateTime.now())

    BigDialog(onDismiss) {
        Text(
            item.title(state.students).ifBlank { "حصة" },
            color = Palette.Text,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            if (item.temporary) "${fullDateLabel(item.date)} · ${formatTime(item.minuteOfDay)}"
            else "${dayName(item.dayId)} · ${formatTime(item.minuteOfDay)} (أسبوعياً)",
            color = Palette.Sub,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 2.dp),
        )

        if (item.temporary) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Palette.Amber.copy(alpha = 0.10f))
                    .padding(12.dp),
            ) {
                Text(
                    if (past) "⏱ حصة مؤقتة (انتهت)" else "⏱ حصة مؤقتة",
                    color = Palette.Amber,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("حذف تلقائي بعد ساعة من موعدها", color = Palette.Text, fontSize = 13.sp)
                        Text(
                            if (item.autoDelete) "أوقفه للإبقاء على الحصة بدون حذف" else "الحصة ستبقى ولن تُحذف",
                            color = Palette.Sub,
                            fontSize = 11.sp,
                        )
                    }
                    Switch(
                        checked = item.autoDelete,
                        onCheckedChange = { state.setAutoDelete(item.id, it) },
                    )
                }
                ActionButton(
                    "تحويلها إلى حصة دائمة (أسبوعية)",
                    Palette.Amber,
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    textColor = Color.Black,
                ) {
                    val c = state.conflictsFor(item.dayId, item.minuteOfDay, false, item.date, item.id)
                    if (c.isEmpty()) state.convertToPermanent(item.id) else convertConflicts = c
                }
            }
        }

        Row(
            modifier = Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ActionButton("✏️ تعديل", Palette.Card2, Modifier.weight(1f), textColor = Palette.Text) { onEdit(item.id) }
            ActionButton("🗑 حذف", Color(0xFF2B1620), Modifier.weight(1f), textColor = Palette.Red) { confirmDelete = true }
        }

        ActionButton(
            if (members.size > 1) "✓ تسجيل حضور الجميع (+1 حصة)" else "✓ تسجيل حضور الحصة (+1)",
            Palette.Green,
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
        ) { state.attendAll(item.id) }

        SectionLabel("الطلاب")
        members.forEach { s ->
            StudentPanel(state, s)
            Spacer(Modifier.size(10.dp))
        }

        ActionButton("إغلاق", Palette.Card2, Modifier.fillMaxWidth(), textColor = Palette.Sub) { onDismiss() }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Palette.Card,
            title = { Text("حذف الحصة", color = Palette.Text) },
            text = { Text("هل أنت متأكد من حذف هذه الحصة؟ (لن يُحذف الطلاب)", color = Palette.Sub) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    state.deleteClass(item.id)
                    onDismiss()
                }) { Text("حذف", color = Palette.Red, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("إلغاء", color = Palette.Sub) }
            },
        )
    }

    if (convertConflicts.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { convertConflicts = emptyList() },
            containerColor = Palette.Card,
            title = { Text("⚠️ تنبيه: تضارب في المواعيد", color = Palette.Amber) },
            text = {
                Text(
                    "عند تحويلها لدائمة ستتزامن مع:\n" +
                        convertConflicts.joinToString("\n") { "• ${it.title(state.students)} — ${formatTime(it.minuteOfDay)}" } +
                        "\n\nهل تريد المتابعة؟",
                    color = Palette.Text,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    convertConflicts = emptyList()
                    state.convertToPermanent(item.id)
                }) { Text("متابعة", color = Palette.Amber, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { convertConflicts = emptyList() }) { Text("رجوع", color = Palette.Sub) }
            },
        )
    }
}

// ════════════════════════════════════════════════════════════════════════════
//  بطاقة الطالب: السعر + الحصص المأخوذة/المدفوعة + ما عليه
// ════════════════════════════════════════════════════════════════════════════
@Composable
fun StudentPanel(
    state: AppState,
    student: Student,
    manage: Boolean = false,
    onDeleted: () -> Unit = {},
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val balance = student.balance

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.Bg)
            .padding(12.dp),
    ) {
        if (manage) {
            var name by remember(student.id) { mutableStateOf(student.name) }
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    if (it.isNotBlank()) state.updateStudent(student.copy(name = it.trim()))
                },
                singleLine = true,
                label = { Text("اسم الطالب") },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(avatarColor(student.id)),
                    contentAlignment = Alignment.Center,
                ) { Text(student.name.take(1), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(10.dp))
                Text(student.name, color = Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }

        OutlinedTextField(
            value = if (student.price == 0L) "" else student.price.toString(),
            onValueChange = { v ->
                val digits = v.filter { it.isDigit() }.take(9)
                state.updateStudent(student.copy(price = digits.toLongOrNull() ?: 0L))
            },
            singleLine = true,
            label = { Text("سعر الحصة ($CURRENCY)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
        )

        CounterRow(
            "الحصص المأخوذة", student.attended, Palette.Blue,
            onMinus = { state.updateStudent(student.copy(attended = maxOf(0, student.attended - 1))) },
            onPlus = { state.updateStudent(student.copy(attended = student.attended + 1)) },
        )
        CounterRow(
            "الحصص المدفوعة", student.paid, Palette.Green,
            onMinus = { state.updateStudent(student.copy(paid = maxOf(0, student.paid - 1))) },
            onPlus = { state.updateStudent(student.copy(paid = student.paid + 1)) },
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MiniStat("المستحق", formatMoney(student.owed), Palette.Text, Modifier.weight(1f))
            MiniStat("المدفوع", formatMoney(student.paidAmount), Palette.Green, Modifier.weight(1f))
            MiniStat(
                if (balance < 0) "سلفة" else "المتبقي",
                formatMoney(kotlin.math.abs(balance)),
                if (balance > 0) Palette.Red else Palette.Green,
                Modifier.weight(1f),
            )
        }
        if (balance < 0 && student.price > 0) {
            Text(
                "الطالب دفع ثمن ${student.paid - student.attended} حصص مقدماً",
                color = Palette.Green,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        if (manage) {
            ActionButton(
                "🗑 حذف الطالب",
                Color(0xFF2B1620),
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                textColor = Palette.Red,
            ) { confirmDelete = true }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Palette.Card,
            title = { Text("حذف الطالب", color = Palette.Text) },
            text = {
                Text(
                    "سيُحذف ${student.name} من كل الحصص، والحصص التي لا يبقى فيها أحد ستُحذف أيضاً. متابعة؟",
                    color = Palette.Sub,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    state.deleteStudent(student.id)
                    onDeleted()
                }) { Text("حذف", color = Palette.Red, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("إلغاء", color = Palette.Sub) }
            },
        )
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Palette.Card)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = Palette.Sub, fontSize = 11.sp)
        Text(value, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(CURRENCY, color = Palette.Sub, fontSize = 10.sp)
    }
}

// ════════════════════════════════════════════════════════════════════════════
//  نافذة طالب (من قسم كل الطلاب)
// ════════════════════════════════════════════════════════════════════════════
@Composable
fun StudentDialog(state: AppState, studentId: String, onDismiss: () -> Unit) {
    val student = state.student(studentId)
    if (student == null) {
        LaunchedEffect(studentId) { onDismiss() }
        return
    }
    val classes = state.classes
        .filter { studentId in it.studentIds }
        .sortedWith(compareBy<ClassItem>({ it.dayId }, { it.minuteOfDay }))

    BigDialog(onDismiss) {
        StudentPanel(state, student, manage = true, onDeleted = onDismiss)

        SectionLabel("مواعيد الحصص")
        if (classes.isEmpty()) {
            Text("لا توجد حصص مسجلة لهذا الطالب", color = Palette.Sub, fontSize = 13.sp)
        } else {
            classes.forEach { c ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Palette.Bg)
                        .padding(10.dp),
                ) {
                    Text(
                        if (c.temporary) "⏱ ${fullDateLabel(c.date)}" else dayName(c.dayId),
                        color = if (c.temporary) Palette.Amber else Palette.Text,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(formatTime(c.minuteOfDay), color = Palette.Sub, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.size(12.dp))
        ActionButton("إغلاق", Palette.Card2, Modifier.fillMaxWidth(), textColor = Palette.Sub) { onDismiss() }
    }
}

@Composable
fun AddStudentDialog(state: AppState, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    BigDialog(onDismiss) {
        Text("طالب جديد", color = Palette.Text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            singleLine = true,
            label = { Text("اسم الطالب") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
        )
        Row(
            modifier = Modifier.padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ActionButton("إلغاء", Palette.Card2, Modifier.weight(1f), textColor = Palette.Sub) { onDismiss() }
            ActionButton("إضافة", Palette.Blue, Modifier.weight(1f), enabled = name.isNotBlank()) {
                state.addStudent(name)
                onDismiss()
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════════
//  حول التطبيق
// ════════════════════════════════════════════════════════════════════════════
@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Card,
        title = { Text("مدير الحصص", color = Palette.Text, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("الإصدار 4.0.0", color = Palette.Sub, fontSize = 12.sp)
                Spacer(Modifier.size(12.dp))
                Text(
                    "تطوير الأستاذ حسن بسام حسن",
                    color = Palette.Text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text("مدرّس اللغة الإنكليزية", color = Palette.Text, fontSize = 13.sp)
                Text("شركة H&H", color = Palette.Blue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.size(14.dp))
                Text(
                    "التذكيرات قبل موعد الحصة بـ 30 دقيقة تعمل بدون إنترنت. للتأكد: اضغط «اختبار التذكير» ثم أغلق التطبيق وانتظر دقيقة.",
                    color = Palette.Sub,
                    fontSize = 12.sp,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق", color = Palette.Blue) }
        },
        dismissButton = {
            TextButton(onClick = {
                Reminders.scheduleTest(ctx)
                Toast.makeText(ctx, "سيصلك إشعار تجريبي بعد دقيقة", Toast.LENGTH_LONG).show()
            }) { Text("🔔 اختبار التذكير", color = Palette.Amber) }
        },
    )
}
