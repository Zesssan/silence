package com.example.silence.ui.importer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.silence.data.ParsedCourse
import com.example.silence.domain.ScheduleLogic
import com.example.silence.ui.components.AppBackground
import com.example.silence.ui.components.PageTopBar
import com.example.silence.ui.components.RoundedCard
import com.example.silence.ui.theme.CoursePalette
import com.example.silence.ui.theme.MutedInk

@Composable
fun ImportPreviewScreen(
    title: String,
    courses: List<ParsedCourse>,
    onBack: () -> Unit,
    onConfirm: () -> Unit
) {
    AppBackground {
        Column(Modifier.fillMaxSize().padding(top = 34.dp)) {
            PageTopBar(title, onBack)
            Text("识别到 ${courses.size} 个课程时段，请确认课程、周次与时间后导入。", modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp), color = MutedInk, fontSize = 13.sp)
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(courses) { index, course ->
                    RoundedCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.padding(top = 4.dp).size(14.dp).background(CoursePalette[index % CoursePalette.size], CircleShape))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(course.name, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                                val timeText = if (course.customStart.isNotBlank() && course.customEnd.isNotBlank()) {
                                    "${course.customStart}-${course.customEnd} · 第 ${course.startPeriod}-${course.endPeriod} 节"
                                } else "第 ${course.startPeriod}-${course.endPeriod} 节"
                                Text("周${ScheduleLogic.dayLabel(course.dayOfWeek)} · $timeText · ${course.weekRanges} 周")
                                Text(listOf(course.room.ifBlank { "未填写教室" }, course.teacher.ifBlank { "未填写教师" }).joinToString(" · "), color = MutedInk, fontSize = 12.sp)
                                if (course.oddEven != 0) Text(if (course.oddEven == 1) "仅单周" else "仅双周", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            Button(onClick = onConfirm, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text("确认导入 ${courses.size} 个课程时段") }
        }
    }
}
