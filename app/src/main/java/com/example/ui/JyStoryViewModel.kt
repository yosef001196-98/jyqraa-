package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.JyStoryApplication
import com.example.data.local.ChapterEntity
import com.example.data.local.ReaderSettings
import com.example.data.local.SavedLineEntity
import com.example.data.local.SavedWordEntity
import com.example.data.local.StoryEntity
import com.example.data.local.StoryWithChapters
import com.example.data.remote.WordLookupResult
import com.example.data.repository.StoryRepository
import com.example.domain.AudioAligner
import com.example.domain.AudioSamples
import com.example.domain.BackupSerializer
import com.example.domain.DailyReview
import com.example.domain.ImportedTextResult
import com.example.domain.ParsedSentence
import com.example.domain.SentenceParser
import com.example.domain.SentenceTranslationPlan
import com.example.util.CrashLog
import com.example.domain.SubtitleAndPdfImporter
import com.example.player.AudioController
import com.example.player.PlayerPlaybackState
import com.example.player.TtsSpeaker
import com.example.ui.theme.ReaderThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class AppTab {
    LIBRARY,
    READER,
    LEARN,
    WORDS,
    PRACTICE,
}

data class SyncModeState(
    val targetSentenceIndex: Int = 0,
    val markedTimesMs: Map<Int, Long> = emptyMap(),
)

data class WordSelectionState(
    val sentenceIndex: Int,
    val word: String,
    val charStart: Int,
    val charEnd: Int,
    val contextSentence: String,
    val isLoading: Boolean = true,
    val lookupResult: WordLookupResult? = null,
)

/**
 * One whole line of the story, translated. [needsNetwork] is the offline case the reader has to
 * understand: the line was never translated, so nothing can be shown until there is a connection.
 */
data class LineTranslationState(
    val sentenceIndex: Int,
    val sourceText: String,
    val isLoading: Boolean = true,
    val arabicText: String? = null,
    val fromCache: Boolean = false,
    val needsNetwork: Boolean = false,
    val failed: Boolean = false,
)

data class ReaderUiState(
    val story: StoryEntity? = null,
    val chapter: ChapterEntity? = null,
    val sentences: List<ParsedSentence> = emptyList(),
    val timingsMs: List<Long> = emptyList(),
    val currentSentenceIndex: Int = -1,
    val loopSentence: Boolean = false,
    val autoFollowAudio: Boolean = true,
    val syncMode: SyncModeState? = null,
    val selectedWord: WordSelectionState? = null,
    val lineTranslation: LineTranslationState? = null,
    val sleepTimerRemainingSec: Int? = null,
    val isShadowingPausing: Boolean = false,
    /** 0..100 while the app is working out where the sentences are in the audio, else null. */
    val aligningProgress: Int? = null,
    /**
     * The Arabic of each sentence he has reached, keyed by the sentence's index in the chapter.
     *
     * Keyed by index rather than by the sentence's text on purpose: the translation is asked for by
     * text, but the row that draws it knows its index, and a key that depends on the text matching
     * exactly (trimming, whitespace, the same sentence in two chapters) is a lookup that can fail
     * silently, which is exactly what it did.
     */
    val sentenceTranslations: Map<Int, String> = emptyMap(),
)

data class ShareExportPayload(
    val fileName: String,
    val mimeType: String,
    val content: String,
)

/**
 * The daily review: a handful of saved words, one card at a time, with the Arabic meaning and the
 * sentence the word came from. Held here rather than in the screen so leaving the tab and coming
 * back does not lose his place.
 */
data class ReviewUiState(
    val active: Boolean = false,
    val cards: List<SavedWordEntity> = emptyList(),
    val index: Int = 0,
    val revealed: Boolean = false,
    val remembered: Int = 0,
    val finished: Boolean = false,
)

/**
 * One switch for the automatic alignment. Set to false and rebuild to go back to the
 * duration-based timeline in a single build if it ever makes things worse on his phone.
 */
object AutoAlign {
    const val ENABLED = true
}

private const val AUTO_ALIGN_TIMEOUT_MS = 120_000L

/** How long to stay quiet after a translation attempt came back empty. */
/**
 * The Arabic already on screen survives a second open of the same chapter, and a different chapter
 * starts with none: the same sentence text in another story is a different translation to show.
 */
/**
 * The sentences to ask for, each carrying the index it belongs to.
 *
 * The request goes out as texts and the answer comes back keyed by text, so the index has to travel
 * with the request: looking the sentence up again afterwards to find its index is how the Arabic
 * ended up attached to the wrong lines on a device.
 */
internal fun numbered(
    currentIndex: Int,
    sentences: List<String>,
    known: Set<String>,
    lookAhead: Int,
): List<Pair<Int, String>> {
    if (currentIndex !in sentences.indices) return emptyList()
    val from = currentIndex.coerceAtLeast(0)
    val until = (from + lookAhead).coerceAtMost(sentences.lastIndex)
    val out = mutableListOf<Pair<Int, String>>()
    for (i in from..until) {
        val text = sentences[i].trim()
        if (text.isEmpty() || text in known) continue
        out += i to text
    }
    return out
}

/** The answers, by the index each sentence was asked for under. */
internal fun answerByIndex(
    asked: List<Pair<Int, String>>,
    answered: Map<String, String>,
): Map<Int, String> {
    if (answered.isEmpty()) return emptyMap()
    val out = mutableMapOf<Int, String>()
    asked.forEach { (index, text) -> answered[text]?.let { out[index] = it } }
    return out
}

internal fun carriedTranslations(
    previousChapterId: String?,
    openingChapterId: String,
    previous: Map<Int, String>,
): Map<Int, String> = if (previousChapterId == openingChapterId) previous else emptyMap()

private const val TRANSLATION_RETRY_BASE_MS = 5_000L
private const val TRANSLATION_RETRY_MAX_MS = 60_000L

/** Sentences per request: the one he is on plus five ahead, about a minute of reading. */
private const val TRANSLATION_BATCH_SIZE = 6

