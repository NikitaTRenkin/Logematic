package com.example.logematic.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [CircuitRow::class, ComponentRow::class, WireRow::class,
        CustomGateRow::class, LessonRow::class, LibraryStateRow::class],
    version = 1,
    exportSchema = true
)
abstract class LogematicDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao

    companion object {
        const val NAME = "logematic.db"

        fun open(context: Context): LogematicDatabase =
            Room.databaseBuilder(context.applicationContext, LogematicDatabase::class.java, NAME)
                .build()
    }
}
