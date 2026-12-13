package com.peak.fitness.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        ProfileEntity::class,
        PlanDayEntity::class,
        ExerciseEntity::class,
        SetLogEntity::class,
        SessionEntity::class,
        AppMetaEntity::class
    ],
    version = PeakDatabase.SCHEMA_VERSION,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class PeakDatabase : RoomDatabase() {

    abstract fun planDao(): PlanDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun profileDao(): ProfileDao
    abstract fun metaDao(): MetaDao

    companion object {
        const val SCHEMA_VERSION = 1
        const val DB_NAME = "peak.db"

        fun build(context: Context): PeakDatabase =
            Room.databaseBuilder(context, PeakDatabase::class.java, DB_NAME)
                .build()
    }
}