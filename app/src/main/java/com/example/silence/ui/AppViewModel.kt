package com.example.silence.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.silence.data.AppRepository
import com.example.silence.data.AppSettings
import com.example.silence.data.AppSnapshot
import com.example.silence.data.CourseEntity
import com.example.silence.data.CourseSessionEntity
import com.example.silence.data.CourseWithSessions
import com.example.silence.data.ParsedCourse
import com.example.silence.data.PeriodEntity
import com.example.silence.data.ScheduleEventEntity
import com.example.silence.data.TimetableEntity
import com.example.silence.io.BackupManager
import com.example.silence.io.CourseImportManager
import com.example.silence.io.IcsExporter
import com.example.silence.scheduler.SilenceScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AppUiState(
    val loading: Boolean = true,
    val snapshot: AppSnapshot? = null,
    val pendingImport: List<ParsedCourse> = emptyList(),
    val pendingCalendar: com.example.silence.io.CalendarImportData? = null,
    val importTitle: String = "",
    val message: String? = null
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    val repository = AppRepository(application)
    private val importer = CourseImportManager(application)
    private val backup = BackupManager(repository)
    private val _state = MutableStateFlow(AppUiState())
    val state = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            try {
                val snapshot = withContext(Dispatchers.IO) { repository.snapshot() }
                _state.value = _state.value.copy(loading = false, snapshot = snapshot)
                withContext(Dispatchers.IO) { SilenceScheduler.scheduleNext(getApplication()) }
            } catch (error: Throwable) {
                _state.value = _state.value.copy(loading = false, message = error.userMessage("读取课表失败"))
            }
        }
    }

    private fun mutate(success: String? = null, action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    action()
                    SilenceScheduler.scheduleNext(getApplication())
                }
                val snapshot = withContext(Dispatchers.IO) { repository.snapshot() }
                _state.value = _state.value.copy(loading = false, snapshot = snapshot, pendingImport = emptyList(), pendingCalendar = null, message = success)
            } catch (error: Throwable) {
                _state.value = _state.value.copy(message = error.userMessage("操作未完成"))
            }
        }
    }

    fun consumeMessage() { _state.value = _state.value.copy(message = null) }

    fun selectTimetable(id: Long) = mutate { repository.setActiveTimetable(id) }
    fun createTimetable() = mutate("已新建课表") { repository.newTimetable() }
    fun deleteTimetable(item: TimetableEntity) = mutate("课表已删除") { repository.deleteTimetable(item) }
    fun saveTimetable(item: TimetableEntity) = mutate("课表设置已保存") {
        repository.saveTimetable(item)
        val existing = repository.database.periodDao().getForTimetable(item.id)
        if (existing.size != item.periodsPerDay) {
            val defaults = repository.defaultPeriods(item.id)
            val adjusted = (1..item.periodsPerDay).map { number ->
                existing.firstOrNull { it.number == number }
                    ?: defaults.firstOrNull { it.number == number }
                    ?: PeriodEntity(timetableId = item.id, number = number, start = "21:15", end = "22:00")
            }
            repository.savePeriods(item.id, adjusted)
        }
    }
    fun setDefaultTimetable(id: Long) = mutate("已设为默认配置") { repository.settingsStore.setDefault(id) }

    fun saveCourse(course: CourseEntity, sessions: List<CourseSessionEntity>) = mutate("课程已保存") {
        repository.saveCourse(course, sessions)
    }

    fun deleteCourse(course: CourseWithSessions) = mutate("课程已删除") { repository.deleteCourse(course) }
    fun clearCourses() = mutate("已清空当前课表课程") {
        repository.database.courseDao().clearCourses(repository.snapshot().active.id)
    }

    fun savePeriods(periods: List<PeriodEntity>) = mutate("上课时间已保存") {
        val active = repository.snapshot().active
        repository.savePeriods(active.id, periods)
        repository.saveTimetable(active.copy(periodsPerDay = periods.size))
    }

    fun saveEvent(event: ScheduleEventEntity) = mutate("日程已保存") { repository.saveEvent(event) }
    fun deleteEvent(event: ScheduleEventEntity) = mutate("日程已删除") { repository.deleteEvent(event) }

    fun updateSilence(
        enabled: Boolean? = null,
        advance: Int? = null,
        mode: String? = null,
        delay: Int? = null
    ) = mutate {
        repository.settingsStore.updateSilenceConfiguration(enabled, advance, mode, delay)
    }

    fun updateAutoStart(enabled: Boolean) = mutate(if (enabled) "开机自启动已开启" else "开机自启动已关闭") {
        repository.settingsStore.setAutoStartEnabled(enabled)
    }

    fun parseExcel(uri: Uri) = parse("Excel 导入预览") { importer.parseExcel(uri) }
    fun parseHtml(uri: Uri) = parse("HTML 导入预览") { importer.parseHtml(uri) }

    fun parseIcs(uri: Uri) {
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { importer.parseIcs(uri) }
                _state.value = _state.value.copy(
                    pendingImport = result.courses,
                    pendingCalendar = result,
                    importTitle = "日历导入预览"
                )
            } catch (error: Throwable) {
                _state.value = _state.value.copy(message = error.userMessage("日历导入失败"))
            }
        }
    }

    private fun parse(title: String, action: suspend () -> List<ParsedCourse>) {
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { action() }
                if (result.isEmpty()) throw IllegalArgumentException("没有识别到课程，请检查表头和内容")
                _state.value = _state.value.copy(pendingImport = result, pendingCalendar = null, importTitle = title)
            } catch (error: Throwable) {
                _state.value = _state.value.copy(message = error.userMessage("导入失败"))
            }
        }
    }

    fun confirmImport() {
        val courses = _state.value.pendingImport
        val calendar = _state.value.pendingCalendar
        _state.value = _state.value.copy(pendingImport = emptyList(), pendingCalendar = null)
        mutate(if (calendar == null) "已导入 ${courses.size} 个课程时段" else "已创建日历课表，包含 ${courses.size} 个课程时段") {
            if (calendar == null) repository.importCourses(courses, repository.snapshot().active.id)
            else repository.importCalendar(calendar)
        }
    }

    fun cancelImport() { _state.value = _state.value.copy(pendingImport = emptyList(), pendingCalendar = null) }

    fun exportIcs(uri: Uri) = mutate("日历文件已保存") { IcsExporter.export(repository, uri) }
    fun exportBackup(uri: Uri) = mutate("备份已保存") { backup.export(uri) }
    fun importBackup(uri: Uri) = mutate("备份已恢复") {
        com.example.silence.scheduler.SilenceController(getApplication()).restore(false)
        backup.import(uri)
    }

    private fun Throwable.userMessage(prefix: String): String = "$prefix：${message ?: javaClass.simpleName}"
}
