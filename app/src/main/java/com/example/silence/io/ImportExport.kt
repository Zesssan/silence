package com.example.silence.io

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.silence.data.AppRepository
import com.example.silence.data.AppSettings
import com.example.silence.data.CourseEntity
import com.example.silence.data.CourseSessionEntity
import com.example.silence.data.HolidayEntity
import com.example.silence.data.ParsedCourse
import com.example.silence.data.PeriodEntity
import com.example.silence.data.ScheduleEventEntity
import com.example.silence.data.SettingsStore
import com.example.silence.data.TimetableEntity
import com.example.silence.domain.ScheduleLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.TreeMap
import java.util.zip.ZipInputStream

class CourseImportManager(private val context: Context) {
    suspend fun parseIcs(uri: Uri): CalendarImportData = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "无法读取所选日历文件" }.bufferedReader(Charsets.UTF_8).readText()
        }
        val displayName = context.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
        val calendarName = displayName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "日历课表"
        IcsCourseParser.parse(text, calendarName)
    }

    suspend fun parseExcel(uri: Uri): List<ParsedCourse> = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "无法读取所选文件" }.readBytes()
        }
        val tables = if (bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            parseXlsx(bytes)
        } else {
            parseXls(bytes)
        }
        tables.flatMap { parseRows(it) }.distinctBy {
            listOf(it.name, it.room, it.teacher, it.dayOfWeek, it.startPeriod, it.endPeriod, it.weekRanges)
        }
    }

    private fun parseXls(bytes: ByteArray): List<List<List<String>>> {
        val workbook = jxl.Workbook.getWorkbook(ByteArrayInputStream(bytes))
        return try {
            (0 until workbook.numberOfSheets).map { sheetIndex ->
                val sheet = workbook.getSheet(sheetIndex)
                (0 until sheet.rows).map { row ->
                    (0 until sheet.columns).map { column -> sheet.getCell(column, row).contents.trim() }
                }
            }
        } finally {
            workbook.close()
        }
    }

    private fun parseXlsx(bytes: ByteArray): List<List<List<String>>> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == "xl/sharedStrings.xml" || entry.name.startsWith("xl/worksheets/") && entry.name.endsWith(".xml")) {
                    entries[entry.name] = zip.readBytes()
                }
                zip.closeEntry()
            }
        }
        val shared = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        return entries.filterKeys { it.startsWith("xl/worksheets/") }.toSortedMap().values.map { parseWorksheet(it, shared) }
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val parser = android.util.Xml.newPullParser().apply { setInput(ByteArrayInputStream(bytes), "UTF-8") }
        val result = mutableListOf<String>()
        var current: StringBuilder? = null
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> if (parser.name == "si") current = StringBuilder()
                XmlPullParser.TEXT -> current?.append(parser.text)
                XmlPullParser.END_TAG -> if (parser.name == "si") {
                    result += current.toString()
                    current = null
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseWorksheet(bytes: ByteArray, shared: List<String>): List<List<String>> {
        val parser = android.util.Xml.newPullParser().apply { setInput(ByteArrayInputStream(bytes), "UTF-8") }
        val rows = mutableListOf<List<String>>()
        var cells = TreeMap<Int, String>()
        var rowNumber = 0
        var column = 0
        var cellType = ""
        var cellReference = ""
        var readValue = false
        var readText = false
        val value = StringBuilder()
        val inlineText = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> {
                        rowNumber = parser.getAttributeValue(null, "r")?.toIntOrNull() ?: (rowNumber + 1)
                        cells = TreeMap()
                    }
                    "c" -> {
                        cellReference = parser.getAttributeValue(null, "r").orEmpty()
                        column = columnIndex(cellReference)
                        cellType = parser.getAttributeValue(null, "t").orEmpty()
                        value.clear(); inlineText.clear()
                    }
                    "v" -> readValue = true
                    "t" -> readText = true
                }
                XmlPullParser.TEXT -> {
                    if (readValue) value.append(parser.text)
                    if (readText) inlineText.append(parser.text)
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v" -> readValue = false
                    "t" -> readText = false
                    "c" -> {
                        val raw = if (cellType == "inlineStr") inlineText.toString() else value.toString()
                        val text = if (cellType == "s") raw.toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty() else raw
                        cells[column] = text.trim()
                    }
                    "row" -> {
                        if (cells.isNotEmpty()) {
                            val last = cells.lastKey()
                            rows += (0..last).map { cells[it].orEmpty() }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun columnIndex(reference: String): Int {
        val letters = reference.takeWhile { it.isLetter() }.uppercase()
        if (letters.isEmpty()) return 0
        return letters.fold(0) { result, char -> result * 26 + (char - 'A' + 1) } - 1
    }

    suspend fun parseHtml(uri: Uri): List<ParsedCourse> = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "无法读取所选文件" }
            val document = Jsoup.parse(input, "UTF-8", "")
            document.select("table").flatMap { table ->
                val rows = table.select("tr").map { row -> row.select("th,td").map { it.text().trim() } }
                parseRows(rows)
            }.distinctBy { listOf(it.name, it.room, it.teacher, it.dayOfWeek, it.startPeriod, it.endPeriod, it.weekRanges) }
        }
    }

    private fun parseRows(rows: List<List<String>>): List<ParsedCourse> {
        if (rows.isEmpty()) return emptyList()
        val headerIndex = rows.indexOfFirst { row -> row.any { it.contains("课程") } && row.any { it.contains("星期") || it.contains("节") } }
        val headers = if (headerIndex >= 0) rows[headerIndex] else listOf("课程名", "教室", "教师", "星期", "节次", "周数")
        val dataRows = if (headerIndex >= 0) rows.drop(headerIndex + 1) else rows
        return dataRows.mapIndexedNotNull { index, row ->
            val name = value(row, headers, listOf("课程名称", "课程名", "课程", "名称"), 0)
            if (name.isBlank() || name == "课程名" || name == "课程名称") return@mapIndexedNotNull null
            val day = parseDay(value(row, headers, listOf("星期", "周几", "上课星期"), 3))
            val periods = parseNumbers(value(row, headers, listOf("节次", "节数", "上课节次"), 4))
            val weeksRaw = value(row, headers, listOf("周数", "周次", "上课周"), 5).ifBlank { "1-20" }
            val start = periods.firstOrNull() ?: 1
            val end = periods.lastOrNull() ?: start
            ParsedCourse(
                name = name,
                room = value(row, headers, listOf("教室", "上课地点", "地点"), 1),
                teacher = value(row, headers, listOf("教师", "老师", "任课教师"), 2),
                dayOfWeek = day,
                startPeriod = start,
                endPeriod = end,
                weekRanges = normalizeWeeks(weeksRaw),
                oddEven = when {
                    weeksRaw.contains("单") -> 1
                    weeksRaw.contains("双") -> 2
                    else -> 0
                },
                colorIndex = index % 6
            )
        }
    }

    private fun value(row: List<String>, headers: List<String>, aliases: List<String>, fallback: Int): String {
        val index = headers.indexOfFirst { header -> aliases.any { alias -> header.replace(" ", "").contains(alias) } }
        return row.getOrElse(if (index >= 0) index else fallback) { "" }.trim()
    }

    private fun parseNumbers(value: String): List<Int> = Regex("\\d+").findAll(value).map { it.value.toInt() }.toList()

    private fun parseDay(value: String): Int = when {
        value.contains("一") -> 1; value.contains("二") -> 2; value.contains("三") -> 3
        value.contains("四") -> 4; value.contains("五") -> 5; value.contains("六") -> 6
        value.contains("日") || value.contains("天") -> 7
        else -> value.toIntOrNull()?.let { if (it == 0) 7 else it.coerceIn(1, 7) } ?: 1
    }

    private fun normalizeWeeks(value: String): String {
        val cleaned = value.replace("周", "").replace("单", "").replace("双", "").replace(" ", "")
        return cleaned.ifBlank { "1-20" }
    }
}

