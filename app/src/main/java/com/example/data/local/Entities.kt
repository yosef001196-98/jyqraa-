package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "stories")
data class StoryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val colorIndex: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val isExpanded: Boolean = true,
)

@Entity(
    tableName = "chapters",
    foreignKeys = [
        ForeignKey(
            entity = StoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["storyId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("storyId")],
)
data class ChapterEntity(
    @PrimaryKey val id: String,
    val storyId: String,
    val name: String,
    val orderIndex: Int = 0,
    val text: String,
    val audioPath: String? = null,
    val isLineMode: Boolean = false,
    val syncedTimesJson: String? = null,
    val lastPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val scrollIndex: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
)

data class StoryWithChapters(
    @Embedded val story: StoryEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "storyId",
    )
    val chapters: List<ChapterEntity>,
)

@Entity(tableName = "saved_words")
data class SavedWordEntity(
    @PrimaryKey val word: String,
    val arabicMeaning: String? = null,
    val englishDefinition: String? = null,
    val partOfSpeech: String? = null,
    val phonetic: String? = null,
    val exampleSentence: String? = null,
    val contextSentence: String? = null,
    val storyTitle: String? = null,
    val masteryLevel: Int = 0, // 0 = Learning, 1 = Familiar, 2 = Mastered
    val savedAt: Long = System.currentTimeMillis(),
    // Where he met the word. The chapter is what the end-of-chapter quiz asks about.
    val storyId: String? = null,
    val chapterId: String? = null,
    val chapterName: String? = null,
    // Daily review bookkeeping: how many times it came up, and when he last answered it.
    @ColumnInfo(defaultValue = "0") val reviewCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val lastReviewedAt: Long = 0L,
)

/**
 * A line he translated while reading, kept as a phrase to review next to the single words.
 * Keyed by the English text, so translating the same line twice adds nothing.
 */
@Entity(
    tableName = "saved_lines",
    indices = [Index("savedAt")],
)
data class SavedLineEntity(
    @PrimaryKey val sourceText: String,
    val arabicText: String,
    val storyTitle: String? = null,
    val storyId: String? = null,
    val chapterId: String? = null,
    val chapterName: String? = null,
    val savedAt: Long = System.currentTimeMillis(),
)

/**
 * One translated line of a story, kept so a second long press costs nothing and the same line
 * still reads offline. Keyed by the line's own text: the same sentence in two chapters is the
 * same translation, and there is no id to keep in step with the chapter.
 */
@Entity(
    tableName = "line_translations",
    indices = [Index("cachedAt")],
)
data class LineTranslationEntity(
    @PrimaryKey val sourceText: String,
    val arabicText: String,
    val cachedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "dictionary_cache")
data class DictionaryCacheEntity(
    @PrimaryKey val wordLower: String,
    val arabicMeaning: String? = null,
    val englishDefinition: String? = null,
    val partOfSpeech: String? = null,
    val phonetic: String? = null,
    val exampleSentence: String? = null,
    val cachedAt: Long = System.currentTimeMillis(),
)
