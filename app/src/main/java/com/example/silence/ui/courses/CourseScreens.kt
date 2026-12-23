package com.example.silence.ui.courses

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.silence.data.CourseEntity
import com.example.silence.data.CourseSessionEntity
import com.example.silence.data.CourseWithSessions
import com.example.silence.data.TimetableEntity
import com.example.silence.domain.ScheduleLogic
import com.example.silence.ui.components.AppBackground
import com.example.silence.ui.components.AppField
import com.example.silence.ui.components.CourseColorPicker
import com.example.silence.ui.components.LabeledSwitch
import com.example.silence.ui.components.NumberSelector
import com.example.silence.ui.components.PageTopBar
import com.example.silence.ui.components.RoundedCard
import com.example.silence.ui.theme.CoursePalette
import com.example.silence.ui.theme.ErrorRed
import com.example.silence.ui.theme.Ink
import com.example.silence.ui.theme.LeafDark
import com.example.silence.ui.theme.MutedInk

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CourseListScreen(
    courses: List<CourseWithSessions>,
    onBack: () -> Unit,
    onCourse: (Long) -> Unit,
    onAdd: () -> Unit,
    onDelete: (CourseWithSessions) -> Unit,
    onClear: () -> Unit
) {
    var deleteTarget by remember { mutableStateOf<CourseWithSessions?>(null) }
    var clearConfirm by remember { mutableStateOf(false) }
    AppBackground {
        Box(Modifier.fillMaxSize().padding(top = 34.dp)) {
            Column(Modifier.fillMaxSize()) {
                PageTopBar("课程管理", onBack) {
                    TextButton(onClick = { clearConfirm = true }, enabled = courses.isNotEmpty()) { Text("清空", color = ErrorRed) }
                }
                Text("轻触编辑，长按删除", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = MutedInk, fontSize = 13.sp)
                if (courses.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("还没有课程", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            Text("点击右下角添加第一门课", color = MutedInk)
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(courses, key = { it.course.id }) { item ->
                            val color = CoursePalette.getOrElse(item.course.colorIndex) { CoursePalette.first() }
                            Card(
                                Modifier.height(142.dp).combinedClickable(onClick = { onCourse(item.course.id) }, onLongClick = { deleteTarget = item }),
                                shape = RoundedCornerShape(26.dp),
                                colors = CardDefaults.cardColors(containerColor = color)
                            ) {
                                Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Text(item.course.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, color = Ink)
                                    Spacer(Modifier.height(8.dp))
                                    Text("${item.sessions.size} 个上课时段", fontSize = 12.sp, color = Ink.copy(alpha = 0.72f))
                                    if (item.course.credit.isNotBlank()) Text("${item.course.credit} 学分", fontSize = 11.sp, color = Ink.copy(alpha = 0.65f))
                                }
                            }
                        }
                    }
                }
            }
            FloatingActionButton(onClick = onAdd, modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp), containerColor = LeafDark) {
                Icon(Icons.Default.Add, "添加课程", tint = Color.White)
            }
        }
    }
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除课程？") },
            text = { Text("将删除“${target.course.name}”及其全部上课时段。") },
            confirmButton = { TextButton(onClick = { onDelete(target); deleteTarget = null }) { Text("删除", color = ErrorRed) } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("取消") } }
        )
    }
    if (clearConfirm) {
        AlertDialog(
            onDismissRequest = { clearConfirm = false },
            title = { Text("清空全部课程？") },
            text = { Text("当前课表中的课程与时段都会被删除，此操作无法撤销。") },
            confirmButton = { TextButton(onClick = { onClear(); clearConfirm = false }) { Text("确认清空", color = ErrorRed) } },
            dismissButton = { TextButton(onClick = { clearConfirm = false }) { Text("取消") } }
        )
    }
}