class BackupManager(private val repository: AppRepository) {
    suspend fun export(uri: Uri) = withContext(Dispatchers.IO) {
        val snapshot = repository.snapshot()
        val db = repository.database
        val root = JSONObject()
            .put("format", "silence-backup")
            .put("version", 1)
            .put("settings", settingsJson(snapshot.settings))
            .put("timetables", db.timetableDao().getAll().map { timetableJson(it) }.toJsonArray())
            .put("courses", db.courseDao().getAll().map { courseJson(it) }.toJsonArray())
            .put("sessions", db.courseDao().getAllSessions().map { sessionJson(it) }.toJsonArray())
            .put("periods", db.periodDao().getAll().map { periodJson(it) }.toJsonArray())
            .put("events", db.eventDao().getAll().map { eventJson(it) }.toJsonArray())
            .put("holidays", db.holidayDao().getAll().map { holidayJson(it) }.toJsonArray())
        repository.context.contentResolver.openOutputStream(uri, "wt").use { output ->
            requireNotNull(output) { "无法写入备份文件" }
            output.write(root.toString(2).toByteArray(Charsets.UTF_8))
        }
    }

    suspend fun import(uri: Uri) = withContext(Dispatchers.IO) {
        val text = repository.context.contentResolver.openInputStream(uri).use {
            requireNotNull(it) { "无法读取备份文件" }.bufferedReader().readText()
        }
        val root = JSONObject(text)
        require(root.optString("format") == "silence-backup") { "不是silence备份文件" }
        val timetables = root.getJSONArray("timetables").mapObject { json ->
            TimetableEntity(
                id = json.long("id"), name = json.string("name"), startDate = json.string("startDate"),
                weekStartSunday = json.bool("weekStartSunday", true), currentWeek = json.int("currentWeek", 1),
                semesterWeeks = json.int("semesterWeeks", 20), periodsPerDay = json.int("periodsPerDay", 11),
                showSaturday = json.bool("showSaturday", true), showSunday = json.bool("showSunday", true),
                showNonCurrentWeek = json.bool("showNonCurrentWeek", false), cellHeightDp = json.int("cellHeightDp", 56),
                cornerRadiusDp = json.int("cornerRadiusDp", 8), courseOpacity = json.double("courseOpacity", 0.82).toFloat(),
                backgroundStyle = json.int("backgroundStyle", 0), textSizeSp = json.int("textSizeSp", 11)
            )
        }
        val courses = root.getJSONArray("courses").mapObject { CourseEntity(it.long("id"), it.long("timetableId"), it.string("name"), it.int("colorIndex"), it.string("credit")) }
        val sessions = root.getJSONArray("sessions").mapObject {
            CourseSessionEntity(it.long("id"), it.long("courseId"), it.string("weekRanges"), it.int("oddEven"), it.int("dayOfWeek"), it.int("startPeriod"), it.int("endPeriod"), it.string("customStart"), it.string("customEnd"), it.string("room"), it.string("teacher"), it.string("note"))
        }
        val periods = root.getJSONArray("periods").mapObject { PeriodEntity(it.long("id"), it.long("timetableId"), it.int("number"), it.string("start"), it.string("end")) }
        val events = root.getJSONArray("events").mapObject { ScheduleEventEntity(it.long("id"), it.long("timetableId"), it.string("title"), it.string("date"), it.string("start"), it.string("end"), it.string("note"), it.int("colorIndex", 4)) }
        val holidays = root.getJSONArray("holidays").mapObject { HolidayEntity(it.long("id"), it.long("timetableId"), it.string("date"), it.string("name")) }
        repository.database.withTransaction {
            repository.database.clearAllTables()
            repository.database.timetableDao().insertAll(timetables)
            repository.database.courseDao().insertCourses(courses)
            repository.database.courseDao().insertSessions(sessions)
            repository.database.periodDao().insertAll(periods)
            repository.database.eventDao().insertAll(events)
            repository.database.holidayDao().insertAll(holidays)
        }
        val settings = settingsFromJson(root.optJSONObject("settings") ?: JSONObject())
        val active = settings.activeTimetableId.takeIf { id -> timetables.any { it.id == id } } ?: timetables.first().id
        repository.settingsStore.restoreConfiguration(settings.copy(activeTimetableId = active, defaultTimetableId = settings.defaultTimetableId.takeIf { id -> timetables.any { it.id == id } } ?: active))
    }

