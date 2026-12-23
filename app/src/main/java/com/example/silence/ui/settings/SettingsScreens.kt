package com.example.silence.ui.settings

import android.Manifest
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.silence.data.AppSettings
import com.example.silence.data.AppSnapshot
import com.example.silence.data.PeriodEntity
import com.example.silence.data.TimetableEntity
import com.example.silence.domain.ScheduleLogic
import com.example.silence.ui.components.AppBackground
import com.example.silence.ui.components.AppField
import com.example.silence.ui.components.LabeledSwitch
import com.example.silence.ui.components.NumberSelector
import com.example.silence.ui.components.PageTopBar
import com.example.silence.ui.components.RoundedCard
import com.example.silence.ui.components.openAutoStartSettings
import com.example.silence.ui.components.openBatterySettings
import com.example.silence.ui.components.openDndSettings
import com.example.silence.ui.components.openExactAlarmSettings
import com.example.silence.ui.components.rememberPermissionInfo
import com.example.silence.ui.theme.BackgroundPalettes
import com.example.silence.ui.theme.ErrorRed
import com.example.silence.ui.theme.LeafDark
import com.example.silence.ui.theme.MutedInk
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TimetableSettingsScreen(
    snapshot: AppSnapshot,
    onBack: () -> Unit,
    onSave: (TimetableEntity) -> Unit,
    onDefault: (Long) -> Unit,
    onPeriods: () -> Unit,
    onCourses: () -> Unit,
    onBackup: () -> Unit,
    onDeleteTimetable: (TimetableEntity) -> Unit
) {
    val original = snapshot.active
    var item by remember(original.id, original) { mutableStateOf(original) }
    var deleteTarget by remember { mutableStateOf<TimetableEntity?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backgroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { selected ->
            scope.launch {
                runCatching {
                    val path = copyBackgroundImage(context, selected, item.id)
                    item = item.copy(customBackground = path)
                }
            }
        }
    }
    val canSave = item.name.isNotBlank() && runCatching { java.time.LocalDate.parse(item.startDate) }.isSuccess
    val saveAndBack: () -> Unit = {
        if (canSave) onSave(item)
        onBack()
    }
    BackHandler { saveAndBack() }
    AppBackground(item.backgroundStyle, item.customBackground) {
        Column(Modifier.fillMaxSize().padding(top = 34.dp)) {
            PageTopBar("课表设置", saveAndBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                RoundedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) { AppField(item.name, { item = item.copy(name = it) }, "课表名称") }
                }
                SettingsGroup("课表数据") {
                    SettingsRow("上课时间", "每天 ${item.periodsPerDay} 节", onPeriods)
                    AppField(item.startDate, { item = item.copy(startDate = it) }, "开学日期（yyyy-MM-dd）")
                    LabeledSwitch("每周从周日开始", item.weekStartSunday, { item = item.copy(weekStartSunday = it) })
                    NumberSelector("当前周", item.currentWeek, 1..item.semesterWeeks, { item = item.copy(currentWeek = it) }, " 周")
                    NumberSelector("一天课程节数", item.periodsPerDay, 1..16, { item = item.copy(periodsPerDay = it) }, " 节")
                    NumberSelector("学期周数", item.semesterWeeks, 1..40, { value ->
                        item = item.copy(semesterWeeks = value, currentWeek = item.currentWeek.coerceAtMost(value))
                    }, " 周")
                    SettingsRow("管理已添加课程", "${snapshot.courses.size} 门", onCourses)
                }
                SettingsGroup("课表外观") {
                    LabeledSwitch("显示周六", item.showSaturday, { item = item.copy(showSaturday = it) })
                    LabeledSwitch("显示周日", item.showSunday, { item = item.copy(showSunday = it) })
                    LabeledSwitch("显示非本周课程", item.showNonCurrentWeek, { item = item.copy(showNonCurrentWeek = it) }, "非本周课程以较低透明度显示")
                    NumberSelector("课程格子高度", item.cellHeightDp, 44..88, { item = item.copy(cellHeightDp = it) }, "dp")
                    NumberSelector("格子圆角半径", item.cornerRadiusDp, 0..24, { item = item.copy(cornerRadiusDp = it) }, "dp")
                    NumberSelector("文字大小", item.textSizeSp, 9..16, { item = item.copy(textSizeSp = it) }, "sp")
                    Text("课程不透明度 ${(item.courseOpacity * 100).toInt()}%", fontSize = 14.sp)
                    Slider(item.courseOpacity, { item = item.copy(courseOpacity = it) }, valueRange = 0.3f..1f)
                    Text("背景", fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BackgroundPalettes.forEachIndexed { index, colors ->
                            Box(Modifier.size(38.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(colors)).clickable { item = item.copy(backgroundStyle = index, customBackground = null) }) {
                                if (item.customBackground == null && item.backgroundStyle == index) Icon(Icons.Default.CheckCircle, "已选择", Modifier.align(Alignment.Center), tint = LeafDark)
                            }
                        }
                        Box(
                            Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.88f)).border(1.dp, MutedInk.copy(alpha = 0.4f), CircleShape).clickable { backgroundLauncher.launch("image/*") },
                            contentAlignment = Alignment.Center
                        ) {
                            if (item.customBackground != null) {
                                Icon(Icons.Default.CheckCircle, "已选择自定义背景", tint = LeafDark)
                            } else {
                                Icon(Icons.Default.Add, "自定义背景", tint = LeafDark)
                            }
                        }
                    }
                }
                RoundedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("将此课表配置用作默认配置", fontWeight = FontWeight.SemiBold)
                        Text("新建课表时应用当前名称以外的周数、节次和外观配置。", color = MutedInk, fontSize = 12.sp)
                        Button(onClick = { onDefault(item.id) }, enabled = snapshot.settings.defaultTimetableId != item.id) {
                            Text(if (snapshot.settings.defaultTimetableId == item.id) "已是默认配置" else "设为默认配置")
                        }
                    }
                }
                SettingsGroup("课表与备份管理") {
                    snapshot.timetables.forEach { timetable ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(timetable.name, Modifier.weight(1f), maxLines = 1)
                            if (timetable.id == original.id) Text("当前", color = LeafDark, fontSize = 12.sp)
                            IconButton(onClick = { deleteTarget = timetable }, enabled = snapshot.timetables.size > 1) { Icon(Icons.Default.DeleteOutline, "删除课表") }
                        }
                    }
                    OutlinedButton(onClick = onBackup, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Backup, null); Text("导出完整本地备份") }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除课表") },
            text = { Text("是否确认删除该课表“${target.name}”？删除后其中的课程与时段将一并移除。") },
            confirmButton = { TextButton(onClick = { onDeleteTimetable(target); deleteTarget = null }) { Text("删除", color = ErrorRed) } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("取消") } }
        )
    }
}

