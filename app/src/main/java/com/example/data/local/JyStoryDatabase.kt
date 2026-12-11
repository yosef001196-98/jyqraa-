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
        SavedLineEntity::class,
    ],
    version = 3,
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

        /**
         * Learning mode: saved words remember the chapter they came from and when they were last
         * reviewed, and translated lines get their own list. Nothing is dropped or rebuilt; the
         * words he already saved keep working and simply start due for review.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `saved_words` ADD COLUMN `storyId` TEXT")
                db.execSQL("ALTER TABLE `saved_words` ADD COLUMN `chapterId` TEXT")
                db.execSQL("ALTER TABLE `saved_words` ADD COLUMN `chapterName` TEXT")
                db.execSQL("ALTER TABLE `saved_words` ADD COLUMN `reviewCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `saved_words` ADD COLUMN `lastReviewedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `saved_lines` " +
                        "(`sourceText` TEXT NOT NULL, `arabicText` TEXT NOT NULL, `storyTitle` TEXT, " +
                        "`storyId` TEXT, `chapterId` TEXT, `chapterName` TEXT, `savedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`sourceText`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_saved_lines_savedAt` " +
                        "ON `saved_lines` (`savedAt`)",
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
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build().also { INSTANCE = it }
            }
        }
    }
}