    private fun settingsJson(s: AppSettings) = JSONObject()
        .put("activeTimetableId", s.activeTimetableId).put("defaultTimetableId", s.defaultTimetableId)
        .put("silenceEnabled", s.silenceEnabled).put("autoStartEnabled", s.autoStartEnabled)
        .put("advanceMinutes", s.advanceMinutes)
        .put("silenceMode", s.silenceMode).put("restoreDelayMinutes", s.restoreDelayMinutes)

    private fun settingsFromJson(j: JSONObject) = AppSettings(
        activeTimetableId = j.long("activeTimetableId"), defaultTimetableId = j.long("defaultTimetableId"),
        silenceEnabled = j.bool("silenceEnabled"), autoStartEnabled = j.bool("autoStartEnabled", true),
        advanceMinutes = j.int("advanceMinutes", 5),
        silenceMode = j.string("silenceMode", "vibrate"), restoreDelayMinutes = j.int("restoreDelayMinutes")
    )

    private fun timetableJson(v: TimetableEntity) = JSONObject().put("id", v.id).put("name", v.name).put("startDate", v.startDate).put("weekStartSunday", v.weekStartSunday).put("currentWeek", v.currentWeek).put("semesterWeeks", v.semesterWeeks).put("periodsPerDay", v.periodsPerDay).put("showSaturday", v.showSaturday).put("showSunday", v.showSunday).put("showNonCurrentWeek", v.showNonCurrentWeek).put("cellHeightDp", v.cellHeightDp).put("cornerRadiusDp", v.cornerRadiusDp).put("courseOpacity", v.courseOpacity.toDouble()).put("backgroundStyle", v.backgroundStyle).put("textSizeSp", v.textSizeSp)
    private fun courseJson(v: CourseEntity) = JSONObject().put("id", v.id).put("timetableId", v.timetableId).put("name", v.name).put("colorIndex", v.colorIndex).put("credit", v.credit)
    private fun sessionJson(v: CourseSessionEntity) = JSONObject().put("id", v.id).put("courseId", v.courseId).put("weekRanges", v.weekRanges).put("oddEven", v.oddEven).put("dayOfWeek", v.dayOfWeek).put("startPeriod", v.startPeriod).put("endPeriod", v.endPeriod).put("customStart", v.customStart).put("customEnd", v.customEnd).put("room", v.room).put("teacher", v.teacher).put("note", v.note)
    private fun periodJson(v: PeriodEntity) = JSONObject().put("id", v.id).put("timetableId", v.timetableId).put("number", v.number).put("start", v.start).put("end", v.end)
    private fun eventJson(v: ScheduleEventEntity) = JSONObject().put("id", v.id).put("timetableId", v.timetableId).put("title", v.title).put("date", v.date).put("start", v.start).put("end", v.end).put("note", v.note).put("colorIndex", v.colorIndex)
    private fun holidayJson(v: HolidayEntity) = JSONObject().put("id", v.id).put("timetableId", v.timetableId).put("date", v.date).put("name", v.name)
}

