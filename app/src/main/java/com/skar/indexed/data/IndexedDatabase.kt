package com.skar.indexed.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SubjectEntity::class, ChapterEntity::class, CardEntity::class, CardFts::class],
    version = 1,
    exportSchema = true,
)
abstract class IndexedDatabase : RoomDatabase() {
    abstract fun dao(): LibraryDao

    companion object {
        fun create(context: Context): IndexedDatabase =
            Room.databaseBuilder(context, IndexedDatabase::class.java, "indexed.db").build()
    }
}
