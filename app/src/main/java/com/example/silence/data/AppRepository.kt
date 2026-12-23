package com.example.silence.data

import android.content.Context
import androidx.room.withTransaction
import com.example.silence.domain.ScheduleLogic
import java.time.LocalDate

data class AppSnapshot(
    val timetables: List<TimetableEntity>,
    val active: TimetableEntity,
    val courses: List<CourseWithSessions>,
    val periods: List<PeriodEntity>,
    val events: List<ScheduleEventEntity>,
    val holidays: List<HolidayEntity>,
    val settings: AppSettings
)

data class ParsedCourse(
    val name: String,
    val room: String = "",
    val teacher: String = "",
    val dayOfWeek: Int = 1,
    val startPeriod: Int = 1,
    val endPeriod: Int = 1,
    val weekRanges: String = "1-20",
    val oddEven: Int = 0,
    val colorIndex: Int = 0,
    val customStart: String = "",
    val customEnd: String = "",
    val note: String = ""
)

class AppRepository(val context: Context) {
    val database = AppDatabase.get(context)
    val settingsStore = SettingsStore(context)

    suspend fun ensureInitialized() {
        val settings = settingsStore.current()
        if (settings.initialized && database.timetableDao().getAll().isNotEmpty()) return
        val existing = database.timetableDao().getAll()
        if (existing.isNotEmpty()) {
            val id = existing.first().id
            settingsStore.markInitialized(id)
            return
        }
        val timetable = TimetableEntity(
            name = "某某大学大二上",
            startDate = "2026-08-31",
            currentWeek = 17,
            semesterWeeks = 20
        )
        val timetableId = database.withTransaction {
            val id = database.timetableDao().insert(timetable)
            database.periodDao().insertAll(defaultPeriods(id))
            val training = database.courseDao().insertCourse(
                CourseEntity(timetableId = id, name = "软件实训", colorIndex = 0)
            )
            database.courseDao().insertSessions(listOf(
                CourseSessionEntity(courseId = training, dayOfWeek = 2, startPeriod = 1, endPeriod = 4, room = "信息B536"),
                CourseSessionEntity(courseId = training, dayOfWeek = 3, startPeriod = 9, endPeriod = 11, room = "信息B536"),
                CourseSessionEntity(courseId = training, dayOfWeek = 4, startPeriod = 9, endPeriod = 11, room = "信息B536")
            ))
            val requirements = database.courseDao().insertCourse(
                CourseEntity(timetableId = id, name = "软件需求", colorIndex = 1)
            )
            database.courseDao().insertSessions(listOf(
                CourseSessionEntity(courseId = requirements, dayOfWeek = 2, startPeriod = 5, endPeriod = 6, room = "1号A301", teacher = "刘老师"),
                CourseSessionEntity(courseId = requirements, dayOfWeek = 4, startPeriod = 3, endPeriod = 4, room = "1号A202", teacher = "刘老师")
            ))
            val marx = database.courseDao().insertCourse(
                CourseEntity(timetableId = id, name = "马原", colorIndex = 3)
            )
            database.courseDao().insertSessions(listOf(
                CourseSessionEntity(courseId = marx, dayOfWeek = 4, startPeriod = 1, endPeriod = 2, room = "1号A205", teacher = "韩老师")
            ))
            id
        }
        val week = ScheduleLogic.currentWeek(timetable.copy(id = timetableId))
        database.timetableDao().update(timetable.copy(id = timetableId, currentWeek = week))
        settingsStore.markInitialized(timetableId)
    }

    suspend fun snapshot(): AppSnapshot {
        ensureInitialized()
        val timetables = database.timetableDao().getAll()
        var settings = settingsStore.current()
        var active = timetables.firstOrNull { it.id == settings.activeTimetableId } ?: timetables.first()
        if (active.id != settings.activeTimetableId) {
            settingsStore.setActive(active.id)
            settings = settingsStore.current()
        }
        return AppSnapshot(
            timetables = timetables,
            active = active,
            courses = database.courseDao().getForTimetable(active.id),
            periods = database.periodDao().getForTimetable(active.id),
            events = database.eventDao().getForTimetable(active.id),
            holidays = database.holidayDao().getForTimetable(active.id),
            settings = settings
        )
    }

    suspend fun setActiveTimetable(id: Long) = settingsStore.setActive(id)

    suspend fun saveTimetable(item: TimetableEntity) {
        if (item.id == 0L) database.timetableDao().insert(item) else database.timetableDao().update(item)
    }