object IcsExporter {
    suspend fun export(repository: AppRepository, uri: Uri) = withContext(Dispatchers.IO) {
        val content = build(repository.snapshot())
        repository.context.contentResolver.openOutputStream(uri, "wt").use {
            requireNotNull(it) { "无法保存日历文件" }.write(content.toByteArray(Charsets.UTF_8))
        }
    }

    fun build(snapshot: com.example.silence.data.AppSnapshot): String {
        val start = ScheduleLogic.semesterMonday(snapshot.active)
        val end = start.plusWeeks(snapshot.active.semesterWeeks.toLong()).minusDays(1)
        val occurrences = ScheduleLogic.occurrences(snapshot, start, end)
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").format(LocalDateTime.now().atZone(ZoneId.of("UTC")))
        return buildString {
            append("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Silence//Course Schedule//ZH-CN\r\nCALSCALE:GREGORIAN\r\n")
            occurrences.forEach { item ->
                val date = item.date.format(DateTimeFormatter.BASIC_ISO_DATE)
                append("BEGIN:VEVENT\r\nUID:${item.key.replace(":", "-")}@silence.local\r\nDTSTAMP:$stamp\r\n")
                append("DTSTART:${date}T${ScheduleLogic.minuteToTime(item.startMinute).replace(":", "")}00\r\n")
                append("DTEND:${date}T${ScheduleLogic.minuteToTime(item.endMinute).replace(":", "")}00\r\n")
                append("SUMMARY:${escape(item.course.course.name)}\r\nLOCATION:${escape(item.session.room)}\r\n")
                append("DESCRIPTION:${escape("教师：${item.session.teacher}\n${item.session.note}")}\r\nEND:VEVENT\r\n")
            }
            append("END:VCALENDAR\r\n")
        }
    }

    private fun escape(value: String) = value.replace("\\", "\\\\").replace("\n", "\\n").replace(",", "\\,").replace(";", "\\;")
}

private fun JSONObject.long(key: String) = optLong(key)
private fun JSONObject.int(key: String, fallback: Int = 0) = optInt(key, fallback)
private fun JSONObject.double(key: String, fallback: Double) = optDouble(key, fallback)
private fun JSONObject.string(key: String, fallback: String = "") = optString(key, fallback)
private fun JSONObject.bool(key: String, fallback: Boolean = false) = optBoolean(key, fallback)
private fun List<Any>.toJsonArray() = JSONArray(this)
private inline fun <T> JSONArray.mapObject(transform: (JSONObject) -> T): List<T> = (0 until length()).map { transform(getJSONObject(it)) }
