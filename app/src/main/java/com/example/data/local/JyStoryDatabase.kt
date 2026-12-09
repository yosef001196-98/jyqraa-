package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        StoryEntity::class,
        ChapterEntity::class,
        SavedWordEntity::class,
        DictionaryCacheEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class JyStoryDatabase : RoomDatabase() {
    abstract fun storyDao(): StoryDao
    abstract fun chapterDao(): ChapterDao
    abstract fun wordDao(): WordDao

    companion object {
        @Volatile
        private var INSTANCE: JyStoryDatabase? = null

        fun getInstance(context: Context): JyStoryDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JyStoryDatabase::class.java,
                    "jy_story.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