class JyStoryViewModel(
    private val app: Application,
    private val repository: StoryRepository,
    private val audioController: AudioController,
    private val ttsSpeaker: TtsSpeaker,
) : AndroidViewModel(app) {

    val stories: StateFlow<List<StoryWithChapters>> = repository.storiesWithChapters
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedWords: StateFlow<List<SavedWordEntity>> = repository.savedWords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedLines: StateFlow<List<SavedLineEntity>> = repository.savedLines
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<ReaderSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReaderSettings())

    val playerState: StateFlow<PlayerPlaybackState> = audioController.state

    private val _currentTab = MutableStateFlow(AppTab.LIBRARY)
    val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

    private val _readerState = MutableStateFlow(ReaderUiState())
    val readerState: StateFlow<ReaderUiState> = _readerState.asStateFlow()

    private val _reviewState = MutableStateFlow(ReviewUiState())
    val reviewState: StateFlow<ReviewUiState> = _reviewState.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val _shareEvents = MutableSharedFlow<ShareExportPayload>(extraBufferCapacity = 2)
    val shareEvents: SharedFlow<ShareExportPayload> = _shareEvents.asSharedFlow()

    private var sleepTimerJob: Job? = null
    private var autoAlignJob: Job? = null
    private var shadowingJob: Job? = null
    private var lastSavedProgressAt = 0L
    private var timingsDurationMs = 0L
    private var lastTrackedMinuteAt = System.currentTimeMillis()
    private var lastShadowedSentenceIdx = -1
    private var sentenceTranslationJob: Job? = null
    /** Sentences already translated, so the same line is never paid for twice. */
    private val translatedSentences = mutableSetOf<String>()
    /** No more translation attempts before this moment: a dead connection must not become a loop. */
    private var translationQuietUntilMs = 0L
    private var translationFailures = 0
    private var chapterPrefetchJob: Job? = null
    /** Furthest sentence index already asked for in this chapter, so a batch is not re-asked. */
    private var translationWatermark = -1
    private var translationChapterId: String? = null

    init {
        observePreferencesAndRestoreLast()
        observeAudioPlayback()
        observeChapterCompletion()
        observeSentenceTranslations()
    }

    private fun observePreferencesAndRestoreLast() {
        viewModelScope.launch {
            val prefs = repository.settings.first()
            audioController.setSpeed(prefs.playbackSpeed)
            val lastChapterId = prefs.lastChapterId
            val lastStoryId = prefs.lastStoryId
            if (!lastChapterId.isNullOrBlank() && !lastStoryId.isNullOrBlank()) {
                val story = repository.getStory(lastStoryId)
                val chapter = repository.getChapter(lastChapterId)
                if (story != null && chapter != null) {
                    openChapterInternal(story, chapter, switchTab = false, autoPlay = false)
                }
            }
        }
    }

    private fun observeAudioPlayback() {
        viewModelScope.launch {
            combine(audioController.state, repository.settings) { player, prefs ->
                player to prefs
            }.collect { (player, prefs) ->
                val state = _readerState.value
                val chapter = state.chapter ?: return@collect

                val durationMs = if (player.durationMs > 0L) player.durationMs else chapter.durationMs
                // The timeline is a mapping from audio time to sentence. If the duration it was
                // built from is not the file's real duration, every sentence lands early or late
                // by a growing amount, which is what "sometimes ahead, sometimes behind" is. The
                // player's own duration is the truth, so rebuild the timeline when they disagree.
                val durationChanged = player.durationMs > 0L &&
                    timingsDurationMs > 0L &&
                    kotlin.math.abs(player.durationMs - timingsDurationMs) > 500L
                val timings = if (
                    (durationMs > 0L && state.timingsMs.isEmpty() && state.sentences.isNotEmpty()) ||
                    (durationChanged && state.sentences.isNotEmpty())
                ) {
                    val rebuilt = withContext(Dispatchers.Default) {
                        SentenceParser.computeSentenceTimingsMs(
                            sentences = state.sentences,
                            durationMs = durationMs,
                            syncedTimesMs = BackupSerializer.decodeTimesMap(chapter.syncedTimesJson),
                        )
                    }
                    timingsDurationMs = durationMs
                    rebuilt
                } else {
                    state.timingsMs
                }

                var updatedSentenceIdx = state.currentSentenceIndex
                if (timings.isNotEmpty() && player.hasMedia) {
                    val found = SentenceParser.findSentenceIndexAt(timings, player.currentPositionMs)
                    if (state.loopSentence && state.currentSentenceIndex in timings.indices && player.isPlaying) {
                        val loopIdx = state.currentSentenceIndex
                        val loopStart = timings[loopIdx]
                        val loopEnd = timings.getOrNull(loopIdx + 1) ?: durationMs
                        if (loopEnd > loopStart + 150L && player.currentPositionMs >= loopEnd - 45L) {
                            audioController.seekTo(loopStart)
                            return@collect
                        }
                    } else if (
                        prefs.shadowingPauseMs > 0L &&
                        state.syncMode == null &&
                        player.isPlaying &&
                        found > state.currentSentenceIndex &&
                        state.currentSentenceIndex >= 0 &&
                        found != lastShadowedSentenceIdx &&
                        !state.isShadowingPausing
                    ) {
                        lastShadowedSentenceIdx = found
                        triggerShadowingPause(prefs.shadowingPauseMs, timings.getOrNull(found) ?: player.currentPositionMs)
                        updatedSentenceIdx = found
                    } else if (player.isPlaying || player.currentPositionMs > 0L || updatedSentenceIdx < 0) {
                        updatedSentenceIdx = found
                    }
                }

                if (timings !== state.timingsMs || updatedSentenceIdx != state.currentSentenceIndex) {
                    // update, not value = copy: this runs on every player tick, and a translation
                    // that landed in between would otherwise be written away by a stale snapshot.
                    _readerState.update { current ->
                        current.copy(
                            timingsMs = timings,
                            currentSentenceIndex = updatedSentenceIdx,
                        )
                    }
                }

                if (player.hasMedia && durationMs > 0L) {
                    val now = System.currentTimeMillis()
                    if (now - lastSavedProgressAt > 2000L || (!player.isPlaying && player.currentPositionMs > 0L)) {
                        lastSavedProgressAt = now
                        repository.savePlaybackProgress(chapter.id, player.currentPositionMs, durationMs)
                    }
                    if (player.isPlaying && now - lastTrackedMinuteAt >= 60_000L) {
                        lastTrackedMinuteAt = now
                        repository.preferences.incrementListeningMinutes(1)
                    }
                }
            }
        }
    }

    private fun triggerShadowingPause(pauseMs: Long, resumePosMs: Long) {
        shadowingJob?.cancel()
        shadowingJob = viewModelScope.launch {
            _readerState.value = _readerState.value.copy(isShadowingPausing = true)
            audioController.pause()
            audioController.seekTo(resumePosMs)
            delay(pauseMs)
            _readerState.value = _readerState.value.copy(isShadowingPausing = false)
            audioController.play()
        }
    }

    private fun observeChapterCompletion() {
        viewModelScope.launch {
            audioController.playbackEnded.collect {
                val state = _readerState.value
                val story = state.story ?: return@collect
                val chapter = state.chapter ?: return@collect
                if (state.loopSentence) {
                    val start = state.timingsMs.getOrNull(state.currentSentenceIndex) ?: 0L
                    audioController.seekTo(start)
                    audioController.play()
                    return@collect
                }
                repository.savePlaybackProgress(chapter.id, 0L, chapter.durationMs)
                val next = repository.getNextChapter(story.id, chapter.id)
                if (next != null && !next.audioPath.isNullOrBlank()) {
                    _toastEvents.tryEmit("Next: ${next.name}")
                    openChapterInternal(story, next.copy(lastPositionMs = 0L), switchTab = false, autoPlay = true)
                }
            }
        }
    }

    /**
     * Translates the sentence he is on, and the two after it, without being asked. Runs off the
     * index, so it follows the audio and a tap on the page the same way.
     */
    private fun observeSentenceTranslations() {
        viewModelScope.launch {
            _readerState
                .map { state -> state.chapter?.id to state.currentSentenceIndex }
                .distinctUntilChanged()
                .collect { (chapterId, index) ->
                    CrashLog.crumb("translate observer chapter=${chapterId?.take(6)} idx=$index")
                    if (chapterId == null || index < 0) return@collect
                    if (chapterId != translationChapterId) {
                        translationChapterId = chapterId
                        translationWatermark = -1
                        translationQuietUntilMs = 0L
                    }
                    requestSentenceTranslations(index)
                }
        }
    }

    /**
     * The sentence he has scrolled to. Reading by scrolling is still reading, so the highlighted
     * sentence, and the Arabic under it, follow the page without him tapping a line. While the
     * audio plays the player owns the highlight, so this does nothing then.
     */
    fun followReadingSentence(index: Int) {
        val state = _readerState.value
        if (state.syncMode != null || playerState.value.isPlaying) return
        if (index !in state.sentences.indices || index == state.currentSentenceIndex) return
        CrashLog.crumb("reader followed scroll to idx=$index")
        _readerState.update { it.copy(currentSentenceIndex = index) }
    }

    /** Puts the Arabic already cached on the phone into the state, by sentence index. */
    private fun hydrateFromCache(sentences: List<ParsedSentence>) {
        val texts = sentences.map { it.text }
        if (texts.isEmpty()) return
        val chapterId = _readerState.value.chapter?.id ?: return
        viewModelScope.launch {
            val cached = runCatching { repository.cachedTranslations(texts) }.getOrDefault(emptyMap())
            if (cached.isEmpty() || _readerState.value.chapter?.id != chapterId) return@launch
            val byIndex = mutableMapOf<Int, String>()
            texts.forEachIndexed { index, text -> cached[text.trim()]?.let { byIndex[index] = it } }
            if (byIndex.isEmpty()) return@launch
            translatedSentences += cached.keys
            _readerState.update { state -> state.copy(sentenceTranslations = byIndex + state.sentenceTranslations) }
        }
    }

    /**
     * Translates the rest of the chapter in the background, a few sentences at a time, so the
     * Arabic is already there when he reaches it and is cached on the phone for the next read.
     *
     * It stops when he leaves the chapter, and gives up after a few failures in a row rather than
     * hammering a service that is having a bad day: whatever is missing stays retryable.
     */
    private fun prefetchChapterTranslations() {
        chapterPrefetchJob?.cancel()
        chapterPrefetchJob = viewModelScope.launch {
            val sentences = _readerState.value.sentences.map { it.text }
            if (sentences.isEmpty()) return@launch
            var index = 0
            var failures = 0
            while (index < sentences.size) {
                // The sentence he is actually on goes first.
                if (sentenceTranslationJob?.isActive == true) {
                    delay(600)
                    continue
                }
                val pending = numbered(
                    currentIndex = index,
                    sentences = sentences,
                    known = translatedSentences + _readerState.value.sentenceTranslations.keys
                        .mapNotNull { sentences.getOrNull(it) },
                    lookAhead = TRANSLATION_BATCH_SIZE - 1,
                )
                if (pending.isEmpty()) {
                    index += TRANSLATION_BATCH_SIZE
                    continue
                }
                val got = runCatching {
                    repository.translateSentencesForReading(pending.map { it.second })
                }.getOrDefault(emptyMap())
                if (got.isEmpty()) {
                    failures++
                    if (failures >= 3) return@launch
                    delay(3_000L * failures)
                    continue
                }
                failures = 0
                translatedSentences += got.keys
                val byIndex = answerByIndex(pending, got)
                _readerState.update { state ->
                    state.copy(sentenceTranslations = state.sentenceTranslations + byIndex)
                }
                index += TRANSLATION_BATCH_SIZE
                // Stay polite to a proxy the music app shares.
                delay(400)
            }
        }
    }

    private fun requestSentenceTranslations(currentIndex: Int) {
        if (System.currentTimeMillis() < translationQuietUntilMs) return
        if (sentenceTranslationJob?.isActive == true) return

        val state = _readerState.value
        val sentences = state.sentences.map { it.text }
        if (sentences.isEmpty()) return

        // Nothing to do while the sentences he is about to reach are already covered. This is what
        // keeps a chapter at one small request per batch instead of one per sentence.
        val windowEnd = currentIndex + SentenceTranslationPlan.LOOK_AHEAD
        val currentText = sentences.getOrNull(currentIndex)?.trim().orEmpty()
        val currentKnown = currentText.isNotEmpty() &&
            (currentText in translatedSentences || state.sentenceTranslations.containsKey(currentIndex))
        // Jumping ahead and then back leaves a hole behind the watermark; fill the sentence he is
        // actually on rather than trusting the furthest index asked for.
        if (windowEnd <= translationWatermark && currentKnown) return

        val from = if (currentKnown) maxOf(currentIndex, translationWatermark + 1) else currentIndex
        val known = translatedSentences + state.sentenceTranslations.keys
            .mapNotNull { sentences.getOrNull(it) }
        val pending = numbered(
            currentIndex = from,
            sentences = sentences,
            known = known,
            lookAhead = TRANSLATION_BATCH_SIZE - 1,
        )
        if (pending.isEmpty()) {
            translationWatermark = minOf(windowEnd, sentences.lastIndex)
            return
        }

        CrashLog.crumb("translate asking idx=$from pending=${pending.size}")
        sentenceTranslationJob = viewModelScope.launch {
            val got = runCatching {
                repository.translateSentencesForReading(pending.map { it.second })
            }.getOrDefault(emptyMap())
            if (got.isEmpty()) {
                // Nothing came back and nothing was cached. Back off, but not for long: the first
                // request of a session can fail on a bad connection, and waiting minutes for the
                // next try is what left him reading with no Arabic at all.
                CrashLog.crumb("translate nothing came back for idx=$from pending=${pending.size}")
                translationFailures++
                val wait = (TRANSLATION_RETRY_BASE_MS shl (translationFailures - 1))
                    .coerceAtMost(TRANSLATION_RETRY_MAX_MS)
                translationQuietUntilMs = System.currentTimeMillis() + wait
                return@launch
            }
            translationFailures = 0
            CrashLog.crumb("translate idx=$currentIndex got=${got.size} of ${pending.size}")
            translatedSentences += got.keys
            translationWatermark = minOf(from + TRANSLATION_BATCH_SIZE - 1, sentences.lastIndex)
            // update, not value = copy: a player tick can land between the read and the write and
            // would otherwise put back a state without these translations in it.
            val byIndex = answerByIndex(pending, got)
            _readerState.update { state ->
                state.copy(sentenceTranslations = state.sentenceTranslations + byIndex)
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _currentTab.value = tab
    }

    fun openChapter(story: StoryEntity, chapter: ChapterEntity) {
        viewModelScope.launch {
            openChapterInternal(story, chapter, switchTab = true, autoPlay = false)
        }
    }

    /**
     * Works out where each sentence starts in the recording, on its own, the first time a chapter
     * with audio is opened. The reader keeps reading meanwhile: the highlight follows the estimated
     * timeline until this lands, then it switches to the real one.
     */
    private fun startAutoAlign(chapter: ChapterEntity, sentences: List<ParsedSentence>) {
        autoAlignJob?.cancel()
        if (!AutoAlign.ENABLED) return
        val audioPath = chapter.audioPath
        if (audioPath.isNullOrBlank() || sentences.size < 2) return
        // Never overwrite timings he aligned by hand.
        if (!chapter.syncedTimesJson.isNullOrBlank()) return

        autoAlignJob = viewModelScope.launch {
            CrashLog.crumb("auto-align start ${chapter.id} sentences=${sentences.size}")
            // It must never block reading, never show an error, and never leave the highlight worse
            // than it is: any failure or a timeline that does not cover the recording leaves the
            // duration-based timeline exactly as it was.
            val finished = try {
                withTimeoutOrNull(AUTO_ALIGN_TIMEOUT_MS) { buildTimeline(chapter, sentences, audioPath) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                CrashLog.crumb("auto-align failed ${chapter.id}: ${e.message}")
                null
            }

            val current = _readerState.value
            if (finished == null || current.chapter?.id != chapter.id) {
                if (current.chapter?.id == chapter.id) {
                    _readerState.value = current.copy(aligningProgress = null)
                }
                return@launch
            }
            _readerState.value = current.copy(
                chapter = current.chapter?.copy(
                    syncedTimesJson = BackupSerializer.encodeTimesMap(finished.timings),
                    durationMs = finished.durationMs,
                ),
                timingsMs = finished.list,
                currentSentenceIndex = finished.index,
                aligningProgress = null,
            )
            _toastEvents.tryEmit("The text now follows the audio exactly")
        }
    }

    private data class Timeline(
        val timings: Map<Int, Long>,
        val list: List<Long>,
        val index: Int,
        val durationMs: Long,
    )

    /** Returns null when the recording cannot be aligned well enough to be worth using. */
    private suspend fun buildTimeline(
        chapter: ChapterEntity,
        sentences: List<ParsedSentence>,
        audioPath: String,
    ): Timeline? {
        _readerState.value = _readerState.value.copy(aligningProgress = 0)
        val envelope = withContext(Dispatchers.IO) {
            AudioSamples.envelopeFor(audioPath) { pct ->
                viewModelScope.launch {
                    val current = _readerState.value
                    if (current.chapter?.id == chapter.id) {
                        _readerState.value = current.copy(aligningProgress = pct)
                    }
                }
            }
        } ?: return null
        // A partly decoded recording would give a timeline that finishes early and runs ahead of
        // the voice for the rest of the chapter.
        if (envelope.truncated) {
            CrashLog.crumb("auto-align rejected ${chapter.id}: decode was cut short")
            return null
        }
        val durationMs = envelope.durationMs
        if (durationMs <= 0L) return null
        val segments = withContext(Dispatchers.Default) {
            AudioAligner.detectSpeechSegmentsInEnvelope(envelope.loudnessDb)
        }
        if (segments.size < 2) return null

        val starts = withContext(Dispatchers.Default) {
            AudioAligner.alignSentences(
                sentenceWeights = sentences.map { it.text.length.toDouble() },
                segments = segments,
                fallbackDurationMs = durationMs,
            )
        }
        // Sanity: the timeline has to be one value per sentence, ordered, inside the recording,
        // and its speech has to reach the end of the file. Otherwise the estimate stays in charge.
        if (starts.size != sentences.size) return null
        if (starts.first() < 0L || starts.last() > durationMs) return null
        for (i in 1 until starts.size) if (starts[i] <= starts[i - 1]) return null
        val speechEnd = segments.last().endMs
        if (speechEnd < durationMs * 0.75) {
            CrashLog.crumb("auto-align rejected ${chapter.id}: speech ends at ${speechEnd}ms of ${durationMs}ms")
            return null
        }

        val map = starts.mapIndexed { index, ms -> index to ms }.toMap()
        repository.saveChapterSyncedTimes(chapter.id, map)
        val list = withContext(Dispatchers.Default) {
            SentenceParser.computeSentenceTimingsMs(sentences, durationMs, map)
        }
        timingsDurationMs = durationMs
        val index = SentenceParser.findSentenceIndexAt(list, playerState.value.currentPositionMs)
        CrashLog.crumb(
            "auto-align done ${chapter.id}: ${segments.size} speech segments, " +
                "${durationMs}ms audio, first sentence at ${starts.first()}ms",
        )
        return Timeline(map, list, if (index >= 0) index else 0, durationMs)
    }

    /** Splits a chapter and computes its sentence timings. Never throws. */
    private fun parseChapter(chapter: ChapterEntity): Triple<List<ParsedSentence>, List<Long>, Int> {
        return try {
            val sentences = SentenceParser.splitSentences(chapter.text, chapter.isLineMode)
            val syncedMap = BackupSerializer.decodeTimesMap(chapter.syncedTimesJson)
            val timings = if (chapter.durationMs > 0L) {
                SentenceParser.computeSentenceTimingsMs(sentences, chapter.durationMs, syncedMap)
            } else {
                emptyList()
            }
            Triple(sentences, timings, -1)
        } catch (e: Exception) {
            CrashLog.crumb("chapter parse failed ${chapter.id}: ${e.message}")
            _toastEvents.tryEmit("Could not read this chapter's text")
            Triple(emptyList<ParsedSentence>(), emptyList<Long>(), -1)
        }
    }

    private suspend fun openChapterInternal(
        story: StoryEntity,
        chapter: ChapterEntity,
        switchTab: Boolean,
        autoPlay: Boolean,
    ) {
        shadowingJob?.cancel()
        lastShadowedSentenceIdx = -1
        // Nothing has to be written to disk before the reader can show the chapter, so the two
        // bookkeeping writes go last instead of holding up the text.

        // Splitting the text and computing timings is regex-heavy work over the whole chapter.
        // It runs on a background thread so the reader opens without dropping frames, a failure
        // here is reported instead of taking the app down, and the result is remembered so
        // coming back to the same chapter is instant.
        val parseStartMs = android.os.SystemClock.elapsedRealtime()
        val parsed = withContext(Dispatchers.Default) { parseChapter(chapter) }
        val sentences = parsed.first
        val timings = parsed.second
        timingsDurationMs = chapter.durationMs
        val initialIdx = when {
            timings.isNotEmpty() && chapter.lastPositionMs > 0L ->
                SentenceParser.findSentenceIndexAt(timings, chapter.lastPositionMs)
            // A chapter with no audio has no position to read from, and -1 left the reader with no
            // highlighted sentence at all, so the Arabic under it never appeared until he tapped a
            // line. He is reading, so the sentence he is on is the one the page shows.
            sentences.isEmpty() -> -1
            else -> chapter.scrollIndex.coerceIn(0, sentences.lastIndex)
        }
        CrashLog.crumb(
            "open chapter ${chapter.id} sentences=${sentences.size} chars=${chapter.text.length} " +
                "parsed in ${android.os.SystemClock.elapsedRealtime() - parseStartMs}ms",
        )

        _readerState.value = ReaderUiState(
            story = story,
            chapter = chapter,
            sentences = sentences,
            timingsMs = timings,
            currentSentenceIndex = initialIdx,
            loopSentence = false,
            autoFollowAudio = true,
            syncMode = null,
            selectedWord = null,
            sleepTimerRemainingSec = _readerState.value.sleepTimerRemainingSec,
            // Opening the same chapter again (the app restores the last one on launch, then he taps
            // it in the library) rebuilt this state with no Arabic in it, and the translation
            // request never fired again because the chapter and the sentence were unchanged. The
            // Arabic he already had is carried over instead of being wiped.
            sentenceTranslations = carriedTranslations(
                previousChapterId = _readerState.value.chapter?.id,
                openingChapterId = chapter.id,
                previous = _readerState.value.sentenceTranslations,
            ),
        )

        // Bookkeeping that the reader does not need in order to render.
        viewModelScope.launch {
            runCatching {
                repository.preferences.setLastOpened(story.id, chapter.id)
                repository.toggleStoryExpanded(story.id, true)
            }.onFailure { CrashLog.crumb("open bookkeeping failed: ${it.message}") }
        }

        CrashLog.crumb("reader opened chapter=${chapter.id} sentences=${sentences.size} idx=$initialIdx")
        startAutoAlign(chapter, sentences)
        // Anything already translated on this phone comes back into the state first: the reader
        // draws from this map, and a sentence counted as "known" without being in it is a sentence
        // with no Arabic under it.
        hydrateFromCache(sentences)
        // Ask for the sentence he is on now, whatever the previous chapter left behind.
        requestSentenceTranslations(initialIdx)
        prefetchChapterTranslations()

        audioController.loadAudio(
            audioPath = chapter.audioPath,
            chapterTitle = chapter.name,
            storyTitle = story.title,
            startPositionMs = chapter.lastPositionMs,
            autoPlay = autoPlay,
        )

        if (switchTab) {
            _currentTab.value = AppTab.READER
        }
    }

    fun toggleStoryExpanded(storyId: String, expanded: Boolean) {
        viewModelScope.launch {
            repository.toggleStoryExpanded(storyId, expanded)
        }
    }

    fun renameStory(storyId: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameStory(storyId, newTitle)
            if (_readerState.value.story?.id == storyId) {
                _readerState.value = _readerState.value.copy(
                    story = _readerState.value.story?.copy(title = newTitle.trim()),
                )
            }
            _toastEvents.tryEmit("Story updated")
        }
    }

    fun deleteStory(storyId: String) {
        viewModelScope.launch {
            if (_readerState.value.story?.id == storyId) {
                audioController.clearMedia()
                _readerState.value = ReaderUiState()
                repository.preferences.setLastOpened(null, null)
            }
            repository.deleteStory(storyId)
            _toastEvents.tryEmit("Story deleted")
        }
    }

    suspend fun importTextFile(uri: Uri): Result<ImportedTextResult> {
        return SubtitleAndPdfImporter.importTextDocument(app, uri)
    }

    fun addChapter(
        storyTitle: String,
        chapterName: String,
        text: String,
        isLineMode: Boolean,
        syncedTimesMs: Map<Int, Long>?,
        audioUri: Uri?,
        onDone: () -> Unit,
    ) {
        if (text.isBlank()) {
            _toastEvents.tryEmit("Add the story text first")
            return
        }
        viewModelScope.launch {
            repository.addChapter(
                storyTitleInput = storyTitle,
                chapterNameInput = chapterName,
                text = text,
                isLineMode = isLineMode,
                syncedTimesMs = syncedTimesMs,
                audioUri = audioUri,
            ).onSuccess { (story, chapter) ->
                onDone()
                openChapterInternal(story, chapter, switchTab = true, autoPlay = false)
                if (chapter.audioPath != null && syncedTimesMs == null) {
                    _toastEvents.tryEmit("Saved! Tip: tap Sync to match text & audio precisely")
                } else {
                    _toastEvents.tryEmit("Chapter saved")
                }
            }.onFailure { err ->
                _toastEvents.tryEmit(err.message ?: "Could not save chapter")
            }
        }
    }

    fun updateChapter(
        chapterId: String,
        newName: String,
        newText: String,
        newIsLineMode: Boolean?,
        newSyncedTimesMs: Map<Int, Long>?,
        newAudioUri: Uri?,
        onDone: () -> Unit,
    ) {
        if (newText.isBlank()) {
            _toastEvents.tryEmit("Chapter text cannot be empty")
            return
        }
        viewModelScope.launch {
            repository.updateChapter(
                chapterId = chapterId,
                newName = newName,
                newText = newText,
                newIsLineMode = newIsLineMode,
                newSyncedTimesMs = newSyncedTimesMs,
                newAudioUri = newAudioUri,
                clearTimestampsIfTextChanged = true,
            ).onSuccess { updated ->
                onDone()
                val activeStory = _readerState.value.story
                if (_readerState.value.chapter?.id == updated.id && activeStory != null) {
                    openChapterInternal(activeStory, updated, switchTab = false, autoPlay = false)
                }
                _toastEvents.tryEmit("Chapter updated")
            }.onFailure { err ->
                _toastEvents.tryEmit(err.message ?: "Could not update chapter")
            }
        }
    }

    fun deleteChapter(chapter: ChapterEntity) {
        viewModelScope.launch {
            if (_readerState.value.chapter?.id == chapter.id) {
                audioController.clearMedia()
                _readerState.value = ReaderUiState()
                repository.preferences.setLastOpened(null, null)
            }
            repository.deleteChapter(chapter)
            _toastEvents.tryEmit("Chapter deleted")
        }
    }

    // ---- Player Controls ----

    fun togglePlayPause() {
        shadowingJob?.cancel()
        _readerState.value = _readerState.value.copy(isShadowingPausing = false)
        if (!playerState.value.hasMedia) {
            _toastEvents.tryEmit("This chapter has no audio file")
            return
        }
        audioController.togglePlayPause()
    }

    fun seekTo(ms: Long) {
        shadowingJob?.cancel()
        _readerState.value = _readerState.value.copy(isShadowingPausing = false)
        audioController.seekTo(ms)
    }

    fun seekBySeconds(seconds: Int) {
        if (!playerState.value.hasMedia) return
        audioController.seekBy(seconds * 1000L)
    }

    fun setPlaybackSpeed(speed: Float) {
        audioController.setSpeed(speed)
        viewModelScope.launch {
            repository.preferences.setPlaybackSpeed(speed)
        }
    }

    fun setShadowingPause(pauseMs: Long) {
        viewModelScope.launch {
            repository.preferences.setShadowingPauseMs(pauseMs)
            val label = if (pauseMs == 0L) "Off" else "${pauseMs / 1000.0}s"
            _toastEvents.tryEmit("Shadowing pause: $label")
        }
    }

    fun toggleLoopSentence() {
        val next = !_readerState.value.loopSentence
        _readerState.value = _readerState.value.copy(loopSentence = next)
        _toastEvents.tryEmit(if (next) "Repeating current sentence" else "Sentence repeat off")
    }

    fun setAutoFollow(follow: Boolean) {
        _readerState.value = _readerState.value.copy(autoFollowAudio = follow)
    }

    fun selectSentence(index: Int) {
        val state = _readerState.value
        if (state.syncMode != null || index !in state.sentences.indices) return
        val targetMs = state.timingsMs.getOrNull(index)
        if (targetMs != null && playerState.value.hasMedia) {
            shadowingJob?.cancel()
            lastShadowedSentenceIdx = index
            audioController.seekTo(targetMs)
            if (!playerState.value.isPlaying) {
                audioController.play()
            }
            _readerState.update { current ->
                current.copy(
                    currentSentenceIndex = index,
                    autoFollowAudio = true,
                    isShadowingPausing = false,
                )
            }
        } else {
            _readerState.value = state.copy(currentSentenceIndex = index)
        }
    }

    fun stepSentence(delta: Int) {
        val state = _readerState.value
        if (state.sentences.isEmpty()) return
        val base = if (state.currentSentenceIndex < 0) (if (delta > 0) -1 else 1) else state.currentSentenceIndex
        val nextIdx = (base + delta).coerceIn(0, state.sentences.lastIndex)
        val targetMs = state.timingsMs.getOrNull(nextIdx)
        if (targetMs != null && playerState.value.hasMedia) {
            shadowingJob?.cancel()
            lastShadowedSentenceIdx = nextIdx
            audioController.seekTo(targetMs)
        }
        _readerState.value = state.copy(
            currentSentenceIndex = nextIdx,
            autoFollowAudio = true,
            isShadowingPausing = false,
        )
    }

    // ---- Sync Mode ----

    fun startSyncMode() {
        val state = _readerState.value
        if (state.chapter == null || !playerState.value.hasMedia) {
            _toastEvents.tryEmit("Add an audio file to this chapter first")
            return
        }
        _readerState.value = state.copy(
            loopSentence = false,
            autoFollowAudio = true,
            syncMode = SyncModeState(targetSentenceIndex = 0, markedTimesMs = emptyMap()),
        )
        audioController.seekTo(0L)
        audioController.play()
    }

    fun markSyncSentence() {
        val state = _readerState.value
        val sync = state.syncMode ?: return
        val idx = sync.targetSentenceIndex
        if (idx >= state.sentences.size) {
            finishSyncMode(save = true)
            return
        }
        val compensatedMs = (playerState.value.currentPositionMs - 250L).coerceAtLeast(0L)
        val updatedMap = sync.markedTimesMs + (idx to compensatedMs)
        val nextIdx = idx + 1
        if (nextIdx >= state.sentences.size) {
            _readerState.value = state.copy(syncMode = sync.copy(markedTimesMs = updatedMap))
            finishSyncMode(save = true)
        } else {
            _readerState.value = state.copy(
                syncMode = SyncModeState(targetSentenceIndex = nextIdx, markedTimesMs = updatedMap),
            )
        }
    }

    fun undoSyncSentence() {
        val state = _readerState.value
        val sync = state.syncMode ?: return
        if (sync.targetSentenceIndex <= 0) return
        val prevIdx = sync.targetSentenceIndex - 1
        _readerState.value = state.copy(
            syncMode = SyncModeState(
                targetSentenceIndex = prevIdx,
                markedTimesMs = sync.markedTimesMs - prevIdx,
            ),
        )
    }

    fun finishSyncMode(save: Boolean) {
        val state = _readerState.value
        val sync = state.syncMode ?: return
        val chapter = state.chapter
        _readerState.value = state.copy(syncMode = null)
        CrashLog.crumb("finish sync save=$save marked=${sync.markedTimesMs.size} chapter=${chapter?.id}")

        if (save && chapter != null) {
            // Re-sync only records the sentences that were tapped, so merge into the stored map
            // instead of replacing it, or a partial re-sync would drop the later sentences.
            val mergedTimes = BackupSerializer.decodeTimesMap(chapter.syncedTimesJson) + sync.markedTimesMs
            if (mergedTimes.isEmpty()) {
                _toastEvents.tryEmit("Nothing marked, timings unchanged")
                return
            }
            viewModelScope.launch {
                try {
                    repository.saveChapterSyncedTimes(chapter.id, mergedTimes)
                    val updatedChapter = chapter.copy(syncedTimesJson = BackupSerializer.encodeTimesMap(mergedTimes))
                    val dur = playerState.value.durationMs.takeIf { it > 0L } ?: updatedChapter.durationMs
                    val newTimings = withContext(Dispatchers.Default) {
                        SentenceParser.computeSentenceTimingsMs(
                            sentences = state.sentences,
                            durationMs = dur,
                            syncedTimesMs = mergedTimes,
                        )
                    }
                    val curIdx = if (newTimings.isNotEmpty()) {
                        SentenceParser.findSentenceIndexAt(newTimings, playerState.value.currentPositionMs)
                    } else {
                        state.currentSentenceIndex
                    }
                    _readerState.value = _readerState.value.copy(
                        chapter = updatedChapter,
                        timingsMs = newTimings,
                        currentSentenceIndex = curIdx,
                    )
                    _toastEvents.tryEmit("Sync saved (${sync.markedTimesMs.size} new timestamps)")
                } catch (e: Exception) {
                    _toastEvents.tryEmit("Could not save the sync: ${e.message ?: "storage error"}")
                }
            }
        }
    }

    // ---- Sleep Timer ----

    fun setSleepTimerMinutes(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _readerState.value = _readerState.value.copy(sleepTimerRemainingSec = null)
            _toastEvents.tryEmit("Sleep timer cancelled")
            return
        }
        val totalSec = minutes * 60
        _readerState.value = _readerState.value.copy(sleepTimerRemainingSec = totalSec)
        _toastEvents.tryEmit("Sleep timer set for $minutes min")
        sleepTimerJob = viewModelScope.launch {
            var remaining = totalSec
            while (remaining > 0) {
                delay(1000L)
                remaining--
                _readerState.value = _readerState.value.copy(sleepTimerRemainingSec = remaining)
            }
            audioController.pause()
            _readerState.value = _readerState.value.copy(sleepTimerRemainingSec = null)
            _toastEvents.tryEmit("Sleep timer paused audio")
        }
    }

    // ---- Word Tap & Vocabulary ----

    fun onWordTapped(
        sentenceIndex: Int,
        rawToken: String,
        charStart: Int,
        charEnd: Int,
        sentenceText: String,
    ) {
        val cleanWord = SentenceParser.cleanTappedWord(rawToken)
        if (cleanWord.isEmpty()) return

        ttsSpeaker.speakWord(cleanWord)
        val initial = WordSelectionState(
            sentenceIndex = sentenceIndex,
            word = cleanWord,
            charStart = charStart,
            charEnd = charEnd,
            contextSentence = sentenceText,
            isLoading = true,
            lookupResult = null,
        )
        _readerState.value = _readerState.value.copy(selectedWord = initial, lineTranslation = null)

        viewModelScope.launch {
            val result = repository.lookupWord(cleanWord)

            // Every word he looks up lands in his dictionary by itself. Tapping a word to hear it
            // is looking it up, and asking him to press save as well is one tap too many.
            if (!result.arabicMeaning.isNullOrBlank() || !result.englishDefinition.isNullOrBlank()) {
                val story = _readerState.value.story
                val chapter = _readerState.value.chapter
                runCatching {
                    repository.saveOrUpdateWord(
                        word = cleanWord,
                        lookup = result,
                        contextSentence = sentenceText,
                        storyTitle = story?.title,
                        storyId = story?.id,
                        chapterId = chapter?.id,
                        chapterName = chapter?.name,
                    )
                }
            }

            val currentSel = _readerState.value.selectedWord
            if (currentSel?.word == cleanWord && currentSel.sentenceIndex == sentenceIndex) {
                _readerState.value = _readerState.value.copy(
                    selectedWord = currentSel.copy(isLoading = false, lookupResult = result),
                )
            }
        }
    }

    fun dismissWordSelection() {
        _readerState.value = _readerState.value.copy(selectedWord = null)
    }

    /**
     * Long press on a line: the Arabic of the whole line, not of one word. The word sheet is
     * closed first so the two can never sit on top of each other.
     */
    fun onLineLongPressed(sentenceIndex: Int, sentenceText: String) {
        val text = sentenceText.trim()
        if (text.isEmpty()) return
        _readerState.value = _readerState.value.copy(
            selectedWord = null,
            lineTranslation = LineTranslationState(sentenceIndex = sentenceIndex, sourceText = text),
        )
        viewModelScope.launch {
            val result = repository.translateLine(text)

            // A translated line joins the dictionary too, so the phrase can be read again with
            // no connection and shows up next to the single words.
            if (!result.arabicText.isNullOrBlank()) {
                val story = _readerState.value.story
                val chapter = _readerState.value.chapter
                runCatching {
                    repository.saveTranslatedLine(
                        sourceText = text,
                        arabicText = result.arabicText,
                        storyTitle = story?.title,
                        storyId = story?.id,
                        chapterId = chapter?.id,
                        chapterName = chapter?.name,
                    )
                }
            }

            val current = _readerState.value.lineTranslation
            // The reader may have long-pressed another line while this one was in flight.
            if (current?.sourceText != text) return@launch
            _readerState.value = _readerState.value.copy(
                lineTranslation = current.copy(
                    isLoading = false,
                    arabicText = result.arabicText,
                    fromCache = result.fromCache,
                    needsNetwork = result.needsNetwork,
                    failed = result.arabicText.isNullOrBlank() && !result.needsNetwork,
                ),
            )
        }
    }

    fun dismissLineTranslation() {
        _readerState.value = _readerState.value.copy(lineTranslation = null)
    }

    fun pronounceText(text: String) {
        ttsSpeaker.speakWord(text)
    }

    fun toggleSaveSelectedWord() {
        val sel = _readerState.value.selectedWord ?: return
        val currentlySaved = savedWords.value.any { it.word.equals(sel.word, ignoreCase = true) }
        viewModelScope.launch {
            if (currentlySaved) {
                repository.removeSavedWord(sel.word)
                _toastEvents.tryEmit("Removed '${sel.word}' from your dictionary")
            } else {
                val story = _readerState.value.story
                val chapter = _readerState.value.chapter
                repository.saveOrUpdateWord(
                    word = sel.word,
                    lookup = sel.lookupResult,
                    contextSentence = sel.contextSentence,
                    storyTitle = story?.title,
                    storyId = story?.id,
                    chapterId = chapter?.id,
                    chapterName = chapter?.name,
                )
                _toastEvents.tryEmit("Saved '${sel.word}'")
            }
        }
    }

    fun deleteSavedLine(sourceText: String) {
        viewModelScope.launch {
            repository.removeSavedLine(sourceText)
            _toastEvents.tryEmit("Removed that line from your dictionary")
        }
    }

    // ---- Daily review ----

    fun startDailyReview() {
        val cards = DailyReview.session(savedWords.value, System.currentTimeMillis())
        if (cards.isEmpty()) {
            _toastEvents.tryEmit("Nothing due right now")
            return
        }
        _reviewState.value = ReviewUiState(active = true, cards = cards)
    }

    fun revealReviewCard() {
        val state = _reviewState.value
        if (!state.active || state.finished) return
        _reviewState.value = state.copy(revealed = true)
    }

    fun answerReviewCard(remembered: Boolean) {
        val state = _reviewState.value
        if (!state.active || state.finished) return
        val card = state.cards.getOrNull(state.index) ?: return
        viewModelScope.launch { repository.markWordReviewed(card.word, remembered) }
        val nextIndex = state.index + 1
        val finished = nextIndex >= state.cards.size
        _reviewState.value = state.copy(
            index = if (finished) state.cards.size - 1 else nextIndex,
            revealed = false,
            remembered = state.remembered + if (remembered) 1 else 0,
            finished = finished,
        )
    }

    fun closeDailyReview() {
        _reviewState.value = ReviewUiState()
    }
    fun deleteSavedWord(word: String) {
        viewModelScope.launch {
            repository.removeSavedWord(word)
            _toastEvents.tryEmit("Deleted '$word'")
        }
    }

    fun updateWordMastery(word: String, level: Int) {
        viewModelScope.launch {
            repository.updateWordMastery(word, level)
        }
    }

    // ---- Preferences ----

    fun changeFontSize(deltaSp: Int) {
        viewModelScope.launch {
            val next = (settings.value.fontSizeSp + deltaSp).coerceIn(16, 36)
            repository.preferences.setFontSize(next)
        }
    }

    fun setThemeMode(mode: ReaderThemeMode) {
        viewModelScope.launch {
            repository.preferences.setThemeMode(mode)
        }
    }

    fun setUseSerifFont(useSerif: Boolean) {
        viewModelScope.launch {
            repository.preferences.setUseSerif(useSerif)
        }
    }

    // ---- Export / Backup ----

    fun exportWordsTxt() {
        viewModelScope.launch {
            if (savedWords.value.isEmpty()) {
                _toastEvents.tryEmit("No saved words to export yet")
                return@launch
            }
            val txt = repository.exportSavedWordsTxt()
            _shareEvents.tryEmit(
                ShareExportPayload(
                    fileName = "jy-words.txt",
                    mimeType = "text/plain",
                    content = "\uFEFF$txt",
                ),
            )
        }
    }
    fun exportLibraryBackup() {
        viewModelScope.launch {
            val json = repository.exportAllBackupJson()
            _shareEvents.tryEmit(
                ShareExportPayload(
                    fileName = "jy-story-backup.json",
                    mimeType = "application/json",
                    content = json,
                ),
            )
        }
    }

    fun importLibraryBackup(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                } ?: throw IllegalStateException("Could not read backup file")
                repository.importBackupJson(raw).getOrThrow()
            }.onSuccess { count ->
                _toastEvents.tryEmit("Restored $count items from backup")
            }.onFailure { err ->
                _toastEvents.tryEmit(err.message ?: "Invalid backup file")
            }
        }
    }

    override fun onCleared() {
        sleepTimerJob?.cancel()
        shadowingJob?.cancel()
        autoAlignJob?.cancel()
        super.onCleared()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as JyStoryApplication
                JyStoryViewModel(
                    app = app,
                    repository = app.container.repository,
                    audioController = app.container.audioController,
                    ttsSpeaker = app.container.ttsSpeaker,
                )
            }
        }
    }
}
