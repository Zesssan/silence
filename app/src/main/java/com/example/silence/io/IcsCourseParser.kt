package com.example.silence.io

import com.example.silence.data.ParsedCourse
import com.example.silence.data.PeriodEntity
import com.example.silence.data.TimetableEntity
import com.example.silence.domain.ScheduleLogic
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.absoluteValue

data class CalendarImportData(
    val timetable: TimetableEntity,
    val periods: List<PeriodEntity>,
    val courses: List<ParsedCourse>
)

private data class IcsProperty(
    val name: String,
    val parameters: Map<String, String>,
    val value: String
)

private data class IcsEvent(val properties: MutableList<IcsProperty> = mutableListOf()) {
    fun first(name: String): IcsProperty? = properties.firstOrNull { it.name == name }
    fun all(name: String): List<IcsProperty> = properties.filter { it.name == name }
}

/** Parses WakeUp and RFC 5545 style course calendars without losing per-session times. */
object IcsCourseParser {
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val shortDateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmm")
    private val periodPattern = Regex("第\\s*(\\d+)\\s*(?:[-–—~～至]\\s*(\\d+))?\\s*节")
    private val defaultPeriodTimes = listOf(
        "08:30" to "09:15", "09:25" to "10:10", "10:30" to "11:15", "11:25" to "12:10",
        "14:00" to "14:45", "14:55" to "15:40", "16:00" to "16:45", "16:55" to "17:40",
        "18:30" to "19:15", "19:25" to "20:10", "20:20" to "21:05"
    )

    fun parse(text: String, calendarName: String = "日历课表"): CalendarImportData {
        val events = readEvents(unfold(text))
        require(events.isNotEmpty()) { "日历文件中没有课程事件" }

        data class EventOccurrences(val event: IcsEvent, val occurrences: List<ZonedDateTime>)
        val expanded = events.map { event ->
            val start = event.first("DTSTART")?.let(::parseDateTime)
                ?: throw IllegalArgumentException("课程事件缺少 DTSTART")
            EventOccurrences(event, occurrences(event, start))
        }
        val allDates = expanded.flatMap { item -> item.occurrences.map { it.toLocalDate() } }
        require(allDates.isNotEmpty()) { "日历文件中没有有效课程日期" }
        val semesterMonday = allDates.minOrNull()!!.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        data class PendingCourse(
            val event: IcsEvent,
            val eventIndex: Int,
            val dateTimes: List<ZonedDateTime>,
            val startMinute: Int,
            val endMinute: Int
        )
        val pending = mutableListOf<PendingCourse>()
        expanded.forEachIndexed { eventIndex, item ->
            val startProperty = item.event.first("DTSTART")!!
            val endProperty = item.event.first("DTEND")
                ?: throw IllegalArgumentException("课程事件缺少 DTEND")
            val start = parseDateTime(startProperty)!!
            val end = parseDateTime(endProperty)!!
            val duration = java.time.Duration.between(start, end)
            require(!duration.isNegative && !duration.isZero) { "课程结束时间必须晚于开始时间" }
            item.occurrences.groupBy {
                val localEnd = it.plus(duration)
                Triple(it.dayOfWeek.value, it.hour * 60 + it.minute, localEnd.hour * 60 + localEnd.minute)
            }.forEach { (key, dates) ->
                pending += PendingCourse(item.event, eventIndex, dates, key.second, key.third)
            }
        }

        val courses = pending.mapNotNull { item ->
            val name = item.event.first("SUMMARY")?.value?.let(::decodeText)?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            val description = item.event.first("DESCRIPTION")?.value?.let(::decodeText).orEmpty()
            val location = item.event.first("LOCATION")?.value?.let(::decodeText)?.trim().orEmpty()
            val descriptionLines = description.lines().map { it.trim() }
            val periodMatch = periodPattern.find(description)
            val locationParts = location.split(Regex("\\s+")).filter { it.isNotBlank() }
            val locationTeacher = locationParts.lastOrNull()?.takeIf { locationParts.size > 1 }.orEmpty()
            val locationRoom = if (locationTeacher.isNotEmpty()) locationParts.dropLast(1).joinToString(" ") else location
            val room = descriptionLines.getOrNull(1).orEmpty().ifBlank { locationRoom }.trim()
            val teacher = descriptionLines.getOrNull(2).orEmpty().ifBlank { locationTeacher }.trim()
            val note = descriptionLines.drop(3).filter { it.isNotBlank() }.joinToString("\n")
            val startMinute = item.startMinute
            val endMinute = item.endMinute
            val inferredPeriods = inferPeriods(startMinute, endMinute)
            val startPeriod = periodMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?.coerceAtLeast(1) ?: inferredPeriods.first
            val endPeriod = periodMatch?.groupValues?.getOrNull(2)?.toIntOrNull()
                ?.coerceAtLeast(startPeriod) ?: periodMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?.coerceAtLeast(startPeriod) ?: inferredPeriods.second
            val weeks = item.dateTimes.map { dateTime ->
                val monday = dateTime.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                ChronoUnit.WEEKS.between(semesterMonday, monday).toInt() + 1
            }
            ParsedCourse(
                name = name,
                room = room,
                teacher = teacher,
                dayOfWeek = item.dateTimes.first().dayOfWeek.value,
                startPeriod = startPeriod,
                endPeriod = endPeriod.coerceAtLeast(startPeriod),
                weekRanges = compressWeeks(weeks),
                oddEven = 0,
                colorIndex = item.eventIndex % 6,
                customStart = ScheduleLogic.minuteToTime(startMinute),
                customEnd = ScheduleLogic.minuteToTime(endMinute),
                note = note
            )
        }
        require(courses.isNotEmpty()) { "没有识别到有效课程" }

        val semesterWeeks = courses.flatMap { weeksIn(it.weekRanges) }.maxOrNull() ?: 1
        val periods = buildPeriods(courses)
        val timetable = TimetableEntity(
            name = calendarName.ifBlank { "日历课表" },
            startDate = semesterMonday.toString(),
            currentWeek = 1,
            semesterWeeks = semesterWeeks.coerceAtLeast(1),
            periodsPerDay = periods.size
        )
        return CalendarImportData(
            timetable = timetable.copy(currentWeek = ScheduleLogic.currentWeek(timetable)),
            periods = periods,
            courses = courses
        )
    }

