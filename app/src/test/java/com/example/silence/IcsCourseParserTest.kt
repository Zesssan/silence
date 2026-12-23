package com.example.silence

import com.example.silence.io.IcsCourseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IcsCourseParserTest {
    @Test
    fun `WakeUp样本全部事件保留课程时间地点教师和周次`() {
        val text = requireNotNull(javaClass.getResourceAsStream("/wakeup-xxu.ics"))
            .bufferedReader().use { it.readText() }
        val result = IcsCourseParser.parse(text, "某某大学大二上")

        assertEquals(68, result.courses.size)
        assertEquals("2026-08-31", result.timetable.startDate)
        assertEquals(20, result.timetable.semesterWeeks)
        assertEquals(12, result.periods.size)
        assertTrue(result.courses.all { it.customStart.matches(Regex("\\d{2}:\\d{2}")) })
        assertTrue(result.courses.all { it.customEnd.matches(Regex("\\d{2}:\\d{2}")) })
        assertTrue(result.courses.all { it.weekRanges.isNotBlank() })

        val marx = result.courses.first { it.name == "马原" && it.customStart == "08:30" && it.weekRanges == "1-9" }
        assertEquals(4, marx.dayOfWeek)
        assertEquals(1, marx.startPeriod)
        assertEquals(2, marx.endPeriod)
        assertEquals("08:30", marx.customStart)
        assertEquals("10:10", marx.customEnd)
        assertEquals("1号A205", marx.room)
        assertEquals("韩老师", marx.teacher)

        val requirements = result.courses.first { it.name == "软件需求" && it.weekRanges == "10-18" }
        assertEquals("10:30", requirements.customStart)
        assertEquals("12:10", requirements.customEnd)
        assertEquals("1号A202", requirements.room)
        assertEquals("刘老师", requirements.teacher)
    }

    @Test
    fun `双周计数例外日期和折叠行正确解析`() {
        val text = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:test-1
            SUMMARY:测试课
            DTSTART;TZID=Asia/Shanghai:20260901T083000
            DTEND;TZID=Asia/Shanghai:20260901T101000
            RRULE:FREQ=WEEKLY;INTERVAL=2;COUNT=3
            EXDATE;TZID=Asia/Shanghai:20260915T083000
            LOCATION:A101 张老
             师
            DESCRIPTION:第1 - 2节\nA101\n张老师
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val result = IcsCourseParser.parse(text, "测试")
        val course = result.courses.single()
        assertEquals("1,5", course.weekRanges)
        assertEquals("08:30", course.customStart)
        assertEquals("10:10", course.customEnd)
        assertEquals("A101", course.room)
        assertEquals("张老师", course.teacher)
    }
}
