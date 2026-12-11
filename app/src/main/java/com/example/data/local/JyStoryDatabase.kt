package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        StoryEntity::class,
        ChapterEntity::class,
        SavedWordEntity::class,
        DictionaryCacheEntity::class,
        LineTranslationEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class JyStoryDatabase : RoomDatabase() {
    abstract fun storyDao(): StoryDao
    abstract fun chapterDao(): ChapterDao
    abstract fun wordDao(): WordDao

    companion object {
        /**
         * Adds the line-translation cache. Existing stories, chapters and saved words are untouched:
         * the table is new, so nothing has to be copied or rebuilt.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `line_translations` " +
                        "(`sourceText` TEXT NOT NULL, `arabicText` TEXT NOT NULL, " +
                        "`cachedAt` INTEGER NOT NULL, PRIMARY KEY(`sourceText`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_line_translations_cachedAt` " +
                        "ON `line_translations` (`cachedAt`)",
                )
            }
        }

        @Volatile
        private var INSTANCE: JyStoryDatabase? = null

        fun getInstance(context: Context): JyStoryDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JyStoryDatabase::class.java,
                    "jy_story.db",
                ).addMigrations(MIGRATION_1_2)
                    .build().also { INSTANCE = it }
            }
        }
    }
}