    private fun unfold(text: String): List<String> {
        val result = mutableListOf<String>()
        text.lines().forEach { raw ->
            val line = raw.trimEnd('\r')
            if ((line.startsWith(" ") || line.startsWith("\t")) && result.isNotEmpty()) {
                result[result.lastIndex] += line.drop(1)
            } else if (line.isNotBlank()) {
                result += line
            }
        }
        return result
    }

    private fun readEvents(lines: List<String>): List<IcsEvent> {
        val events = mutableListOf<IcsEvent>()
        var current: IcsEvent? = null
        var insideAlarm = false
        lines.forEach { line ->
            when (line.uppercase()) {
                "BEGIN:VEVENT" -> current = IcsEvent()
                "END:VEVENT" -> current?.let(events::add).also { current = null }
                "BEGIN:VALARM" -> if (current != null) insideAlarm = true
                "END:VALARM" -> insideAlarm = false
                else -> if (current != null && !insideAlarm) {
                    parseProperty(line)?.let { property -> current?.properties?.add(property) }
                }
            }
        }
        return events
    }

    private fun parseProperty(line: String): IcsProperty? {
        val colon = line.indexOf(':')
        if (colon <= 0) return null
        val left = line.substring(0, colon).split(';')
        val parameters = left.drop(1).mapNotNull { part ->
            val equals = part.indexOf('=')
            if (equals <= 0) null else part.substring(0, equals).uppercase() to part.substring(equals + 1)
        }.toMap()
        return IcsProperty(left.first().uppercase(), parameters, line.substring(colon + 1))
    }

    private fun parseDateTime(property: IcsProperty, defaultZone: ZoneId = ZoneId.systemDefault()): ZonedDateTime? =
        parseDateTime(property.value, property.parameters["TZID"], defaultZone)