private suspend fun copyBackgroundImage(context: Context, uri: Uri, timetableId: Long): String = withContext(Dispatchers.IO) {
    val dir = File(context.filesDir, "backgrounds").apply { mkdirs() }
    dir.listFiles()?.filter { it.name.startsWith("timetable_${timetableId}_") }?.forEach { it.delete() }
    val target = File(dir, "timetable_${timetableId}_${System.currentTimeMillis()}.jpg")
    val input = context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("无法读取所选图片")
    input.use { inputStream ->
        target.outputStream().use { outputStream -> inputStream.copyTo(outputStream) }
    }
    target.absolutePath
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    RoundedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = LeafDark)
            content()
        }
    }
}

@Composable
private fun SettingsRow(label: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Text(value, color = MutedInk, fontSize = 13.sp)
        Icon(Icons.Default.ChevronRight, null, tint = MutedInk)
    }
}

@Composable
fun PeriodSettingsScreen(
    timetable: TimetableEntity,
    initial: List<PeriodEntity>,
    onBack: () -> Unit,
    onSave: (List<PeriodEntity>) -> Unit
) {
    var periods by remember(timetable.id, initial) { mutableStateOf(initial.sortedBy { it.number }.map { it.copy() }) }
    AppBackground {
        Column(Modifier.fillMaxSize().padding(top = 34.dp)) {
            PageTopBar("上课时间", onBack) {
                TextButton(onClick = { onSave(periods) }, enabled = periods.isNotEmpty() && periods.all {
                    ScheduleLogic.isValidTime(it.start) && ScheduleLogic.isValidTime(it.end) && ScheduleLogic.timeToMinute(it.start) < ScheduleLogic.timeToMinute(it.end)
                }) { Text("保存", color = ErrorRed) }
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("每天 ${periods.size} 节，修改后将同步课表和自动静音计划。", color = MutedInk, fontSize = 13.sp)
                periods.forEachIndexed { index, period ->
                    RoundedCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("第 ${period.number} 节", fontWeight = FontWeight.SemiBold, modifier = Modifier.width(70.dp))
                            AppField(period.start, { value -> periods = periods.mapIndexed { i, p -> if (i == index) p.copy(start = value) else p } }, "开始", Modifier.weight(1f))
                            Spacer(Modifier.size(8.dp))
                            AppField(period.end, { value -> periods = periods.mapIndexed { i, p -> if (i == index) p.copy(end = value) else p } }, "结束", Modifier.weight(1f))
                            IconButton(onClick = { periods = periods.filterIndexed { i, _ -> i != index }.mapIndexed { i, p -> p.copy(number = i + 1) } }) { Icon(Icons.Default.DeleteOutline, "删除节次") }
                        }
                    }
                }
                OutlinedButton(onClick = {
                    val number = periods.size + 1
                    periods = periods + PeriodEntity(timetableId = timetable.id, number = number, start = "21:15", end = "22:00")
                }, enabled = periods.size < 16, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Add, null); Text("添加节次") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
fun SilenceSettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onUpdate: (Boolean?, Int?, String?, Int?) -> Unit,
    onAutoStartChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val permission = rememberPermissionInfo()
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var advance by remember(settings.advanceMinutes) { mutableStateOf(settings.advanceMinutes.toFloat()) }
    AppBackground {
        Column(Modifier.fillMaxSize().padding(top = 34.dp)) {
            PageTopBar("课前静音", onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                RoundedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        LabeledSwitch("课前自动静音", settings.silenceEnabled, { onUpdate(it, null, null, null) }, "按当前课表自动计算静音和恢复边界")
                        if (settings.silenceActive) {
                            val end = SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(settings.silenceEndMillis))
                            Text("当前正在课程静音，预计 $end 恢复", color = LeafDark, fontSize = 13.sp)
                        }
                        Text("提前 ${advance.toInt()} 分钟", fontSize = 14.sp)
                        Slider(advance, { advance = it }, onValueChangeFinished = { onUpdate(null, advance.toInt(), null, null) }, valueRange = 0f..30f, steps = 29)
                        Text("静音方式", fontSize = 14.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(settings.silenceMode == "vibrate", { onUpdate(null, null, "vibrate", null) }, label = { Text("仅振动") })
                            FilterChip(settings.silenceMode == "silent", { onUpdate(null, null, "silent", null) }, label = { Text("完全静音") })
                        }
                        NumberSelector("下课后延迟恢复", settings.restoreDelayMinutes, 0..120, { onUpdate(null, null, null, it) }, " 分钟")
                        Text("设为 0 分钟即在下课时立即恢复。", color = MutedInk, fontSize = 12.sp)
                    }
                }
                SettingsGroup("权限检查") {
                    PermissionRow("通知权限", "显示静音状态与操作", permission.notifications) {
                        if (Build.VERSION.SDK_INT >= 33) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    PermissionRow("勿扰访问权限", "切换并恢复系统勿扰状态", permission.dnd) { openDndSettings(context) }
                    PermissionRow("精确闹钟权限", "在课程边界准确触发", permission.exactAlarm) { openExactAlarmSettings(context) }
                }
                SettingsGroup("系统设置") {
                    LabeledSwitch(
                        "开机自启动",
                        settings.autoStartEnabled,
                        { enabled ->
                            onAutoStartChange(enabled)
                            if (enabled) openAutoStartSettings(context)
                        },
                        "重启后自动恢复课程静音调度，配置会持久保存"
                    )
                    OutlinedButton(onClick = { openBatterySettings(context) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.BatteryAlert, null); Text("电池优化设置") }
                    OutlinedButton(onClick = { openAutoStartSettings(context) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Settings, null); Text("自启动／后台运行设置") }
                    Text("部分系统还需在厂商设置中允许自启动；无法提供专门页面时会打开应用系统设置。", color = MutedInk, fontSize = 12.sp)
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun PermissionRow(title: String, description: String, granted: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (granted) Icons.Default.CheckCircle else Icons.Default.ErrorOutline, null, tint = if (granted) LeafDark else ErrorRed)
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) { Text(title, fontSize = 14.sp); Text(description, color = MutedInk, fontSize = 11.sp) }
        if (!granted) TextButton(onClick = onClick) { Text("去开启") } else Text("已开启", color = LeafDark, fontSize = 12.sp)
    }
}
