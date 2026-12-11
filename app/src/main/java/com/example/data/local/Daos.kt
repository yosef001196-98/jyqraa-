package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface StoryDao {
    @Transaction
    @Query("SELECT * FROM stories ORDER BY createdAt ASC")
    fun observeStoriesWithChapters(): Flow<List<StoryWithChapters>>

    @Query("SELECT * FROM stories ORDER BY createdAt ASC")
    suspend fun getAllStories(): List<StoryEntity>

    @Query("SELECT * FROM stories WHERE LOWER(title) = LOWER(:title) LIMIT 1")
    suspend fun findStoryByTitle(title: String): StoryEntity?

    @Query("SELECT * FROM stories WHERE id = :storyId LIMIT 1")
    suspend fun getStoryById(storyId: String): StoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStory(story: StoryEntity)

    @Update
    suspend fun updateStory(story: StoryEntity)

    @Query("UPDATE stories SET isExpanded = :expanded WHERE id = :storyId")
    suspend fun setExpanded(storyId: String, expanded: Boolean)

    @Query("UPDATE stories SET title = :title WHERE id = :storyId")
    suspend fun renameStory(storyId: String, title: String)

    @Query("DELETE FROM stories WHERE id = :storyId")
    suspend fun deleteStoryById(storyId: String)
}

@Dao
interface ChapterDao {
    @Query("SELECT * FROM chapters ORDER BY orderIndex ASC, updatedAt ASC")
    suspend fun getAllChapters(): List<ChapterEntity>

    @Query("SELECT * FROM chapters WHERE storyId = :storyId ORDER BY orderIndex ASC, updatedAt ASC")
    suspend fun getChaptersForStory(storyId: String): List<ChapterEntity>

    @Query("SELECT * FROM chapters WHERE id = :chapterId LIMIT 1")
    fun observeChapter(chapterId: String): Flow<ChapterEntity?>

    @Query("SELECT * FROM chapters WHERE id = :chapterId LIMIT 1")
    suspend fun getChapterById(chapterId: String): ChapterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChapter(chapter: ChapterEntity)

    @Update
    suspend fun updateChapter(chapter: ChapterEntity)

    @Query("UPDATE chapters SET lastPositionMs = :posMs, durationMs = CASE WHEN :durMs > 0 THEN :durMs ELSE durationMs END, updatedAt = :updatedAt WHERE id = :chapterId")
    suspend fun updatePlaybackProgress(chapterId: String, posMs: Long, durMs: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE chapters SET scrollIndex = :scrollIndex WHERE id = :chapterId")
    suspend fun updateScrollIndex(chapterId: String, scrollIndex: Int)

    @Query("UPDATE chapters SET syncedTimesJson = :syncedJson, updatedAt = :updatedAt WHERE id = :chapterId")
    suspend fun updateSyncedTimes(chapterId: String, syncedJson: String?, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM chapters WHERE id = :chapterId")
    suspend fun deleteChapterById(chapterId: String)
}

@Dao
interface WordDao {
    @Query("SELECT * FROM saved_words ORDER BY savedAt DESC")
    fun observeSavedWords(): Flow<List<SavedWordEntity>>

    @Query("SELECT * FROM saved_words ORDER BY savedAt DESC")
    suspend fun getAllSavedWords(): List<SavedWordEntity>

    @Query("SELECT * FROM saved_words WHERE LOWER(word) = LOWER(:word) LIMIT 1")
    suspend fun findSavedWord(word: String): SavedWordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWord(word: SavedWordEntity)

    @Query("UPDATE saved_words SET masteryLevel = :level WHERE word = :word")
    suspend fun updateMasteryLevel(word: String, level: Int)

    /** One answered review card: new level, one more review, and the time it was answered. */
    @Query(
        "UPDATE saved_words SET masteryLevel = :level, reviewCount = reviewCount + 1, " +
            "lastReviewedAt = :reviewedAt WHERE word = :word",
    )
    suspend fun markReviewed(word: String, level: Int, reviewedAt: Long)

    @Query("SELECT * FROM saved_lines ORDER BY savedAt DESC")
    fun observeSavedLines(): Flow<List<SavedLineEntity>>

    @Query("SELECT * FROM saved_lines ORDER BY savedAt DESC")
    suspend fun getAllSavedLines(): List<SavedLineEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLine(line: SavedLineEntity)

    @Query("DELETE FROM saved_lines WHERE sourceText = :sourceText")
    suspend fun deleteLine(sourceText: String)

    @Query("DELETE FROM saved_words WHERE LOWER(word) = LOWER(:word)")
    suspend fun deleteWord(word: String)

    @Query("SELECT * FROM dictionary_cache WHERE wordLower = :wordLower LIMIT 1")
    suspend fun getCachedWord(wordLower: String): DictionaryCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun cacheWord(entry: DictionaryCacheEntity)

    @Query("SELECT * FROM line_translations WHERE sourceText = :sourceText LIMIT 1")
    suspend fun getLineTranslation(sourceText: String): LineTranslationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun cacheLineTranslation(entry: LineTranslationEntity)

    /** Keeps the table from growing without limit on a phone that reads a lot. */
    @Query(
        "DELETE FROM line_translations WHERE sourceText NOT IN " +
            "(SELECT sourceText FROM line_translations ORDER BY cachedAt DESC LIMIT :keep)",
    )
    suspend fun pruneLineTranslations(keep: Int)
}
