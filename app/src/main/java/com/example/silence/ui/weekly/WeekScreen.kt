package com.example.silence.ui.weekly

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.silence.data.AppSnapshot
import com.example.silence.data.ScheduleEventEntity
import com.example.silence.data.TimetableEntity
import com.example.silence.domain.ScheduleLogic
import com.example.silence.ui.components.AppBackground
import com.example.silence.ui.components.AppField
import com.example.silence.ui.components.RoundedCard
import com.example.silence.ui.components.rememberPermissionInfo
import com.example.silence.ui.theme.CoursePalette
import com.example.silence.ui.theme.Ink
import com.example.silence.ui.theme.LeafDark
import com.example.silence.ui.theme.MutedInk
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class ImportKind { CALENDAR, EXCEL, HTML, BACKUP }

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun WeekScreen(
    snapshot: AppSnapshot,
    onCourse: (Long) -> Unit,
    onAddCourse: () -> Unit,
    onImport: (ImportKind) -> Unit,
    onExport: () -> Unit,
    onCourses: () -> Unit,
    onSettings: () -> Unit,
    onPeriods: () -> Unit,
    onSilence: () -> Unit,
    onSilenceEnabledChange: (Boolean) -> Unit,
    onSelectTimetable: (Long) -> Unit,
    onCreateTimetable: () -> Unit,
    onWeekChange: (Int) -> Unit,
    onSaveEvent: (ScheduleEventEntity) -> Unit,
    onDeleteEvent: (ScheduleEventEntity) -> Unit
) {
    val active = snapshot.active
    var addMenu by remember { mutableStateOf(false) }
    var importMenu by remember { mutableStateOf(false) }
    var exportMenu by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var eventDialog by remember { mutableStateOf(false) }
    var selectedEvent by remember { mutableStateOf<ScheduleEventEntity?>(null) }
    val today = LocalDate.now()
    val days = (if (active.weekStartSunday) ScheduleLogic.orderedSundayFirst else ScheduleLogic.orderedMondayFirst)
        .filter { (it != 6 || active.showSaturday) && (it != 7 || active.showSunday) }
    val cellHeight = active.cellHeightDp.dp
    val permission = rememberPermissionInfo()
    val pagerState = rememberPagerState(
        initialPage = (active.currentWeek - 1).coerceIn(0, active.semesterWeeks - 1),
        pageCount = { active.semesterWeeks }
    )

    LaunchedEffect(active.id) {
        pagerState.scrollToPage((active.currentWeek - 1).coerceIn(0, active.semesterWeeks - 1))
    }
    LaunchedEffect(active.currentWeek) {
        val target = (active.currentWeek - 1).coerceIn(0, active.semesterWeeks - 1)
        if (!pagerState.isScrollInProgress && pagerState.currentPage != target) pagerState.animateScrollToPage(target)
    }
    LaunchedEffect(pagerState.currentPage) {
        val week = pagerState.currentPage + 1
        if (week != active.currentWeek) onWeekChange(week)
    }

    AppBackground(active.backgroundStyle, active.customBackground) {
        Box(Modifier.fillMaxSize()) {
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                val displayedWeek = page + 1
                Column(Modifier.fillMaxSize().padding(top = 34.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("第${displayedWeek}周 周${ScheduleLogic.dayLabel(today.dayOfWeek.value)}", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Text(today.format(DateTimeFormatter.ofPattern("yyyy/M/d")), color = MutedInk, fontSize = 11.sp)
                        }
                        Box {
                            IconButton(onClick = { addMenu = true }) { Icon(Icons.Default.Add, "添加") }
                            DropdownMenu(addMenu, { addMenu = false }) {
                                DropdownMenuItem(text = { Text("添加课程") }, onClick = { addMenu = false; onAddCourse() })
                                DropdownMenuItem(text = { Text("添加日程") }, onClick = { addMenu = false; eventDialog = true })
                            }
                        }
                        Box {
                            IconButton(onClick = { importMenu = true }) { Icon(Icons.Default.ArrowDownward, "导入") }
                            DropdownMenu(importMenu, { importMenu = false }) {
                                DropdownMenuItem(text = { Text("从日历文件导入") }, onClick = { importMenu = false; onImport(ImportKind.CALENDAR) })
                                DropdownMenuItem(text = { Text("Excel 导入") }, onClick = { importMenu = false; onImport(ImportKind.EXCEL) })
                                DropdownMenuItem(text = { Text("HTML 导入") }, onClick = { importMenu = false; onImport(ImportKind.HTML) })
                                DropdownMenuItem(text = { Text("从备份导入") }, onClick = { importMenu = false; onImport(ImportKind.BACKUP) })
                            }
                        }
                        Box {
                            IconButton(onClick = { exportMenu = true }) { Icon(Icons.Default.IosShare, "导出") }
                            DropdownMenu(exportMenu, { exportMenu = false }) {
                                DropdownMenuItem(text = { Text("导出为日历文件") }, onClick = { exportMenu = false; onExport() })
                            }
                        }
                        IconButton(onClick = { more = true }) { Icon(Icons.Default.MoreVert, "更多") }
                    }
                    if (snapshot.settings.silenceEnabled && permission.pendingCount > 0) {
                        Text(
                            "课前静音有 ${permission.pendingCount} 项权限待处理",
                            color = LeafDark,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.72f)).clickable(onClick = onSilence).padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        Box(Modifier.width(46.dp).height(54.dp), contentAlignment = Alignment.Center) {
                            Text("${ScheduleLogic.dateFor(active, displayedWeek, days.first()).monthValue}月", fontSize = 12.sp, color = MutedInk)
                        }
                        days.forEach { day ->
                            val date = ScheduleLogic.dateFor(active, displayedWeek, day)
                            val isToday = date == today
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(ScheduleLogic.dayLabel(day), fontSize = 12.sp, color = if (isToday) LeafDark else MutedInk)
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(if (isToday) Color(0xFF5C574F) else Color.Transparent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("${date.dayOfMonth}", color = if (isToday) Color.White else Ink, fontSize = 13.sp, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.7f))
                    Row(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp)) {
                        TimeColumn(snapshot.periods.map { it.number to (it.start to it.end) }, cellHeight)
                        days.forEach { day ->
                            DayColumn(
                                day = day,
                                date = ScheduleLogic.dateFor(active, displayedWeek, day),
                                week = displayedWeek,
                                snapshot = snapshot,
                                cellHeight = cellHeight,
                                onCourse = onCourse,
                                onEvent = { selectedEvent = it },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            SilenceFloatingControl(
                settings = snapshot.settings,
                onEnabledChange = onSilenceEnabledChange,
                onOpenSettings = onSilence
            )
        }
    }

    if (more) {
        MoreSheet(
            snapshot = snapshot,
            onDismiss = { more = false },
            onWeekChange = onWeekChange,
            onSelectTimetable = { onSelectTimetable(it); more = false },
            onCreateTimetable = { onCreateTimetable(); more = false },
            onCourses = { more = false; onCourses() },
            onSettings = { more = false; onSettings() },
            onPeriods = { more = false; onPeriods() },
            onSilence = { more = false; onSilence() }
        )
    }
    if (eventDialog) {
        EventDialog(
            timetable = active.copy(currentWeek = pagerState.currentPage + 1),
            onDismiss = { eventDialog = false },
            onSave = { onSaveEvent(it); eventDialog = false }
        )
    }
    selectedEvent?.let { event ->
        AlertDialog(
            onDismissRequest = { selectedEvent = null },
            title = { Text(event.title) },
            text = { Text("${event.date} ${event.start}-${event.end}\n${event.note}") },
            confirmButton = { TextButton(onClick = { onDeleteEvent(event); selectedEvent = null }) { Text("删除", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { selectedEvent = null }) { Text("关闭") } }
        )
    }
}

@Composable
private fun TimeColumn(periods: List<Pair<Int, Pair<String, String>>>, cellHeight: Dp) {
    Column(Modifier.width(46.dp)) {
        periods.forEach { (number, times) ->
            Box(Modifier.height(cellHeight).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$number", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                    Text(times.first, fontSize = 8.sp, color = MutedInk)
                    Text(times.second, fontSize = 8.sp, color = MutedInk)
                }
            }
        }
    }
}

@Composable
private fun DayColumn(
    day: Int,
    date: LocalDate,
    week: Int,
    snapshot: AppSnapshot,
    cellHeight: Dp,
    onCourse: (Long) -> Unit,
    onEvent: (ScheduleEventEntity) -> Unit,
    modifier: Modifier
) {
    val active = snapshot.active
    val height = cellHeight * active.periodsPerDay
    Box(modifier.height(height).padding(horizontal = 1.dp)) {
        Column(Modifier.fillMaxSize()) {
            repeat(active.periodsPerDay) {
                Box(Modifier.fillMaxWidth().height(cellHeight).border(0.4.dp, Color.White.copy(alpha = 0.55f)))
            }
        }
        snapshot.courses.forEach { course ->
            course.sessions.filter { it.dayOfWeek == day }.forEach { session ->
                val inWeek = ScheduleLogic.includesWeek(session, week)
                if (snapshot.holidays.none { it.date == date.toString() } && (inWeek || active.showNonCurrentWeek)) {
                    val hasCustomTime = ScheduleLogic.isValidTime(session.customStart) && ScheduleLogic.isValidTime(session.customEnd)
                    val rawOffset = if (hasCustomTime) {
                        periodOffset(ScheduleLogic.timeToMinute(session.customStart), snapshot.periods)
                    } else (session.startPeriod - 1).toFloat()
                    val rawSpan = if (hasCustomTime) {
                        periodOffset(ScheduleLogic.timeToMinute(session.customEnd), snapshot.periods) - rawOffset
                    } else (session.endPeriod - session.startPeriod + 1).toFloat()
                    val offset = rawOffset.coerceIn(0f, active.periodsPerDay - 1f)
                    val span = rawSpan.coerceAtLeast(0.7f).coerceAtMost(active.periodsPerDay - offset)
                    val color = CoursePalette.getOrElse(course.course.colorIndex) { CoursePalette.first() }
                    Column(
                        Modifier.fillMaxWidth()
                            .offset(y = cellHeight * offset)
                            .height(cellHeight * span - 4.dp)
                            .padding(horizontal = 1.dp)
                            .clip(RoundedCornerShape(active.cornerRadiusDp.dp))
                            .background(color.copy(alpha = if (inWeek) active.courseOpacity else 0.3f))
                            .border(0.6.dp, LeafDark.copy(alpha = 0.65f), RoundedCornerShape(active.cornerRadiusDp.dp))
                            .clickable { onCourse(course.course.id) }
                            .padding(horizontal = 3.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(course.course.name, fontSize = active.textSizeSp.sp, lineHeight = (active.textSizeSp + 3).sp, fontWeight = FontWeight.SemiBold, color = Ink, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        if (session.room.isNotBlank()) Text("@${session.room}", fontSize = 8.sp, lineHeight = 11.sp, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        if (session.teacher.isNotBlank()) Text(session.teacher, fontSize = 8.sp, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        snapshot.events.filter { it.date == date.toString() }.forEach { event ->
            val offset = periodOffset(ScheduleLogic.timeToMinute(event.start), snapshot.periods)
                .coerceIn(0f, active.periodsPerDay - 1f)
            val duration = (periodOffset(ScheduleLogic.timeToMinute(event.end), snapshot.periods) - offset)
                .coerceIn(0.7f, active.periodsPerDay - offset)
            Column(
                Modifier.fillMaxWidth().offset(y = cellHeight * offset).height(cellHeight * duration - 3.dp)
                    .clip(RoundedCornerShape(12.dp)).background(CoursePalette[4].copy(alpha = 0.9f)).clickable { onEvent(event) }.padding(4.dp)
            ) {
                Text(event.title, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${event.start}-${event.end}", fontSize = 7.sp)
            }
        }
    }
}

private fun periodOffset(minute: Int, periods: List<com.example.silence.data.PeriodEntity>): Float {
    val sorted = periods.sortedBy { it.number }
    sorted.forEachIndexed { index, period ->
        val start = ScheduleLogic.timeToMinute(period.start)
        val end = ScheduleLogic.timeToMinute(period.end)
        if (minute <= start) return index.toFloat()
        if (minute < end && end > start) return index + (minute - start).toFloat() / (end - start)
        if (minute == end) return (index + 1).toFloat()
    }
    return sorted.size.toFloat()
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun MoreSheet(
    snapshot: AppSnapshot,
    onDismiss: () -> Unit,
    onWeekChange: (Int) -> Unit,
    onSelectTimetable: (Long) -> Unit,
    onCreateTimetable: () -> Unit,
    onCourses: () -> Unit,
    onSettings: () -> Unit,
    onPeriods: () -> Unit,
    onSilence: () -> Unit
) {
    val active = snapshot.active
    var week by remember(active.id, active.currentWeek) { mutableStateOf(active.currentWeek.toFloat()) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFFF8F8EF)) {
        Column(Modifier.padding(horizontal = 20.dp).verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            Text("周数", style = MaterialTheme.typography.titleMedium)
            Text("第 ${ScheduleLogic.snapWeek(week, active.semesterWeeks)} 周", color = LeafDark, fontWeight = FontWeight.SemiBold)
            Slider(
                value = week,
                onValueChange = { week = ScheduleLogic.snapWeek(it, active.semesterWeeks).toFloat() },
                onValueChangeFinished = { onWeekChange(ScheduleLogic.snapWeek(week, active.semesterWeeks)) },
                valueRange = 1f..active.semesterWeeks.toFloat().coerceAtLeast(2f),
                enabled = active.semesterWeeks > 1
            )
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("课表", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = onCreateTimetable) { Text("新建课表") }
                TextButton(onClick = onSettings) { Text("管理") }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                snapshot.timetables.forEach { item ->
                    Card(
                        modifier = Modifier.width(150.dp).clickable { onSelectTimetable(item.id) },
                        colors = CardDefaults.cardColors(containerColor = if (item.id == active.id) Color(0xFFDDE8CA) else Color.White),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (item.id == active.id) Icon(Icons.Default.Check, "当前课表", Modifier.size(18.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                FeatureEntry(Icons.Default.Schedule, "上课时间", onPeriods)
                FeatureEntry(Icons.Default.Settings, "课表设置", onSettings)
                FeatureEntry(Icons.Default.LibraryBooks, "已添课程", onCourses)
                FeatureEntry(Icons.Default.NotificationsActive, "课前静音", onSilence)
            }
        }
    }
}

@Composable
private fun FeatureEntry(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Color.White), contentAlignment = Alignment.Center) { Icon(icon, label, tint = LeafDark) }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 11.sp)
    }
}

@Composable
private fun EventDialog(timetable: TimetableEntity, onDismiss: () -> Unit, onSave: (ScheduleEventEntity) -> Unit) {
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(ScheduleLogic.dateFor(timetable, timetable.currentWeek, LocalDate.now().dayOfWeek.value).toString()) }
    var start by remember { mutableStateOf("14:00") }
    var end by remember { mutableStateOf("15:00") }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加日程") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppField(title, { title = it }, "标题")
                AppField(date, { date = it }, "日期（yyyy-MM-dd）")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppField(start, { start = it }, "开始", Modifier.weight(1f))
                    AppField(end, { end = it }, "结束", Modifier.weight(1f))
                }
                AppField(note, { note = it }, "备注", singleLine = false)
            }
        },
        confirmButton = {
            val valid = title.isNotBlank() && runCatching { LocalDate.parse(date) }.isSuccess &&
                ScheduleLogic.isValidTime(start) && ScheduleLogic.isValidTime(end) && ScheduleLogic.timeToMinute(start) < ScheduleLogic.timeToMinute(end)
            Button(onClick = { onSave(ScheduleEventEntity(timetableId = timetable.id, title = title.trim(), date = date, start = start, end = end, note = note)) }, enabled = valid) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
