package com.example.silence.domain

import com.example.silence.data.AppSnapshot
import com.example.silence.data.CourseSessionEntity
import com.example.silence.data.CourseWithSessions
import com.example.silence.data.PeriodEntity
import com.example.silence.data.TimetableEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

data class CourseOccurrence(
    val course: CourseWithSessions,
    val session: CourseSessionEntity,
    val date: LocalDate,
    val startMinute: Int,
    val endMinute: Int
) {
    val key: String get() = "${session.id}:$date"
}

object ScheduleLogic {
    val orderedSundayFirst = listOf(7, 1, 2, 3, 4, 5, 6)
    val orderedMondayFirst = listOf(1, 2, 3, 4, 5, 6, 7)

    fun dayLabel(day: Int): String = when (day) {
        1 -> "一"; 2 -> "二"; 3 -> "三"; 4 -> "四"; 5 -> "五"; 6 -> "六"; else -> "日"
    }

    fun isValidTime(value: String): Boolean {
        val parts = value.trim().split(":")
        if (parts.size != 2) return false
        val hour = parts[0].toIntOrNull() ?: return false
        val minute = parts[1].toIntOrNull() ?: return false
        return hour in 0..23 && minute in 0..59
    }

    fun timeToMinute(value: String): Int = runCatching {
        require(isValidTime(value))
        val parts = value.trim().split(":")
        parts[0].toInt() * 60 + parts[1].toInt()
    }.getOrDefault(0)

    fun minuteToTime(value: Int): String = "%02d:%02d".format(value / 60, value % 60)

    fun snapWeek(value: Float, semesterWeeks: Int): Int =
        value.roundToInt().coerceIn(1, semesterWeeks.coerceAtLeast(1))

    fun semesterMonday(timetable: TimetableEntity): LocalDate =
        LocalDate.parse(timetable.startDate).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun weekMonday(timetable: TimetableEntity, week: Int): LocalDate =
        semesterMonday(timetable).plusWeeks((week - 1).toLong())

    fun dateFor(timetable: TimetableEntity, week: Int, day: Int): LocalDate {
        val offset = if (timetable.weekStartSunday && day == 7) -1L else (day - 1).toLong()
        return weekMonday(timetable, week).plusDays(offset)
    }

    fun currentWeek(timetable: TimetableEntity, today: LocalDate = LocalDate.now()): Int {
        val weeks = ChronoUnit.WEEKS.between(
            semesterMonday(timetable),
            today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        ).toInt() + 1
        return weeks.coerceIn(1, timetable.semesterWeeks)
    }

    fun includesWeek(session: CourseSessionEntity, week: Int): Boolean {
        if (session.oddEven == 1 && week % 2 == 0) return false
        if (session.oddEven == 2 && week % 2 != 0) return false
        return session.weekRanges.split(",", "，", "、")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .any { part ->
                val bounds = part.split("-", "—", "~", "－")
                val start = bounds.getOrNull(0)?.toIntOrNull() ?: return@any false
                val end = bounds.getOrNull(1)?.toIntOrNull() ?: start
                week in start..end
            }
    }

    fun sessionTimes(session: CourseSessionEntity, periods: List<PeriodEntity>): Pair<Int, Int> {
        val customStart = session.customStart.trim()
        val customEnd = session.customEnd.trim()
        if (customStart.isNotEmpty() && customEnd.isNotEmpty()) {
            return timeToMinute(customStart) to timeToMinute(customEnd)
        }
        val first = periods.firstOrNull { it.number == session.startPeriod }
        val last = periods.firstOrNull { it.number == session.endPeriod }
        return timeToMinute(first?.start ?: "08:30") to timeToMinute(last?.end ?: "09:15")
    }

    fun occurrences(snapshot: AppSnapshot, from: LocalDate, to: LocalDate): List<CourseOccurrence> {
        val holidays = snapshot.holidays.map { it.date }.toSet()
        val result = mutableListOf<CourseOccurrence>()
        val startWeek = ChronoUnit.WEEKS.between(
            semesterMonday(snapshot.active),
            from.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        ).toInt() + 1
        val endWeek = ChronoUnit.WEEKS.between(
            semesterMonday(snapshot.active),
            to.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        ).toInt() + 1
        for (week in startWeek.coerceAtLeast(1)..endWeek.coerceAtMost(snapshot.active.semesterWeeks)) {
            snapshot.courses.forEach { course ->
                course.sessions.forEach { session ->
                    if (!includesWeek(session, week)) return@forEach
                    val date = dateFor(snapshot.active, week, session.dayOfWeek)
                    if (date.isBefore(from) || date.isAfter(to) || holidays.contains(date.toString())) return@forEach
                    val (start, end) = sessionTimes(session, snapshot.periods)
                    if (end > start) result += CourseOccurrence(course, session, date, start, end)
                }
            }
        }
        return result.sortedWith(compareBy<CourseOccurrence> { it.date }.thenBy { it.startMinute })
    }

    fun occurrenceAt(snapshot: AppSnapshot, date: LocalDateTime): CourseOccurrence? =
        occurrences(snapshot, date.toLocalDate(), date.toLocalDate()).firstOrNull {
            val start = it.startMinute
            val end = it.endMinute
            val current = date.hour * 60 + date.minute
            current in start until end
        }
}