    suspend fun newTimetable(): Long {
        val snapshot = snapshot()
        val template = snapshot.timetables.firstOrNull { it.id == snapshot.settings.defaultTimetableId } ?: snapshot.active
        val count = snapshot.timetables.size + 1
        val item = template.copy(id = 0, name = "新课表 $count", currentWeek = 1)
        val periods = database.periodDao().getForTimetable(template.id)
        return database.withTransaction {
            val id = database.timetableDao().insert(item)
            database.periodDao().insertAll(periods.map { it.copy(id = 0, timetableId = id) })
            settingsStore.setActive(id)
            id
        }
    }

    suspend fun deleteTimetable(item: TimetableEntity) {
        val all = database.timetableDao().getAll()
        if (all.size <= 1) return
        database.timetableDao().delete(item)
        if (settingsStore.current().activeTimetableId == item.id) {
            settingsStore.setActive(all.first { it.id != item.id }.id)
        }
    }

    suspend fun getCourse(id: Long): CourseWithSessions? = database.courseDao().getById(id)

    suspend fun saveCourse(course: CourseEntity, sessions: List<CourseSessionEntity>) {
        database.withTransaction {
            val id = if (course.id == 0L) database.courseDao().insertCourse(course) else {
                database.courseDao().updateCourse(course)
                course.id
            }
            database.courseDao().deleteSessions(id)
            database.courseDao().insertSessions(sessions.map { it.copy(id = 0, courseId = id) })
        }
    }

    suspend fun importCourses(courses: List<ParsedCourse>, timetableId: Long) {
        database.withTransaction { insertParsedCourses(courses, timetableId) }
    }

    suspend fun importCalendar(calendar: com.example.silence.io.CalendarImportData): Long {
        return database.withTransaction {
            val timetableId = database.timetableDao().insert(calendar.timetable.copy(id = 0))
            val periods = calendar.periods.ifEmpty { defaultPeriods(timetableId) }
            database.periodDao().insertAll(periods.map { it.copy(id = 0, timetableId = timetableId) })
            insertParsedCourses(calendar.courses, timetableId)
            settingsStore.setActive(timetableId)
            timetableId
        }
    }

    private suspend fun insertParsedCourses(courses: List<ParsedCourse>, timetableId: Long) {
        courses.filter { it.name.isNotBlank() }.groupBy { it.name.trim() }.values.forEachIndexed { index, parsedCourses ->
            val first = parsedCourses.first()
            val courseId = database.courseDao().insertCourse(CourseEntity(
                timetableId = timetableId,
                name = first.name.trim(),
                colorIndex = first.colorIndex.takeIf { it >= 0 } ?: index % 6
            ))
            val sessions = parsedCourses.distinct().map { parsed ->
                CourseSessionEntity(
                    courseId = courseId,
                    weekRanges = parsed.weekRanges,
                    oddEven = parsed.oddEven,
                    dayOfWeek = parsed.dayOfWeek,
                    startPeriod = parsed.startPeriod,
                    endPeriod = parsed.endPeriod,
                    customStart = parsed.customStart,
                    customEnd = parsed.customEnd,
                    room = parsed.room,
                    teacher = parsed.teacher,
                    note = parsed.note
                )
            }
            database.courseDao().insertSessions(sessions)
        }
    }

    suspend fun deleteCourse(item: CourseWithSessions) = database.courseDao().deleteCourse(item.course)

    suspend fun clearCourses(timetableId: Long) = database.courseDao().clearCourses(timetableId)

    suspend fun savePeriods(timetableId: Long, periods: List<PeriodEntity>) {
        database.withTransaction {
            database.periodDao().deleteForTimetable(timetableId)
            database.periodDao().insertAll(periods.sortedBy { it.number })
        }
    }

    suspend fun saveEvent(item: ScheduleEventEntity) = database.eventDao().insert(item)

    suspend fun deleteEvent(item: ScheduleEventEntity) = database.eventDao().delete(item)

    fun defaultPeriods(timetableId: Long): List<PeriodEntity> {
        val times = listOf(
            "08:30" to "09:15", "09:25" to "10:10", "10:30" to "11:15", "11:25" to "12:10",
            "14:00" to "14:45", "14:55" to "15:40", "16:00" to "16:45", "16:55" to "17:40",
            "18:30" to "19:15", "19:25" to "20:10", "20:20" to "21:05"
        )
        return times.mapIndexed { index, (start, end) ->
            PeriodEntity(timetableId = timetableId, number = index + 1, start = start, end = end)
        }
    }

    fun defaultTimetable(): TimetableEntity = TimetableEntity(
        name = "新课表",
        startDate = LocalDate.now().with(java.time.DayOfWeek.MONDAY).toString(),
        currentWeek = 1
    )
}
