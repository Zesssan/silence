package com.example.silence.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TimetableEntity::class,
        CourseEntity::class,
        CourseSessionEntity::class,
        PeriodEntity::class,
        ScheduleEventEntity::class,
        HolidayEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun timetableDao(): TimetableDao
    abstract fun courseDao(): CourseDao
    abstract fun periodDao(): PeriodDao
    abstract fun eventDao(): EventDao
    abstract fun holidayDao(): HolidayDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE timetables ADD COLUMN customBackground TEXT")
            }
        }

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "silence.db"
            ).addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
    }
}