    private fun parseDateTime(value: String, zoneName: String? = null, defaultZone: ZoneId = ZoneId.systemDefault()): ZonedDateTime? = runCatching {
        val utc = value.endsWith("Z", ignoreCase = true)
        val raw = if (utc) value.dropLast(1) else value
        val local = when (raw.length) {
            15 -> LocalDateTime.parse(raw, dateTimeFormatter)
            13 -> LocalDateTime.parse(raw, shortDateTimeFormatter)
            else -> return@runCatching null
        }
        val zone = when {
            utc -> ZoneOffset.UTC
            !zoneName.isNullOrBlank() -> ZoneId.of(zoneName)
            else -> defaultZone
        }
        local.atZone(zone)
    }.getOrNull()

    private fun occurrences(event: IcsEvent, start: ZonedDateTime): List<ZonedDateTime> {
        val rule = event.first("RRULE")?.value?.split(';')?.mapNotNull { part ->
            val equals = part.indexOf('=')
            if (equals <= 0) null else part.substring(0, equals).uppercase() to part.substring(equals + 1).uppercase()
        }?.toMap().orEmpty()
        val until = rule["UNTIL"]?.let { parseDateTime(it, defaultZone = start.zone) }
        val count = rule["COUNT"]?.toIntOrNull()?.coerceIn(1, 1000)
        val interval = rule["INTERVAL"]?.toIntOrNull()?.coerceIn(1, 100) ?: 1
        val frequency = rule["FREQ"]
        val byDays = rule["BYDAY"]?.split(',')?.mapNotNull(::parseRuleDay).orEmpty()
        val result = mutableListOf<ZonedDateTime>()

        val untilLocalDate = until?.withZoneSameInstant(start.zone)?.toLocalDate()
        // WakeUp writes UNTIL as the UTC boundary of the final teaching date.
        // Comparing local dates keeps that final day's classes instead of dropping them.
        fun beforeEnd(value: ZonedDateTime): Boolean = untilLocalDate == null || value.toLocalDate() <= untilLocalDate
        fun add(value: ZonedDateTime): Boolean {
            if (value < start || !beforeEnd(value)) return false
            result += value
            return count != null && result.size >= count
        }

        when (frequency) {
            null -> add(start)
            "WEEKLY" -> {
                val monday = start.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                var cycle = 0
                while (cycle < 1000 && (count == null || result.size < count)) {
                    val weekStart = monday.plusWeeks((cycle * interval).toLong())
                    val candidates = if (byDays.isEmpty()) {
                        listOf(start.plusWeeks((cycle * interval).toLong()))
                    } else {
                        byDays.sorted().map { day -> weekStart.plusDays((day - 1).toLong()).atTime(start.toLocalTime()).atZone(start.zone) }
                    }
                    var reachedEnd = false
                    for (candidate in candidates.sorted()) {
                        if (!beforeEnd(candidate)) { reachedEnd = true; break }
                        if (add(candidate)) break
                    }
                    if (reachedEnd || (count == null && until != null && weekStart > until.toLocalDate())) break
                    if (count == null && until == null) break
                    cycle++
                }
            }
            "DAILY", "MONTHLY", "YEARLY" -> {
                var current = start
                var index = 0
                while (index < 1000 && beforeEnd(current) && (count == null || result.size < count)) {
                    if (add(current)) break
                    current = when (frequency) {
                        "DAILY" -> current.plusDays(interval.toLong())
                        "MONTHLY" -> current.plusMonths(interval.toLong())
                        else -> current.plusYears(interval.toLong())
                    }
                    index++
                    if (count == null && until == null) break
                }
            }
            else -> add(start)
        }
        event.all("RDATE").flatMap { property ->
            property.value.split(',').mapNotNull { parseDateTime(it, property.parameters["TZID"], start.zone) }
        }.forEach { date -> if (beforeEnd(date) && date !in result) result += date }
        val excluded = event.all("EXDATE").flatMap { property ->
            property.value.split(',').mapNotNull { parseDateTime(it, property.parameters["TZID"], start.zone)?.toInstant() }
        }.toSet()
        return result.filter { it.toInstant() !in excluded }.sortedBy { it.toInstant() }.distinctBy { it.toInstant() }
    }

