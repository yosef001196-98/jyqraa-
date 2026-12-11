package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.ChapterDao
import com.example.data.local.ChapterEntity
import com.example.data.local.DictionaryCacheEntity
import com.example.data.local.LineTranslationEntity
import com.example.data.local.ReaderPreferences
import com.example.data.local.ReaderSettings
import com.example.data.local.SavedLineEntity
import com.example.data.local.SavedWordEntity
import com.example.data.local.StoryDao
import com.example.data.local.StoryEntity
import com.example.data.local.StoryWithChapters
import com.example.data.local.WordDao
import com.example.data.remote.DictionaryApiService
import com.example.data.remote.EgyptianTranslationProxy
import com.example.data.remote.LineTranslationResult
import com.example.data.remote.MyMemoryTranslateService
import com.example.data.remote.ProxyTranslation
import com.example.data.remote.WordLookupResult
import com.example.domain.BackupSerializer
import com.example.domain.LineChunker
import com.example.domain.SubtitleAndPdfImporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID

/** Lines kept translated on the phone. Enough for months of reading, small enough to stay cheap. */
private const val LINE_CACHE_LIMIT = 2000

class StoryRepository(
    private val context: Context,
    private val storyDao: StoryDao,
    private val chapterDao: ChapterDao,
    private val wordDao: WordDao,
    private val dictionaryApi: DictionaryApiService,
    private val translateApi: MyMemoryTranslateService,
    private val sentenceProxy: EgyptianTranslationProxy = EgyptianTranslationProxy(),
    val preferences: ReaderPreferences,
) {
    val storiesWithChapters: Flow<List<StoryWithChapters>> = storyDao.observeStoriesWithChapters()
    val savedWords: Flow<List<SavedWordEntity>> = wordDao.observeSavedWords()
    val savedLines: Flow<List<SavedLineEntity>> = wordDao.observeSavedLines()
    val settings: Flow<ReaderSettings> = preferences.settingsFlow

    fun observeChapter(chapterId: String): Flow<ChapterEntity?> = chapterDao.observeChapter(chapterId)

    suspend fun getChapter(chapterId: String): ChapterEntity? = chapterDao.getChapterById(chapterId)

    suspend fun getStory(storyId: String): StoryEntity? = storyDao.getStoryById(storyId)

    suspend fun toggleStoryExpanded(storyId: String, expanded: Boolean) {
        storyDao.setExpanded(storyId, expanded)
    }

    suspend fun renameStory(storyId: String, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isNotEmpty()) {
            storyDao.renameStory(storyId, trimmed)
        }
    }

    suspend fun deleteStory(storyId: String) {
        val chapters = chapterDao.getChaptersForStory(storyId)
        chapters.forEach { deleteAudioFile(it.audioPath) }
        storyDao.deleteStoryById(storyId)
    }

    suspend fun addChapter(
        storyTitleInput: String,
        chapterNameInput: String,
        text: String,
        isLineMode: Boolean,
        syncedTimesMs: Map<Int, Long>?,
        audioUri: Uri?,
    ): Result<Pair<StoryEntity, ChapterEntity>> = runCatching {
        val title = storyTitleInput.trim().ifEmpty { "New Story" }
        val existingStory = storyDao.findStoryByTitle(title)
        val story = existingStory ?: StoryEntity(
            id = UUID.randomUUID().toString().take(8),
            title = title,
            colorIndex = storyDao.getAllStories().size,
            isExpanded = true,
        ).also { storyDao.insertStory(it) }

        val existingChapters = chapterDao.getChaptersForStory(story.id)
        val chapterId = UUID.randomUUID().toString().take(8)
        val chapterName = chapterNameInput.trim().ifEmpty { "Chapter ${existingChapters.size + 1}" }

        val audioPath = if (audioUri != null) {
            SubtitleAndPdfImporter.copyAudioToAppStorage(context, audioUri, chapterId).getOrThrow()
        } else {
            null
        }

        val chapter = ChapterEntity(
            id = chapterId,
            storyId = story.id,
            name = chapterName,
            orderIndex = existingChapters.size,
            text = text.trim(),
            audioPath = audioPath,
            isLineMode = isLineMode,
            syncedTimesJson = BackupSerializer.encodeTimesMap(syncedTimesMs),
        )
        chapterDao.insertChapter(chapter)
        storyDao.setExpanded(story.id, true)
        preferences.setLastOpened(story.id, chapter.id)
        story to chapter
    }

    suspend fun updateChapter(
        chapterId: String,
        newName: String,
        newText: String,
        newIsLineMode: Boolean?,
        newSyncedTimesMs: Map<Int, Long>?,
        newAudioUri: Uri?,
        clearTimestampsIfTextChanged: Boolean,
    ): Result<ChapterEntity> = runCatching {
        val current = chapterDao.getChapterById(chapterId)
            ?: throw IllegalStateException("Chapter not found")
        val textChanged = newText.trim() != current.text.trim()
        val updatedAudioPath = if (newAudioUri != null) {
            deleteAudioFile(current.audioPath)
            SubtitleAndPdfImporter.copyAudioToAppStorage(context, newAudioUri, chapterId).getOrThrow()
        } else {
            current.audioPath
        }

        val updatedSyncedJson = when {
            newSyncedTimesMs != null -> BackupSerializer.encodeTimesMap(newSyncedTimesMs)
            textChanged && clearTimestampsIfTextChanged -> null
            else -> current.syncedTimesJson
        }

        val updated = current.copy(
            name = newName.trim().ifEmpty { current.name },
            text = newText.trim(),
            audioPath = updatedAudioPath,
            isLineMode = newIsLineMode ?: current.isLineMode,
            syncedTimesJson = updatedSyncedJson,
            lastPositionMs = if (newAudioUri != null) 0L else current.lastPositionMs,
            updatedAt = System.currentTimeMillis(),
        )
        chapterDao.updateChapter(updated)
        updated
    }

    suspend fun deleteChapter(chapter: ChapterEntity) {
        deleteAudioFile(chapter.audioPath)
        chapterDao.deleteChapterById(chapter.id)
        val remaining = chapterDao.getChaptersForStory(chapter.storyId)
        if (remaining.isEmpty()) {
            storyDao.deleteStoryById(chapter.storyId)
        }
    }

    suspend fun saveChapterSyncedTimes(chapterId: String, syncedTimes: Map<Int, Long>?) {
        chapterDao.updateSyncedTimes(chapterId, BackupSerializer.encodeTimesMap(syncedTimes))
    }

    suspend fun savePlaybackProgress(chapterId: String, positionMs: Long, durationMs: Long) {
        chapterDao.updatePlaybackProgress(chapterId, positionMs, durationMs)
    }

    suspend fun saveScrollIndex(chapterId: String, scrollIndex: Int) {
        chapterDao.updateScrollIndex(chapterId, scrollIndex)
    }

    suspend fun getNextChapter(storyId: String, currentChapterId: String): ChapterEntity? {
        val chapters = chapterDao.getChaptersForStory(storyId)
        val idx = chapters.indexOfFirst { it.id == currentChapterId }
        return if (idx >= 0 && idx + 1 < chapters.size) chapters[idx + 1] else null
    }

    suspend fun lookupWord(rawWord: String): WordLookupResult = coroutineScope {
        val clean = rawWord.trim()
        val lower = clean.lowercase(Locale.US)

        val saved = wordDao.findSavedWord(clean)
        if (saved != null && (!saved.arabicMeaning.isNullOrBlank() || !saved.englishDefinition.isNullOrBlank())) {
            return@coroutineScope WordLookupResult(
                word = clean,
                phonetic = saved.phonetic,
                partOfSpeech = saved.partOfSpeech,
                englishDefinition = saved.englishDefinition,
                exampleSentence = saved.exampleSentence,
                arabicMeaning = saved.arabicMeaning,
                fromCache = true,
            )
        }

        val cached = wordDao.getCachedWord(lower)
        if (cached != null && (!cached.arabicMeaning.isNullOrBlank() || !cached.englishDefinition.isNullOrBlank())) {
            return@coroutineScope WordLookupResult(
                word = clean,
                phonetic = cached.phonetic,
                partOfSpeech = cached.partOfSpeech,
                englishDefinition = cached.englishDefinition,
                exampleSentence = cached.exampleSentence,
                arabicMeaning = cached.arabicMeaning,
                fromCache = true,
            )
        }

        val dictDeferred = async {
            runCatching { dictionaryApi.lookupWord(lower) }.getOrNull()?.firstOrNull()
        }
        val arDeferred = async {
            runCatching { translateApi.translateEnToAr(lower) }.getOrNull()?.responseData?.translatedText
                ?.takeIf { text ->
                    text.isNotBlank() &&
                        !text.equals(lower, ignoreCase = true) &&
                        !text.contains("MYMEMORY", ignoreCase = true) &&
                        !text.contains("QUERY LENGTH", ignoreCase = true)
                }
        }

        val dictEntry = dictDeferred.await()
        val arabic = arDeferred.await()

        val phonetic = dictEntry?.phonetic?.takeIf { it.isNotBlank() }
            ?: dictEntry?.phonetics?.firstNotNullOfOrNull { it.text?.takeIf { t -> t.isNotBlank() } }
        val firstMeaning = dictEntry?.meanings?.firstOrNull()
        val firstDef = firstMeaning?.definitions?.firstOrNull()

        val result = WordLookupResult(
            word = clean,
            phonetic = phonetic,
            partOfSpeech = firstMeaning?.partOfSpeech,
            englishDefinition = firstDef?.definition,
            exampleSentence = firstDef?.example,
            arabicMeaning = arabic,
            fromCache = false,
        )

        if (!result.arabicMeaning.isNullOrBlank() || !result.englishDefinition.isNullOrBlank()) {
            wordDao.cacheWord(
                DictionaryCacheEntity(
                    wordLower = lower,
                    arabicMeaning = result.arabicMeaning,
                    englishDefinition = result.englishDefinition,
                    partOfSpeech = result.partOfSpeech,
                    phonetic = result.phonetic,
                    exampleSentence = result.exampleSentence,
                ),
            )
        }
        result
    }

    /**
     * The Arabic for a whole line: from the cache when this line was translated before, otherwise
     * from the translation service, then stored so the next long press is instant and works offline.
     */
    suspend fun translateLine(rawText: String): LineTranslationResult = withContext(Dispatchers.IO) {
        val text = rawText.trim().replace(Regex("\\s+"), " ")
        if (text.isEmpty()) return@withContext LineTranslationResult(rawText, null)

        wordDao.getLineTranslation(text)?.let { cached ->
            if (cached.arabicText.isNotBlank()) {
                return@withContext LineTranslationResult(text, cached.arabicText, fromCache = true)
            }
        }

        val arabic = try {
            translateInPieces(text)
        } catch (e: IOException) {
            // No route to the service at all. Say so, instead of pretending the line has none.
            return@withContext LineTranslationResult(text, null, needsNetwork = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

        if (arabic.isNullOrBlank()) return@withContext LineTranslationResult(text, null)

        // A cache write must never be the thing that breaks a translation the reader already has.
        runCatching {
            wordDao.cacheLineTranslation(LineTranslationEntity(sourceText = text, arabicText = arabic))
            wordDao.pruneLineTranslations(LINE_CACHE_LIMIT)
        }
        LineTranslationResult(text, arabic)
    }

    /**
     * The Arabic for the sentences he is reading, without being asked.
     *
     * Cached per sentence text first, so a sentence he has met before costs nothing and reads
     * offline. Whatever is left goes out as one small request. A failure returns what was cached
     * and says nothing: the reader must never show him an error because a translation was slow.
     */
    /**
     * What is already on the phone for these sentences, without asking anyone.
     *
     * The reader uses this when it opens a chapter: a sentence translated in an earlier chapter, or
     * on an earlier read, is shown straight away instead of waiting for a request that will only
     * come back with what the cache already had.
     */
    suspend fun cachedTranslations(texts: List<String>): Map<String, String> = withContext(Dispatchers.IO) {
        val out = mutableMapOf<String, String>()
        texts.map { it.trim() }.filter { it.isNotEmpty() }.distinct().forEach { text ->
            val cached = runCatching { wordDao.getLineTranslation(text)?.arabicText }.getOrNull()
            if (!cached.isNullOrBlank()) out[text] = cached
        }
        out
    }

    suspend fun translateSentencesForReading(texts: List<String>): Map<String, String> = withContext(Dispatchers.IO) {
        val wanted = texts.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (wanted.isEmpty()) return@withContext emptyMap()

        val out = mutableMapOf<String, String>()
        val missing = mutableListOf<String>()
        for (text in wanted) {
            val cached = runCatching { wordDao.getLineTranslation(text)?.arabicText }.getOrNull()
            if (!cached.isNullOrBlank()) out[text] = cached else missing += text
        }
        if (missing.isEmpty()) return@withContext out

        val batch = missing.take(EgyptianTranslationProxy.MAX_LINES_PER_REQUEST)
        when (val result = sentenceProxy.translateLines(batch)) {
            is ProxyTranslation.Ok -> {
                result.lines.forEachIndexed { index, arabic ->
                    val text = batch.getOrNull(index) ?: return@forEachIndexed
                    if (arabic.isBlank()) return@forEachIndexed
                    out[text] = arabic
                    runCatching {
                        wordDao.cacheLineTranslation(LineTranslationEntity(sourceText = text, arabicText = arabic))
                    }
                }
                runCatching { wordDao.pruneLineTranslations(LINE_CACHE_LIMIT) }
            }
            is ProxyTranslation.Failed -> Unit
        }
        out
    }

    private suspend fun translateInPieces(text: String): String? {
        val translated = mutableListOf<String>()
        for (piece in LineChunker.split(text)) {
            val out = translateApi.translateEnToAr(piece).responseData?.translatedText?.trim()
            if (out.isNullOrBlank() || isTranslationServiceComplaint(out)) return null
            translated += out
        }
        return translated.joinToString(" ").trim().ifBlank { null }
    }

    /** The service answers a quota or length problem with prose in the translated field. */
    private fun isTranslationServiceComplaint(text: String): Boolean =
        text.contains("MYMEMORY", ignoreCase = true) ||
            text.contains("QUERY LENGTH", ignoreCase = true) ||
            text.contains("INVALID LANGUAGE PAIR", ignoreCase = true)

    suspend fun saveOrUpdateWord(
        word: String,
        lookup: WordLookupResult?,
        contextSentence: String?,
        storyTitle: String?,
        storyId: String? = null,
        chapterId: String? = null,
        chapterName: String? = null,
    ) {
        val existing = wordDao.findSavedWord(word)
        wordDao.upsertWord(
            SavedWordEntity(
                word = existing?.word ?: word,
                arabicMeaning = lookup?.arabicMeaning ?: existing?.arabicMeaning,
                englishDefinition = lookup?.englishDefinition ?: existing?.englishDefinition,
                partOfSpeech = lookup?.partOfSpeech ?: existing?.partOfSpeech,
                phonetic = lookup?.phonetic ?: existing?.phonetic,
                exampleSentence = lookup?.exampleSentence ?: existing?.exampleSentence,
                contextSentence = contextSentence ?: existing?.contextSentence,
                storyTitle = storyTitle ?: existing?.storyTitle,
                masteryLevel = existing?.masteryLevel ?: 0,
                savedAt = existing?.savedAt ?: System.currentTimeMillis(),
                storyId = storyId ?: existing?.storyId,
                chapterId = chapterId ?: existing?.chapterId,
                chapterName = chapterName ?: existing?.chapterName,
                reviewCount = existing?.reviewCount ?: 0,
                lastReviewedAt = existing?.lastReviewedAt ?: 0L,
            ),
        )
    }

    /** A translated line joins the dictionary, so the phrase can be read again offline. */
    suspend fun saveTranslatedLine(
        sourceText: String,
        arabicText: String,
        storyTitle: String?,
        storyId: String? = null,
        chapterId: String? = null,
        chapterName: String? = null,
    ) {
        val text = sourceText.trim()
        if (text.isEmpty() || arabicText.isBlank()) return
        val existing = wordDao.getLineTranslation(text)
        wordDao.upsertLine(
            SavedLineEntity(
                sourceText = text,
                arabicText = arabicText,
                storyTitle = storyTitle,
                storyId = storyId,
                chapterId = chapterId,
                chapterName = chapterName,
                savedAt = existing?.cachedAt ?: System.currentTimeMillis(),
            ),
        )
    }

    suspend fun removeSavedLine(sourceText: String) {
        wordDao.deleteLine(sourceText)
    }

    /** One answered review card: remembered words climb a level, forgotten ones start again. */
    suspend fun markWordReviewed(word: String, remembered: Boolean) {
        val existing = wordDao.findSavedWord(word) ?: return
        val nextLevel = if (remembered) (existing.masteryLevel + 1).coerceAtMost(2) else 0
        wordDao.markReviewed(existing.word, nextLevel, System.currentTimeMillis())
    }

    suspend fun removeSavedWord(word: String) {
        wordDao.deleteWord(word)
    }

    suspend fun updateWordMastery(word: String, level: Int) {
        wordDao.updateMasteryLevel(word, level.coerceIn(0, 2))
    }

    suspend fun exportAllBackupJson(): String {
        val stories = storyDao.getAllStories()
        val chapters = chapterDao.getAllChapters()
        val words = wordDao.getAllSavedWords()
        return BackupSerializer.exportFullBackupJson(stories, chapters, words)
    }

    suspend fun exportSavedWordsTxt(): String {
        return BackupSerializer.exportWordsAsTxt(wordDao.getAllSavedWords())
    }

    suspend fun importBackupJson(rawJson: String): Result<Int> = runCatching {
        val payload = BackupSerializer.parseBackupJson(rawJson)
        payload.stories.forEach { storyDao.insertStory(it) }
        payload.chapters.forEach { chapter ->
            val existing = chapterDao.getChapterById(chapter.id)
            chapterDao.insertChapter(chapter.copy(audioPath = existing?.audioPath))
        }
        payload.words.forEach { wordDao.upsertWord(it) }
        payload.chapters.size + payload.words.size
    }

    private fun deleteAudioFile(path: String?) {
        if (!path.isNullOrBlank()) {
            runCatching { File(path).delete() }
        }
    }
}