@Composable
fun CourseEditorScreen(
    existing: CourseWithSessions?,
    timetable: TimetableEntity,
    onBack: () -> Unit,
    onSave: (CourseEntity, List<CourseSessionEntity>) -> Unit
) {
    var name by remember(existing?.course?.id) { mutableStateOf(existing?.course?.name ?: "") }
    var colorIndex by remember(existing?.course?.id) { mutableStateOf(existing?.course?.colorIndex ?: 0) }
    var credit by remember(existing?.course?.id) { mutableStateOf(existing?.course?.credit ?: "") }
    var sessions by remember(existing?.course?.id) {
        mutableStateOf(existing?.sessions?.map { it.copy() } ?: listOf(CourseSessionEntity(courseId = 0, endPeriod = 2, weekRanges = "1-${timetable.semesterWeeks}")))
    }
    val courseId = existing?.course?.id ?: 0
    AppBackground {
        Column(Modifier.fillMaxSize().padding(top = 34.dp)) {
            Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.Close, "关闭") }
                Text(if (courseId == 0L) "添加课程" else "修改课程", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                TextButton(
                    onClick = { onSave(CourseEntity(courseId, timetable.id, name.trim(), colorIndex, credit.trim()), sessions) },
                    enabled = name.isNotBlank() && sessions.isNotEmpty() && sessions.all {
                        it.startPeriod <= it.endPeriod &&
                            ((it.customStart.isBlank() && it.customEnd.isBlank()) ||
                                (ScheduleLogic.isValidTime(it.customStart) && ScheduleLogic.isValidTime(it.customEnd) && ScheduleLogic.timeToMinute(it.customStart) < ScheduleLogic.timeToMinute(it.customEnd)))
                    }
                ) { Text("保存", color = ErrorRed, fontWeight = FontWeight.SemiBold) }
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                RoundedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("基本信息", fontWeight = FontWeight.SemiBold)
                        AppField(name, { name = it }, "课程名")
                        Text("课程颜色", fontSize = 13.sp, color = MutedInk)
                        CourseColorPicker(colorIndex) { colorIndex = it }
                        AppField(credit, { credit = it }, "学分（选填）")
                    }
                }
                sessions.forEachIndexed { index, session ->
                    SessionCard(
                        index = index,
                        session = session,
                        periodsPerDay = timetable.periodsPerDay,
                        canDelete = sessions.size > 1,
                        onChange = { updated -> sessions = sessions.mapIndexed { i, item -> if (i == index) updated else item } },
                        onCopy = { sessions = sessions + session.copy(id = 0) },
                        onDelete = { sessions = sessions.filterIndexed { i, _ -> i != index } }
                    )
                }
                OutlinedButton(onClick = { sessions = sessions + CourseSessionEntity(courseId = 0, endPeriod = 2, weekRanges = "1-${timetable.semesterWeeks}") }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Add, null)
                    Text("添加时段")
                }
            }
        }
    }
}

@Composable
private fun SessionCard(
    index: Int,
    session: CourseSessionEntity,
    periodsPerDay: Int,
    canDelete: Boolean,
    onChange: (CourseSessionEntity) -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    RoundedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("时段 ${index + 1}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = onCopy) { Icon(Icons.Default.ContentCopy, "复制时段") }
                IconButton(onClick = onDelete, enabled = canDelete) { Icon(Icons.Default.DeleteOutline, "删除时段") }
            }
            AppField(session.weekRanges, { onChange(session.copy(weekRanges = it)) }, "周数，如 1-8,10-16")
            Text("支持连续区间、多个区间；下面可选择单双周", fontSize = 11.sp, color = MutedInk)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "全部", 1 to "单周", 2 to "双周").forEach { (value, label) ->
                    FilterChip(selected = session.oddEven == value, onClick = { onChange(session.copy(oddEven = value)) }, label = { Text(label) })
                }
            }
            Text("星期", fontSize = 13.sp, color = MutedInk)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..7).forEach { day ->
                    Box(
                        Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp)).background(if (session.dayOfWeek == day) LeafDark else Color.White.copy(alpha = 0.65f)).clickable { onChange(session.copy(dayOfWeek = day)) },
                        contentAlignment = Alignment.Center
                    ) { Text(ScheduleLogic.dayLabel(day), color = if (session.dayOfWeek == day) Color.White else Ink, fontSize = 12.sp) }
                }
            }
            NumberSelector("起始节", session.startPeriod, 1..periodsPerDay, { onChange(session.copy(startPeriod = it.coerceAtMost(session.endPeriod))) }, " 节")
            NumberSelector("结束节", session.endPeriod, 1..periodsPerDay, { onChange(session.copy(endPeriod = it.coerceAtLeast(session.startPeriod))) }, " 节")
            LabeledSwitch("自定义时间", session.customStart.isNotBlank() || session.customEnd.isNotBlank(), { enabled ->
                onChange(session.copy(customStart = if (enabled) "08:30" else "", customEnd = if (enabled) "09:15" else ""))
            }, "开启后优先使用独立起止时间")
            if (session.customStart.isNotBlank() || session.customEnd.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppField(session.customStart, { onChange(session.copy(customStart = it)) }, "开始时间", Modifier.weight(1f))
                    AppField(session.customEnd, { onChange(session.copy(customEnd = it)) }, "结束时间", Modifier.weight(1f))
                }
            }
            AppField(session.room, { onChange(session.copy(room = it)) }, "教室")
            AppField(session.teacher, { onChange(session.copy(teacher = it)) }, "老师")
            AppField(session.note, { onChange(session.copy(note = it)) }, "备注", singleLine = false)
        }
    }
}