    private fun parseRuleDay(value: String): Int? = when (value.takeLast(2)) {
        "MO" -> 1; "TU" -> 2; "WE" -> 3; "TH" -> 4; "FR" -> 5; "SA" -> 6; "SU" -> 7
        else -> null
    }

    private fun decodeText(value: String): String = buildString {
        var index = 0
        while (index < value.length) {
            if (value[index] == '\\' && index + 1 < value.length) {
                when (val escaped = value[index + 1]) {
                    'n', 'N' -> append('\n')
                    ',', ';', '\\' -> append(escaped)
                    else -> append(escaped)
                }
                index += 2
            } else {
                append(value[index])
                index++
            }
        }
    }

    private fun inferPeriods(startMinute: Int, endMinute: Int): Pair<Int, Int> {
        val start = defaultPeriodTimes.indexOfFirst { (start, end) ->
            startMinute >= ScheduleLogic.timeToMinute(start) && startMinute < ScheduleLogic.timeToMinute(end)
        }.takeIf { it >= 0 } ?: defaultPeriodTimes.indices.minByOrNull {
            (ScheduleLogic.timeToMinute(defaultPeriodTimes[it].first) - startMinute).absoluteValue
        } ?: 0
        val end = defaultPeriodTimes.indexOfFirst { (start, end) ->
            endMinute > ScheduleLogic.timeToMinute(start) && endMinute <= ScheduleLogic.timeToMinute(end)
        }.takeIf { it >= 0 } ?: defaultPeriodTimes.indices.minByOrNull {
            (ScheduleLogic.timeToMinute(defaultPeriodTimes[it].second) - endMinute).absoluteValue
        } ?: start
        return (start + 1) to (end + 1).coerceAtLeast(start + 1)
    }

    private fun compressWeeks(weeks: List<Int>): String {
        val sorted = weeks.filter { it > 0 }.distinct().sorted()
        if (sorted.isEmpty()) return "1"
        return buildString {
            var index = 0
            while (index < sorted.size) {
                val start = sorted[index]
                var end = start
                while (index + 1 < sorted.size && sorted[index + 1] == end + 1) {
                    index++
                    end = sorted[index]
                }
                if (isNotEmpty()) append(',')
                if (start == end) append(start) else append(start).append('-').append(end)
                index++
            }
        }
    }

    private fun weeksIn(value: String): List<Int> = value.split(',').flatMap { part ->
        val bounds = part.split('-').mapNotNull { it.toIntOrNull() }
        when (bounds.size) {
            0 -> emptyList()
            1 -> bounds
            else -> (bounds.first()..bounds.last()).toList()
        }
    }

    private fun buildPeriods(courses: List<ParsedCourse>): List<PeriodEntity> {
        val count = courses.maxOfOrNull { it.endPeriod }?.coerceAtLeast(1) ?: defaultPeriodTimes.size
        val startCandidates = mutableMapOf<Int, MutableList<String>>()
        val endCandidates = mutableMapOf<Int, MutableList<String>>()
        courses.forEach { course ->
            if (course.customStart.isNotBlank()) startCandidates.getOrPut(course.startPeriod) { mutableListOf() }.add(course.customStart)
            if (course.customEnd.isNotBlank()) endCandidates.getOrPut(course.endPeriod) { mutableListOf() }.add(course.customEnd)
        }
        fun preferred(values: List<String>?): String? = values?.groupingBy { it }?.eachCount()
            ?.maxByOrNull { it.value }?.key
        return (1..count).map { number ->
            val fallback = defaultPeriodTimes.getOrNull(number - 1) ?: ("21:15" to "22:00")
            var start = preferred(startCandidates[number]) ?: fallback.first
            var end = preferred(endCandidates[number]) ?: fallback.second
            if (ScheduleLogic.timeToMinute(end) <= ScheduleLogic.timeToMinute(start)) {
                start = fallback.first
                end = fallback.second
            }
            PeriodEntity(timetableId = 0, number = number, start = start, end = end)
        }
    }
}
