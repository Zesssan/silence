package com.example.silence.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update

@Dao
interface TimetableDao {
    @Query("SELECT * FROM timetables ORDER BY id")
    suspend fun getAll(): List<TimetableEntity>

    @Query("SELECT * FROM timetables WHERE id = :id")
    suspend fun getById(id: Long): TimetableEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: TimetableEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<TimetableEntity>)

    @Update
    suspend fun update(item: TimetableEntity)

    @Delete
    suspend fun delete(item: TimetableEntity)
}

@Dao
interface CourseDao {
    @Transaction
    @Query("SELECT * FROM courses WHERE timetableId = :timetableId ORDER BY id")
    suspend fun getForTimetable(timetableId: Long): List<CourseWithSessions>

    @Transaction
    @Query("SELECT * FROM courses WHERE id = :courseId")
    suspend fun getById(courseId: Long): CourseWithSessions?

    @Query("SELECT * FROM courses ORDER BY id")
    suspend fun getAll(): List<CourseEntity>

    @Query("SELECT * FROM course_sessions ORDER BY id")
    suspend fun getAllSessions(): List<CourseSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCourse(item: CourseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCourses(items: List<CourseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessions(items: List<CourseSessionEntity>)

    @Update
    suspend fun updateCourse(item: CourseEntity)

    @Delete
    suspend fun deleteCourse(item: CourseEntity)

    @Query("DELETE FROM course_sessions WHERE courseId = :courseId")
    suspend fun deleteSessions(courseId: Long)

    @Query("DELETE FROM courses WHERE timetableId = :timetableId")
    suspend fun clearCourses(timetableId: Long)
}

@Dao
interface PeriodDao {
    @Query("SELECT * FROM periods WHERE timetableId = :timetableId ORDER BY number")
    suspend fun getForTimetable(timetableId: Long): List<PeriodEntity>

    @Query("SELECT * FROM periods ORDER BY id")
    suspend fun getAll(): List<PeriodEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<PeriodEntity>)

    @Query("DELETE FROM periods WHERE timetableId = :timetableId")
    suspend fun deleteForTimetable(timetableId: Long)
}

@Dao
interface EventDao {
    @Query("SELECT * FROM schedule_events WHERE timetableId = :timetableId ORDER BY date, start")
    suspend fun getForTimetable(timetableId: Long): List<ScheduleEventEntity>

    @Query("SELECT * FROM schedule_events ORDER BY id")
    suspend fun getAll(): List<ScheduleEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ScheduleEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ScheduleEventEntity>)

    @Delete
    suspend fun delete(item: ScheduleEventEntity)
}

@Dao
interface HolidayDao {
    @Query("SELECT * FROM holidays WHERE timetableId = :timetableId ORDER BY date")
    suspend fun getForTimetable(timetableId: Long): List<HolidayEntity>

    @Query("SELECT * FROM holidays ORDER BY id")
    suspend fun getAll(): List<HolidayEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<HolidayEntity>)
}
