package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.local.ChapterEntity
import com.example.data.local.SavedLineEntity
import com.example.data.local.SavedWordEntity
import com.example.data.local.StoryWithChapters
import com.example.data.local.ReaderSettings
import com.example.data.local.StoryEntity
import com.example.domain.ParsedSentence
import com.example.player.PlayerPlaybackState
import com.example.ui.LineTranslationState
import com.example.ui.ReaderUiState
import com.example.ui.ReviewUiState
import com.example.ui.components.LineTranslationBody
import com.example.ui.SyncModeState
import com.example.ui.screens.LearnScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ReaderScreen
import com.example.ui.screens.WordsScreen
import com.example.ui.theme.JyStoryTheme
import com.example.ui.theme.ReaderThemeMode
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the reader to PNG files that CI uploads, so layout problems can be looked at instead of
 * guessed at. Any failure is written to a text file next to the images.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val paragraph = listOf(
        "The house stood at the end of a road that nobody used any more.",
        "Its windows were dark, and the gate had been tied shut with wire for as long as anyone could remember.",
        "Maria had walked past it every morning for eleven years without once stopping.",
        "That morning she stopped, because the gate was open and a light was on in the upstairs room.",
        "She stood there long enough for the rain to soak through her coat and reach her shoulders.",
        "Then she pushed the gate, which swung back without a sound, and stepped onto the path.",
        "The gravel had been raked that morning; she could see the lines where the rake had been drawn.",
        "Somebody had been living here, then, and somebody had wanted the place to look kept.",
        "She thought about turning back, and about all the reasons she had for not turning back.",
        "Neither list was short, and neither of them settled anything.",
        "At the door she raised her hand, and before she could knock it opened by itself.",
    )

    private val sentences = paragraph.mapIndexed { i, s -> ParsedSentence(index = i, text = s, isNewParagraph = i % 4 == 0) }

    private fun chapter() = ChapterEntity(
        id = "chapter-1",
        storyId = "story-1",
        name = "Chapter One - The Open Gate",
        text = paragraph.joinToString(" "),
        audioPath = "/tmp/does-not-exist.mp3",
        durationMs = 610_000L,
    )

    private fun story() = StoryEntity(id = "story-1", title = "The Open Gate")

    private fun state(
        currentIndex: Int = 3,
        autoFollow: Boolean = true,
        syncMode: SyncModeState? = null,
        chapter: ChapterEntity? = chapter(),
    ) = ReaderUiState(
        story = if (chapter == null) null else story(),
        chapter = chapter,
        sentences = sentences,
        timingsMs = sentences.indices.map { it * 55_000L },
        currentSentenceIndex = currentIndex,
        autoFollowAudio = autoFollow,
        syncMode = syncMode,
    )

    private fun player(hasMedia: Boolean = true, playing: Boolean = true) = PlayerPlaybackState(
        isConnected = hasMedia,
        hasMedia = hasMedia,
        isPlaying = playing,
        currentPositionMs = 3 * 55_000L + 4_000L,
        durationMs = 610_000L,
        playbackSpeed = 1.0f,
        currentLoadedPath = "/tmp/does-not-exist.mp3",
    )

    private fun dir() = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }

    private fun shoot(
        name: String,
        mode: ReaderThemeMode = ReaderThemeMode.LIGHT,
        content: @Composable () -> Unit,
    ) {
        try {
            rule.mainClock.autoAdvance = false
            // Wrapped the way the app wraps its screens: a Surface that carries the page colour and
            // the ink colour, so a screen that inherits its text colour reads as it does on the phone.
            rule.setContent {
                JyStoryTheme(themeMode = mode) {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        content()
                    }
                }
            }
            rule.mainClock.advanceTimeBy(1200)
            // captureToImage() waits for a window redraw that never arrives in a headless
            // Robolectric window, so draw the real decor view into a bitmap instead.
            val view: View = rule.activity.window.decorView
            if (view.width == 0 || view.height == 0) {
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY),
                )
                view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            }
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            File(dir(), "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            File(dir(), "${name}_info.txt").writeText("bitmap ${bmp.width}x${bmp.height}\n")
        } catch (e: Throwable) {
            File(dir(), "${name}_error.txt").writeText(e.stackTraceToString())
        }
    }

    @Composable
    private fun reader(
        state: ReaderUiState,
        player: PlayerPlaybackState,
        fontSizeSp: Int = 22,
    ) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            ReaderScreen(
                readerState = state,
                playerState = player,
                settings = ReaderSettings(fontSizeSp = fontSizeSp, themeMode = ReaderThemeMode.LIGHT),
                savedWords = emptyList(),
                onBackToLibrary = {},
                onSelectSentence = {},
                onFollowReadingSentence = {},
                onWordTapped = { _, _, _, _, _ -> },
                onLongPressLine = { _, _ -> },
                onDismissLineTranslation = {},
                onDismissWord = {},
                onPronounceWord = {},
                onToggleSaveSelectedWord = {},
                onTogglePlayPause = {},
                onSeekTo = {},
                onSeekBySeconds = {},
                onStepSentence = {},
                onToggleLoopSentence = {},
                onSetAutoFollow = {},
                onSelectSpeed = {},
                onSelectShadowingPause = {},
                onSelectSleepTimer = {},
                onStartSync = {},
                onMarkSyncSentence = {},
                onUndoSync = {},
                onFinishSync = {},
                onChangeFontSize = {},
                onSetThemeMode = {},
                onSetUseSerif = {},
            )
        }
    }

    @Test
    fun readerDefault() {
        shoot("reader_default") { reader(state(), player()) }
    }

    @Test
    fun readerFollowPaused() {
        // The Follow audio control must sit in the player bar, never over the text.
        shoot("reader_follow_paused") { reader(state(autoFollow = false), player()) }
    }

    // The highlighted sentence must hug the text at every size he can pick. Compose only allows
    // one setContent per test, so each size gets its own test.
    @Test
    fun readerFont14() {
        shoot("reader_font_14sp") { reader(state(), player(), fontSizeSp = 14) }
    }

    @Test
    fun readerFont18() {
        shoot("reader_font_18sp") { reader(state(), player(), fontSizeSp = 18) }
    }

    @Test
    fun readerFont26() {
        shoot("reader_font_26sp") { reader(state(), player(), fontSizeSp = 26) }
    }

    @Test
    fun readerFont32() {
        shoot("reader_font_32sp") { reader(state(), player(), fontSizeSp = 32) }
    }

    @Test
    fun readerAutoArabic() {
        // The Arabic of the sentence he is on, translated without being asked.
        val current = sentences[3].text
        shoot("reader_auto_arabic") {
            reader(
                state().copy(
                    sentenceTranslations = mapOf(
                        current to "في الصبح ده وقفت عشان الباب كان مفتوح والنور شغال في أوضة فوق.",
                    ),
                ),
                player(),
            )
        }
    }

    @Test
    fun readerAligning() {
        // The alignment indicator must be visible but not push the text around.
        shoot("reader_aligning") {
            reader(state().copy(aligningProgress = 40), player())
        }
    }

    @Test
    fun readerSyncMode() {
        shoot("reader_sync_mode") {
            reader(
                state(syncMode = SyncModeState(targetSentenceIndex = 4, markedTimesMs = mapOf(0 to 0L, 2 to 96_000L))),
                player(playing = false),
            )
        }
    }

    @Test
    fun readerNoChapter() {
        shoot("reader_empty") { reader(state(chapter = null), player(hasMedia = false, playing = false)) }
    }

    // ---- library and words ----

    private fun libraryStories(): List<StoryWithChapters> = listOf(
        StoryWithChapters(
            story = StoryEntity(id = "s1", title = "The Open Gate", colorIndex = 0, isExpanded = true),
            chapters = listOf(
                chapter().copy(id = "c1", name = "Chapter One - The Open Gate", orderIndex = 0, syncedTimesJson = "{\"0\":0}"),
                chapter().copy(id = "c2", name = "Chapter Two - What the Rain Left", orderIndex = 1, audioPath = null),
            ),
        ),
        StoryWithChapters(
            story = StoryEntity(id = "s2", title = "A Short History of Salt", colorIndex = 1, isExpanded = false),
            chapters = listOf(
                chapter().copy(id = "c3", name = "Preface", orderIndex = 0, audioPath = null),
            ),
        ),
    )

    private fun savedWords(): List<SavedWordEntity> = listOf(
        SavedWordEntity(
            word = "gravel", arabicMeaning = "حَصى", englishDefinition = "small stones",
            partOfSpeech = "noun", contextSentence = "The gravel had been raked that morning.",
            masteryLevel = 0, savedAt = 0L,
        ),
        SavedWordEntity(
            word = "soak", arabicMeaning = "يَتَشَرَّب", englishDefinition = "to make or become wet",
            partOfSpeech = "verb", contextSentence = "long enough for the rain to soak through her coat",
            masteryLevel = 2, savedAt = 0L,
        ),
    )

    @Test
    fun library() {
        shoot("library") {
            LibraryScreen(
                stories = libraryStories(),
                activeChapterId = "c1",
                savedWordsCount = 2,
                listeningMinutes = 143,
                themeMode = ReaderThemeMode.LIGHT,
                onToggleTheme = {},
                onToggleStoryExpanded = { _, _ -> },
                onOpenChapter = { _, _ -> },
                onAddChapterClick = {},
                onEditChapterClick = {},
                onDeleteChapter = {},
                onRenameStoryClick = {},
                onDeleteStory = {},
                onExportBackup = {},
                onImportBackupUri = {},
            )
        }
    }

    @Test
    fun words() {
        shoot("words") {
            WordsScreen(
                words = savedWords(),
                onPronounce = {},
                onToggleMastered = {},
                onDeleteWord = {},
                onExportWords = {},
            )
        }
    }

    @Test
    fun libraryEmpty() {
        shoot("library_empty") {
            LibraryScreen(
                stories = emptyList(),
                activeChapterId = null,
                savedWordsCount = 0,
                listeningMinutes = 0,
                themeMode = ReaderThemeMode.LIGHT,
                onToggleTheme = {},
                onToggleStoryExpanded = { _, _ -> },
                onOpenChapter = { _, _ -> },
                onAddChapterClick = {},
                onEditChapterClick = {},
                onDeleteChapter = {},
                onRenameStoryClick = {},
                onDeleteStory = {},
                onExportBackup = {},
                onImportBackupUri = {},
            )
        }
    }

    // The whole-line sheet. Arabic glyphs may not be in Robolectric's font set, so read the layout
    // here and the lettering on a phone; the box the text sits in is the same either way.
    @Test
    fun lineTranslationTranslated() {
        shoot("line_translation_translated") {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                LineTranslationBody(
                    state = LineTranslationState(
                        sentenceIndex = 3,
                        sourceText = "She stood there long enough for the rain to soak through her coat and reach her shoulders.",
                        isLoading = false,
                        arabicText = "وقفت هناك بما يكفي لينفذ المطر من معطفها ويصل إلى كتفيها.",
                        fromCache = true,
                    ),
                )
            }
        }
    }

    @Test
    fun lineTranslationOffline() {
        shoot("line_translation_offline") {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                LineTranslationBody(
                    state = LineTranslationState(
                        sentenceIndex = 3,
                        sourceText = "She stood there long enough for the rain to soak through her coat and reach her shoulders.",
                        isLoading = false,
                        needsNetwork = true,
                    ),
                )
            }
        }
    }

    @Test
    fun lineTranslationLoading() {
        shoot("line_translation_loading") {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                LineTranslationBody(
                    state = LineTranslationState(
                        sentenceIndex = 3,
                        sourceText = "She stood there long enough for the rain to soak through her coat and reach her shoulders.",
                    ),
                )
            }
        }
    }

    // ---- learning mode: the dictionary and the daily review ----

    private fun chapterWords(): List<SavedWordEntity> = listOf(
        SavedWordEntity(
            word = "gravel", arabicMeaning = "حَصى", englishDefinition = "small stones",
            partOfSpeech = "noun", contextSentence = "The gravel had been raked that morning.",
            masteryLevel = 0, savedAt = 0L, chapterId = "c1", chapterName = "Chapter One - The Open Gate",
            storyId = "s1", storyTitle = "The Open Gate", phonetic = "/ˈɡræv.əl/",
        ),
        SavedWordEntity(
            word = "soak", arabicMeaning = "يَتَشَرَّب", englishDefinition = "to make or become wet",
            partOfSpeech = "verb", contextSentence = "long enough for the rain to soak through her coat",
            masteryLevel = 2, savedAt = 0L, chapterId = "c1", chapterName = "Chapter One - The Open Gate",
            storyId = "s1", storyTitle = "The Open Gate",
        ),
        SavedWordEntity(
            word = "rake", arabicMeaning = "يُمَشِّط", englishDefinition = "to gather with a rake",
            contextSentence = "she could see the lines where the rake had been drawn",
            masteryLevel = 0, savedAt = 0L, chapterId = "c1", chapterName = "Chapter One - The Open Gate",
            storyId = "s1", storyTitle = "The Open Gate",
        ),
        SavedWordEntity(
            word = "wire", arabicMeaning = "سِلْك", contextSentence = "the gate had been tied shut with wire",
            masteryLevel = 1, savedAt = 0L, chapterId = "c1", chapterName = "Chapter One - The Open Gate",
            storyId = "s1", storyTitle = "The Open Gate",
        ),
    )

    private fun savedLines(): List<SavedLineEntity> = listOf(
        SavedLineEntity(
            sourceText = "She stood there long enough for the rain to soak through her coat and reach her shoulders.",
            arabicText = "وقفت هناك بما يكفي لينفذ المطر من معطفها ويصل إلى كتفيها.",
            storyTitle = "The Open Gate", storyId = "s1", chapterId = "c1",
            chapterName = "Chapter One - The Open Gate", savedAt = 0L,
        ),
        SavedLineEntity(
            sourceText = "The gravel had been raked that morning; she could see the lines where the rake had been drawn.",
            arabicText = "كان الحصى قد مُشِّط في ذلك الصباح؛ كانت ترى الخطوط التي رسمتها الممشطة.",
            storyTitle = "The Open Gate", storyId = "s1", chapterId = "c1",
            chapterName = "Chapter One - The Open Gate", savedAt = 0L,
        ),
    )

    /** setContent, click through a few test tags, then draw: proves the taps really switch screens. */
    private fun shootAfterTaps(
        name: String,
        tags: List<String>,
        mode: ReaderThemeMode = ReaderThemeMode.LIGHT,
        content: @Composable () -> Unit,
    ) {
        try {
            rule.mainClock.autoAdvance = false
            // Wrapped the way the app wraps its screens: a Surface that carries the page colour and
            // the ink colour, so a screen that inherits its text colour reads as it does on the phone.
            rule.setContent {
                JyStoryTheme(themeMode = mode) {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        content()
                    }
                }
            }
            rule.mainClock.advanceTimeBy(1200)
            tags.forEach { tag ->
                rule.onNodeWithTag(tag).performClick()
                rule.mainClock.advanceTimeBy(600)
            }
            capture(name)
        } catch (e: Throwable) {
            File(dir(), "${name}_error.txt").writeText(e.stackTraceToString())
        }
    }

    private fun capture(name: String) {
        val view: View = rule.activity.window.decorView
        if (view.width == 0 || view.height == 0) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        }
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File(dir(), "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(dir(), "${name}_info.txt").writeText("bitmap ${bmp.width}x${bmp.height}\n")
    }

    private fun learn(
        reviewState: ReviewUiState = ReviewUiState(),
        words: List<SavedWordEntity> = chapterWords(),
        lines: List<SavedLineEntity> = savedLines(),
    ) = @Composable {
        LearnScreen(
            words = words,
            lines = lines,
            reviewState = reviewState,
            onStartReview = {},
            onRevealCard = {},
            onAnswerCard = {},
            onCloseReview = {},
            onPronounce = {},
            onOpenDictionary = {},
        )
    }

    @Test
    fun learnHome() {
        shoot("learn_home") { learn()() }
    }

    @Test
    fun learnReviewCard() {
        shoot("learn_review_card") {
            learn(ReviewUiState(active = true, cards = chapterWords()))()
        }
    }

    @Test
    fun learnReviewRevealed() {
        shoot("learn_review_revealed") {
            learn(ReviewUiState(active = true, cards = chapterWords(), revealed = true))()
        }
    }

    @Test
    fun learnReviewDone() {
        shoot("learn_review_done") {
            learn(
                ReviewUiState(
                    active = true,
                    cards = chapterWords(),
                    index = 3,
                    remembered = 3,
                    finished = true,
                ),
            )()
        }
    }

    @Test
    fun wordsLinesTab() {
        shootAfterTaps("words_lines", listOf("dictionary_lines_tab")) {
            WordsScreen(
                words = chapterWords(),
                lines = savedLines(),
                onPronounce = {},
                onToggleMastered = {},
                onDeleteWord = {},
                onExportWords = {},
                onDeleteLine = {},
            )
        }
    }

    // ---- the same screens in the dark theme he picked ----

    @Test
    fun darkReader() {
        shoot("dark_reader", ReaderThemeMode.DARK) { reader(state(), player()) }
    }

    @Test
    fun darkReaderArabic() {
        val current = sentences[3].text
        shoot("dark_reader_arabic", ReaderThemeMode.DARK) {
            reader(
                state().copy(
                    sentenceTranslations = mapOf(
                        current to "في الصبح ده وقفت عشان الباب كان مفتوح والنور شغال في أوضة فوق.",
                    ),
                ),
                player(),
            )
        }
    }

    @Test
    fun darkLibrary() {
        shoot("dark_library", ReaderThemeMode.DARK) {
            LibraryScreen(
                stories = libraryStories(),
                activeChapterId = "c1",
                savedWordsCount = 2,
                listeningMinutes = 143,
                themeMode = ReaderThemeMode.DARK,
                onToggleTheme = {},
                onToggleStoryExpanded = { _, _ -> },
                onOpenChapter = { _, _ -> },
                onAddChapterClick = {},
                onEditChapterClick = {},
                onDeleteChapter = {},
                onRenameStoryClick = {},
                onDeleteStory = {},
                onExportBackup = {},
                onImportBackupUri = {},
            )
        }
    }

    @Test
    fun darkLearnHome() {
        shoot("dark_learn_home", ReaderThemeMode.DARK) { learn()() }
    }

    @Test
    fun darkLineSheet() {
        shoot("dark_line_sheet", ReaderThemeMode.DARK) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                LineTranslationBody(
                    state = LineTranslationState(
                        sentenceIndex = 3,
                        sourceText = "She stood there long enough for the rain to soak through her coat and reach her shoulders.",
                        isLoading = false,
                        arabicText = "وقفت هناك بما يكفي لينفذ المطر من معطفها ويصل إلى كتفيها.",
                        fromCache = true,
                    ),
                )
            }
        }
    }
}
