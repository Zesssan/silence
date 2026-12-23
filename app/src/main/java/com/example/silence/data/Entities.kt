package com.example.silence.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "timetables")
data class TimetableEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val startDate: String,
    val weekStartSunday: Boolean = true,
    val currentWeek: Int = 1,
    val semesterWeeks: Int = 20,
    val periodsPerDay: Int = 11,
    val showSaturday: Boolean = true,
    val showSunday: Boolean = true,
    val showNonCurrentWeek: Boolean = false,
    val cellHeightDp: Int = 56,
    val cornerRadiusDp: Int = 8,
    val courseOpacity: Float = 0.82f,
    val backgroundStyle: Int = 0,
    val textSizeSp: Int = 11,
    val customBackground: String? = null
)

@Entity(
    tableName = "courses",
    foreignKeys = [ForeignKey(
        entity = TimetableEntity::class,
        parentColumns = ["id"],
        childColumns = ["timetableId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("timetableId")]
)
data class CourseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timetableId: Long,
    val name: String,
    val colorIndex: Int = 0,
    val credit: String = ""
)

@Entity(
    tableName = "course_sessions",
    foreignKeys = [ForeignKey(
        entity = CourseEntity::class,
        parentColumns = ["id"],
        childColumns = ["courseId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("courseId")]
)
data class CourseSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Long,
    val weekRanges: String = "1-20",
    val oddEven: Int = 0,
    val dayOfWeek: Int = 1,
    val startPeriod: Int = 1,
    val endPeriod: Int = 2,
    val customStart: String = "",
    val customEnd: String = "",
    val room: String = "",
    val teacher: String = "",
    val note: String = ""
)

data class CourseWithSessions(
    @Embedded val course: CourseEntity,
    @Relation(parentColumn = "id", entityColumn = "courseId")
    val sessions: List<CourseSessionEntity>
)

@Entity(
    tableName = "periods",
    foreignKeys = [ForeignKey(
        entity = TimetableEntity::class,
        parentColumns = ["id"],
        childColumns = ["timetableId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("timetableId")]
)
data class PeriodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timetableId: Long,
    val number: Int,
    val start: String,
    val end: String
)

@Entity(
    tableName = "schedule_events",
    foreignKeys = [ForeignKey(
        entity = TimetableEntity::class,
        parentColumns = ["id"],
        childColumns = ["timetableId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("timetableId")]
)
data class ScheduleEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timetableId: Long,
    val title: String,
    val date: String,
    val start: String,
    val end: String,
    val note: String = "",
    val colorIndex: Int = 4
)

@Entity(
    tableName = "holidays",
    foreignKeys = [ForeignKey(
        entity = TimetableEntity::class,
        parentColumns = ["id"],
        childColumns = ["timetableId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("timetableId")]
)
data class HolidayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timetableId: Long,
    val date: String,
    val name: String = "节假日"
)
