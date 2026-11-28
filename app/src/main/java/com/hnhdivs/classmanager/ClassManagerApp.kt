package com.hnhdivs.classmanager

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.text.Collator
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import kotlinx.coroutines.delay

private fun visibleOn(c: ClassItem, dayId: Int, today: LocalDate): Boolean {
    if (c.dayId != dayId) return false
    if (!c.temporary) return true
    // المؤقتة: القادمة، أو الماضية التي اخترت الإبقاء عليها
    return c.date >= today || !c.autoDelete
}

@Composable
fun ClassManagerApp(state: AppState) {
    val ctx = LocalContext.current
    val today = LocalDate.now()

    // 5) عند فتح التطبيق: يفتح مباشرة على حصص اليوم الحالي
    var selectedDay by remember { mutableIntStateOf(todayDayId()) }

    var editorOpen by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var detailClassId by remember { mutableStateOf<String?>(null) }
    var detailStudentId by remember { mutableStateOf<String?>(null) }
    var showAbout by remember { mutableStateOf(false) }
    var showAddStudent by remember { mutableStateOf(false) }
    var studentsExpanded by remember { mutableStateOf(false) }

    // صلاحية الإشعارات (أندرويد 13+)
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // حذف الحصص المؤقتة المنتهية تلقائياً أثناء بقاء التطبيق مفتوحاً
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            state.purgeExpired()
        }
    }

    val dayClasses = state.classes
        .filter { visibleOn(it, selectedDay, today) }
        .sortedWith(compareBy<ClassItem>({ it.minuteOfDay }, { if (it.temporary) it.epochDay else 0L }))

    val collator = remember { Collator.getInstance(Locale("ar")) }
    val sortedStudents = state.students.sortedWith { a, b -> collator.compare(a.name, b.name) }

    Scaffold(
        containerColor = Palette.Bg,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingId = null
                    editorOpen = true
                },
                containerColor = Palette.Blue,
                contentColor = Color.White,
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("حصة جديدة", fontWeight = FontWeight.Bold)
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                HeaderBlock(
                    studentCount = state.students.size,
                    weeklyMinutes = state.weeklyMinutes(),
                    onInfo = { showAbout = true },
                )
            }
            item {
                DayStrip(
                    selected = selectedDay,
                    todayId = todayDayId(),
                    countFor = { id -> state.classes.count { visibleOn(it, id, today) } },
                    onSelect = { selectedDay = it },
                )
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "حصص يوم ${dayName(selectedDay)}",
                        color = Palette.Text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${dayClasses.size} حصة", color = Palette.Sub, fontSize = 13.sp)
                }
            }

            if (dayClasses.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("📚", fontSize = 40.sp)
                        Text("لا توجد حصص في هذا اليوم", color = Palette.Text, fontSize = 15.sp)
                        Text("اضغط «حصة جديدة» لإضافة حصة", color = Palette.Sub, fontSize = 12.sp)
                    }
                }
            }

            items(dayClasses, key = { it.id }) { c ->
                ClassCard(c, state.students) { detailClassId = c.id }
            }

            // قسم الطلاب في نفس الصفحة (بدون تبويب منفصل)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Palette.Card)
                        .clickable { studentsExpanded = !studentsExpanded }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "كل الطلاب (${state.students.size})",
                        color = Palette.Text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(if (studentsExpanded) "▲" else "▼", color = Palette.Sub, fontSize = 13.sp)
                }
            }
            if (studentsExpanded) {
                items(sortedStudents, key = { "s_" + it.id }) { s ->
                    StudentRow(s) { detailStudentId = s.id }
                }
                item {
                    ActionButton(
                        text = "+ إضافة طالب",
                        color = Palette.Card2,
                        textColor = Palette.Blue,
                        modifier = Modifier.fillMaxWidth(),
                    ) { showAddStudent = true }
                }
            }

            item {
                Text(
                    "تطوير الأستاذ حسن بسام حسن\nمدرس اللغة الإنكليزية • شركة H&H",
                    color = Palette.Sub,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp),
                )
            }
        }
    }

    // ── النوافذ ─────────────────────────────────────────────────────────────
    if (editorOpen) {
        ClassEditorDialog(
            state = state,
            existing = editingId?.let { id -> state.classes.firstOrNull { it.id == id } },
            defaultDay = selectedDay,
            onDismiss = { editorOpen = false },
        )
    }
    detailClassId?.let { id ->
        ClassDetailDialog(
            state = state,
            classId = id,
            onDismiss = { detailClassId = null },
            onEdit = {
                editingId = it
                editorOpen = true
                detailClassId = null
            },
        )
    }
    detailStudentId?.let { id ->
        StudentDialog(state = state, studentId = id, onDismiss = { detailStudentId = null })
    }
    if (showAddStudent) {
        AddStudentDialog(state = state, onDismiss = { showAddStudent = false })
    }
    if (showAbout) {
        AboutDialog(onDismiss = { showAbout = false })
    }
}

