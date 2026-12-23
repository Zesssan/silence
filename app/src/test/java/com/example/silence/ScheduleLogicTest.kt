package com.example.silence

import com.example.silence.data.AppSettings
import com.example.silence.data.AppSnapshot
import com.example.silence.data.CourseEntity
import com.example.silence.data.CourseSessionEntity
import com.example.silence.data.CourseWithSessions
import com.example.silence.data.PeriodEntity
import com.example.silence.data.TimetableEntity
import com.example.silence.domain.ScheduleLogic
import com.example.silence.io.IcsExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ScheduleLogicTest {
    private val timetable = TimetableEntity(
        id = 1,
        name = "测试课表",
        startDate = "2026-08-31",
        currentWeek = 17,
        semesterWeeks = 20,
        periodsPerDay = 2
    )

    @Test
    fun `第十七周周二对应需求示例日期`() {
        assertEquals(LocalDate.of(2026, 12, 22), ScheduleLogic.dateFor(timetable, 17, 2))
        assertEquals(17, ScheduleLogic.currentWeek(timetable, LocalDate.of(2026, 12, 22)))
    }

    @Test
    fun `周日开始时周日位于同一周周一之前`() {
        assertEquals(LocalDate.of(2026, 12, 20), ScheduleLogic.dateFor(timetable, 17, 7))
        assertEquals(LocalDate.of(2026, 12, 21), ScheduleLogic.dateFor(timetable, 17, 1))
        assertEquals(LocalDate.of(2026, 12, 26), ScheduleLogic.dateFor(timetable, 17, 6))

        val mondayFirst = timetable.copy(weekStartSunday = false)
        assertEquals(LocalDate.of(2026, 12, 27), ScheduleLogic.dateFor(mondayFirst, 17, 7))
        assertEquals(LocalDate.of(2026, 12, 21), ScheduleLogic.dateFor(mondayFirst, 17, 1))
    }

    @Test
    fun `多区间和单双周规则正确`() {
        val session = CourseSessionEntity(courseId = 1, weekRanges = "1-4,6,8-10", oddEven = 1)
        assertTrue(ScheduleLogic.includesWeek(session, 1))
        assertTrue(ScheduleLogic.includesWeek(session, 3))
        assertFalse(ScheduleLogic.includesWeek(session, 2))
        assertFalse(ScheduleLogic.includesWeek(session, 5))
        assertFalse(ScheduleLogic.includesWeek(session, 8))
    }

    @Test
    fun `自定义时间优先于节次时间`() {
        val periods = listOf(PeriodEntity(id = 1, timetableId = 1, number = 1, start = "08:30", end = "09:15"))
        val session = CourseSessionEntity(courseId = 1, startPeriod = 1, endPeriod = 1, customStart = "07:50", customEnd = "09:00")
        assertEquals(470 to 540, ScheduleLogic.sessionTimes(session, periods))
    }

    @Test
    fun `ICS按周展开并包含地点教师`() {
        val session = CourseSessionEntity(id = 9, courseId = 3, weekRanges = "1-2", dayOfWeek = 2, startPeriod = 1, endPeriod = 2, room = "信息B536", teacher = "刘老师")
        val snapshot = AppSnapshot(
            timetables = listOf(timetable),
            active = timetable,
            courses = listOf(CourseWithSessions(CourseEntity(id = 3, timetableId = 1, name = "软件实训"), listOf(session))),
            periods = listOf(
                PeriodEntity(id = 1, timetableId = 1, number = 1, start = "08:30", end = "09:15"),
                PeriodEntity(id = 2, timetableId = 1, number = 2, start = "09:25", end = "10:10")
            ),
            events = emptyList(), holidays = emptyList(), settings = AppSettings(initialized = true, activeTimetableId = 1)
        )
        val ics = IcsExporter.build(snapshot)
        assertEquals(2, Regex("BEGIN:VEVENT").findAll(ics).count())
        assertTrue(ics.contains("SUMMARY:软件实训"))
        assertTrue(ics.contains("LOCATION:信息B536"))
        assertTrue(ics.contains("教师：刘老师"))
        assertTrue(ics.contains("DTSTART:20260901T083000"))
        assertTrue(ics.contains("DTEND:20260901T101000"))
    }

    @Test
    fun `周数滑槽跨多周不减一`() {
        assertEquals(1, ScheduleLogic.snapWeek(1.0f, 8))
        assertEquals(2, ScheduleLogic.snapWeek(2.0f, 8))
        assertEquals(3, ScheduleLogic.snapWeek(2.9999f, 8))
        assertEquals(4, ScheduleLogic.snapWeek(3.9999f, 8))
        assertEquals(5, ScheduleLogic.snapWeek(4.9999f, 8))
        assertEquals(6, ScheduleLogic.snapWeek(5.9999f, 8))
        assertEquals(7, ScheduleLogic.snapWeek(6.9999f, 8))
        assertEquals(8, ScheduleLogic.snapWeek(7.9999f, 8))
    }

    @Test
    fun `周数滑槽边界值约束`() {
        assertEquals(1, ScheduleLogic.snapWeek(0f, 8))
        assertEquals(1, ScheduleLogic.snapWeek(-5f, 8))
        assertEquals(1, ScheduleLogic.snapWeek(0.49f, 8))
        assertEquals(8, ScheduleLogic.snapWeek(8.49f, 8))
        assertEquals(8, ScheduleLogic.snapWeek(99f, 8))
        assertEquals(1, ScheduleLogic.snapWeek(0.5f, 8))
    }

    @Test
    fun `连续滑动值四舍五入到最近周`() {
        assertEquals(2, ScheduleLogic.snapWeek(1.5f, 8))
        assertEquals(3, ScheduleLogic.snapWeek(2.5f, 8))
        assertEquals(4, ScheduleLogic.snapWeek(3.5f, 8))
        assertEquals(1, ScheduleLogic.snapWeek(1.49f, 8))
        assertEquals(3, ScheduleLogic.snapWeek(2.51f, 8))
    }
}