@Composable
private fun HeaderBlock(studentCount: Int, weeklyMinutes: Int, onInfo: () -> Unit) {
    val hoursText = if (weeklyMinutes % 60 == 0) {
        (weeklyMinutes / 60).toString()
    } else {
        fmt("%.1f", weeklyMinutes / 60.0)
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("مدير الحصص", color = Palette.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(fullDateLabel(LocalDate.now()), color = Palette.Sub, fontSize = 13.sp)
            }
            IconButton(onClick = onInfo) {
                Icon(Icons.Default.Info, contentDescription = "حول التطبيق", tint = Palette.Sub)
            }
        }
        Spacer(Modifier.size(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("عدد الطلاب", studentCount.toString(), Palette.Blue, Modifier.weight(1f))
            StatCard("ساعات الأسبوع", hoursText, Palette.Green, Modifier.weight(1f))
        }
    }
}

@Composable
private fun DayStrip(selected: Int, todayId: Int, countFor: (Int) -> Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DAYS.forEach { d ->
            val active = d.id == selected
            val count = countFor(d.id)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) Palette.Blue else Palette.Card)
                    .clickable { onSelect(d.id) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (d.id == todayId) (if (active) Color.White else Palette.Green) else Color.Transparent),
                    )
                    Text(
                        d.arabic,
                        color = if (active) Color.White else Palette.Text,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                    Text(
                        if (count > 0) count.toString() else "·",
                        color = if (active) Color.White else Palette.Sub,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun ClassCard(item: ClassItem, students: List<Student>, onClick: () -> Unit) {
    val temp = item.temporary
    val past = item.isPast(LocalDateTime.now())
    val shape = RoundedCornerShape(16.dp)
    val members = item.studentIds.mapNotNull { id -> students.firstOrNull { it.id == id } }
    val time = formatTime(item.minuteOfDay)
    val clock = time.substringBefore(' ')
    val ampm = time.substringAfter(' ')

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (past) 0.6f else 1f)
            .clip(shape)
            .background(if (temp) Palette.Amber.copy(alpha = 0.10f) else Palette.Card)
            .then(
                if (temp) {
                    // حدّ متقطّع برتقالي يميّز الحصة المؤقتة
                    Modifier.drawBehind {
                        val sw = 1.5.dp.toPx()
                        drawRoundRect(
                            color = Palette.Amber,
                            topLeft = Offset(sw / 2, sw / 2),
                            size = Size(size.width - sw, size.height - sw),
                            cornerRadius = CornerRadius(16.dp.toPx()),
                            style = Stroke(width = sw, pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))),
                        )
                    }
                } else Modifier
            )
            .clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Palette.Bg)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(clock, color = if (temp) Palette.Amber else Palette.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(ampm, color = Palette.Sub, fontSize = 11.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (temp) {
                    val note = when {
                        past -> "انتهت"
                        item.autoDelete -> "تُحذف تلقائياً بعد ساعة"
                        else -> "محفوظة 📌"
                    }
                    Text(
                        "⏱ مؤقتة · ${shortDate(item.date)} · $note",
                        color = Palette.Amber,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (item.groupName.isNotBlank()) {
                    Text(
                        "👥 ${item.groupName} (${members.size})",
                        color = Palette.Text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                members.forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            s.name,
                            color = Palette.Text,
                            fontSize = if (item.groupName.isBlank() && members.size == 1) 15.sp else 13.sp,
                            fontWeight = if (item.groupName.isBlank() && members.size == 1) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                        )
                        Text("حصص ${s.attended}", color = Palette.Sub, fontSize = 12.sp)
                        Spacer(Modifier.width(10.dp))
                        BalanceText(s)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudentRow(s: Student, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Palette.Card)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(avatarColor(s.id)),
            contentAlignment = Alignment.Center,
        ) {
            Text(s.name.take(1), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(s.name, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("حصص: ${s.attended} · مدفوعة: ${s.paid}", color = Palette.Sub, fontSize = 12.sp)
        }
        BalanceText(s)
    }
}
