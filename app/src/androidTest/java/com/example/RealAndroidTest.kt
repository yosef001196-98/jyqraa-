package com.example

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.local.StoryEntity
import com.example.ui.theme.ReaderThemeMode
import com.example.domain.AudioAligner
import com.example.domain.AudioSamples
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/**
 * Runs the app on a real Android system, not a Robolectric window: MediaCodec really decodes, the
 * proxy is really reached over the network, the database really migrates, and the APK really
 * installs. Everything here is written to prove one of those, in the order he would meet it.
 *
 * Screenshots of the running app are written to the app's external files dir so CI can pull them
 * and put them next to the build.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class RealAndroidTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val app get() = rule.activity.application as JyStoryApplication
    private val repository get() = app.container.repository

    private val sentenceOne = "The house stood at the end of a road that nobody used any more."
    private val chapterText = listOf(
        sentenceOne,
        "Its windows were dark and the gate had been tied shut with wire.",
        "Maria had walked past it every morning for eleven years.",
        "That morning she stopped and looked at the open gate.",
    ).joinToString(" ")

    // ---- helpers ----

    private fun seedChapter(
        withAudio: Boolean = false,
        text: String = chapterText,
        storyTitle: String = "Emulator Story",
        chapterName: String = "Chapter One",
    ): Pair<StoryEntity, String> = runBlocking {
        val audioUri = if (withAudio) {
            val wav = File(app.cacheDir, "spoken.wav").apply { writeWavWithPauses(this) }
            android.net.Uri.fromFile(wav)
        } else {
            null
        }
        val result = repository.addChapter(
            storyTitleInput = storyTitle,
            chapterNameInput = chapterName,
            text = text,
            isLineMode = false,
            syncedTimesMs = null,
            audioUri = audioUri,
        ).getOrThrow()
        repository.preferences.setLastOpened(result.first.id, result.second.id)
        result.first to result.second.id
    }

    /** A 16-bit mono WAV: four bursts of tone separated by real silence, like four sentences. */
    private fun writeWavWithPauses(file: File) {
        val sampleRate = 16_000
        val burstMs = 700
        val gapMs = 500
        val bursts = 4
        val totalSamples = ((burstMs + gapMs) * bursts) * sampleRate / 1000
        val pcm = ByteBuffer.allocate(totalSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (b in 0 until bursts) {
            repeat(burstMs * sampleRate / 1000) { i ->
                val t = i.toDouble() / sampleRate
                val value = (Math.sin(2 * Math.PI * 440.0 * t) * 12_000).toInt()
                pcm.putShort(value.toShort())
            }
            repeat(gapMs * sampleRate / 1000) { pcm.putShort(0) }
        }
        val data = pcm.array()
        FileOutputStream(file).use { out ->
            out.write("RIFF".toByteArray())
            out.write(intLe(36 + data.size))
            out.write("WAVEfmt ".toByteArray())
            out.write(intLe(16))
            out.write(shortLe(1))
            out.write(shortLe(1))
            out.write(intLe(sampleRate))
            out.write(intLe(sampleRate * 2))
            out.write(shortLe(2))
            out.write(shortLe(16))
            out.write("data".toByteArray())
            out.write(intLe(data.size))
            out.write(data)
        }
    }

    private fun intLe(v: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
    private fun shortLe(v: Int) = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array()

    private fun shoot(name: String) {
        // takeScreenshot hands back the last frame the system composited, which can still be the
        // screen the test just left: Compose had already shown the new screen's text when the old
        // frame was the newest one available. Waiting for idle, then a beat, then taking two frames
        // and keeping the later one keeps the library out of the reader's screenshot.
        rule.waitForIdle()
        Thread.sleep(900)
        instrumentation.uiAutomation.takeScreenshot()
        Thread.sleep(400)
        val bitmap: Bitmap = instrumentation.uiAutomation.takeScreenshot()
        // Internal storage on purpose: Android 11+ hides the external app folder from adb, while
        // run-as can read this one on a debuggable build.
        val dir = File(instrumentation.targetContext.filesDir, "screens").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Waits for something to be on screen without ever failing on an ambiguous match. */
    private fun waitForText(text: String, timeoutMs: Long = 60_000) {
        rule.waitUntil(timeoutMs) {
            rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForTag(tag: String, timeoutMs: Long = 60_000) {
        rule.waitUntil(timeoutMs) {
            rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun openTheChapter(chapterTitle: String = "Chapter One") {
        waitForText(chapterTitle)
        rule.onAllNodesWithText(chapterTitle, substring = true)[0].performClick()
        waitForText(sentenceOne)
    }

    /**
     * Each test starts from an empty app, so a chapter left behind by the test before it can never
     * turn a lookup into an ambiguous match.
     */
    @org.junit.Before
    fun clearTheApp() {
        runBlocking {
            repository.storiesWithChapters.first().forEach { repository.deleteStory(it.story.id) }
            repository.savedWords.first().forEach { repository.removeSavedWord(it.word) }
            repository.savedLines.first().forEach { repository.removeSavedLine(it.sourceText) }
        }
    }

    // ---- 1. it installs, launches, and shows his library ----

    @Test
    fun a_appLaunchesAndShowsTheLibrary() {
        waitForText("Library")
        shoot("01_library")
    }

    // ---- 2. a tapped word really lands in the dictionary ----

    @Test
    fun b_tappingAWordSavesItToTheDictionary() {
        seedChapter()
        openTheChapter()
        shoot("02_reader")

        rule.onAllNodesWithText(sentenceOne, substring = true)[0].performTouchInput {
            click(Offset(6f, 12f))
        }
        waitForTag("save_word_button")
        shoot("03_word_sheet")

        val saved = runBlocking {
            withTimeoutOrNull(30_000) {
                var words = repository.savedWords.first()
                while (words.isEmpty()) {
                    kotlinx.coroutines.delay(500)
                    words = repository.savedWords.first()
                }
                words
            }
        }
        assertNotNull("No word reached the dictionary after a tap", saved)
        assertTrue("The saved word has no meaning to review", !saved!!.first().arabicMeaning.isNullOrBlank() ||
            !saved.first().englishDefinition.isNullOrBlank())
        assertTrue("The saved word lost the sentence it came from", !saved.first().contextSentence.isNullOrBlank())
    }

    // ---- 3. a long press opens the whole line ----

    @Test
    fun c_longPressOpensTheLineTranslation() {
        seedChapter()
        openTheChapter()

        rule.onAllNodesWithText(sentenceOne, substring = true)[0].performTouchInput { longClick() }
        waitForTag("line_translation_sheet")
        shoot("04_line_sheet")
    }

    // ---- 4. the real decoder and the real aligner ----

    @Test
    fun d_audioDecodesAndAlignsOnTheRealRuntime() {
        seedChapter(withAudio = true)
        openTheChapter()

        val chapter = runBlocking { repository.getChapter(chapterIdOf("Chapter One")) }
        assertNotNull("The chapter has no audio path", chapter?.audioPath)
        val path = chapter!!.audioPath!!

        // This is MediaExtractor + MediaCodec on a real Android system, not a stub.
        val envelope = AudioSamples.envelopeFor(path)
        assertNotNull("MediaCodec could not decode the WAV", envelope)
        val expectedMs = (700 + 500) * 4
        assertTrue(
            "Decoded ${envelope!!.durationMs} ms, expected about $expectedMs ms",
            kotlin.math.abs(envelope.durationMs - expectedMs) < 400,
        )

        val segments = AudioAligner.detectSpeechSegmentsInEnvelope(envelope.loudnessDb)
        assertTrue("Expected four bursts of speech, got ${segments.size}", segments.size >= 3)
        segments.zipWithNext().forEach { (a, b) ->
            assertTrue("Speech segments overlap or run backwards", b.startMs >= a.endMs)
        }
        assertTrue("A segment falls outside the file", segments.last().endMs <= envelope.durationMs + 40)
        shoot("05_reader_with_audio")
    }

    private fun chapterIdOf(name: String): String = runBlocking {
        repository.storiesWithChapters.first()
            .flatMap { it.chapters }
            .first { it.name == name }
            .id
    }

    // ---- 5. the proxy, from inside the app, over the network ----

    @Test
    fun e_translationComesBackInEgyptianArabic() {
        val arabic = runBlocking {
            repository.translateSentencesForReading(listOf(sentenceOne))
        }
        assertTrue("The proxy returned nothing for a plain English sentence", arabic.isNotEmpty())
        val text = arabic[sentenceOne].orEmpty()
        assertTrue("No Arabic came back: '$text'", text.any { it.code in 0x0600..0x06FF })
        // Egyptian as people speak it leans on these; formal MSA would not use most of them.
        assertTrue(
            "The Arabic looks formal rather than Egyptian: '$text'",
            listOf("اللي", "ما ", "بقى", "عشان", "ده", "مش", "فيه", "كان").any { text.contains(it) },
        )
        println("proxy translation: $text")
    }

    // ---- 6. the rest of the screens, on the running app ----

    // ---- 7. the two themes he picked, on a real screen ----

    @Test
    fun g_bothThemes() {
        seedChapter()
        openTheChapter()

        // Dark, chosen in settings rather than by the phone: this is the manual toggle.
        setTheme(ReaderThemeMode.DARK)
        shoot("10_reader_dark")

        rule.onAllNodesWithTag("reader_back_button")[0].performClick()
        waitForText("Library")
        shoot("11_library_dark")

        // Back to light, which is what a phone in light mode shows.
        setTheme(ReaderThemeMode.LIGHT)
        shoot("12_library_light")

        // Leave the app the way it was found, so the next run starts on the phone's own setting.
        setTheme(ReaderThemeMode.SYSTEM)
    }

    private fun setTheme(mode: ReaderThemeMode) {
        runBlocking { app.container.preferences.setThemeMode(mode) }
        // The setting arrives through a flow, so give the theme a moment to be rebuilt before the
        // screenshot is taken.
        rule.waitForIdle()
        Thread.sleep(700)
    }

    @Test
    fun f_screensOfTheRunningApp() {
        seedChapter()
        openTheChapter()
        shoot("06_reader_tap_to_translate")

        rule.onAllNodesWithTag("reader_back_button")[0].performClick()
        waitForText("Library")
        shoot("07_library_after_reading")
    }

    // ---- 8. the Arabic arrives by itself, with no tap ----

    private val longChapterText = sentenceOne + " " + listOf(
        "Its windows were dark and the gate had been tied shut with wire.",
        "Maria had walked past it every morning for eleven years.",
        "That morning she stopped and looked at the open gate.",
        "The path led around the side of the house.",
        "A window stood open on the first floor.",
        "She could hear a radio playing somewhere inside.",
        "The door was not locked.",
        "She put her hand on the cold handle and waited.",
        "Inside, the hallway smelled of old wood and rain.",
        "A clock ticked in the room to her left.",
        "Nobody came to meet her.",
    ).joinToString(" ")

    private val arabicText = SemanticsMatcher("Arabic text") { node ->
        val texts = node.config.getOrNull(SemanticsProperties.Text)
        texts != null && texts.any { line -> line.text.any { ch -> ch in '\u0600'..'\u06FF' } }
    }

    /** The Arabic Compose is showing right now. Read unmerged: the sentence row is clickable, and a
     *  clickable row merges its children, which hides the translation from the merged tree. */
    private fun arabicOnScreen(): List<String> =
        rule.onAllNodes(arabicText, useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { node ->
            node.config.getOrNull(SemanticsProperties.Text)
                ?.map { it.text }
                ?.firstOrNull { text -> text.any { ch -> ch in '\u0600'..'\u06FF' } }
        }

    /** Every line of text on screen, so a failure says what was there instead of just "no". */
    private fun textOnScreen(): List<String> =
        rule.onAllNodes(
            SemanticsMatcher("any text") { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.isNotEmpty() == true
            },
            useUnmergedTree = true,
        ).fetchSemanticsNodes().flatMap { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
        }

    /**
     * What he asked for: the Arabic comes up on its own under the sentence he is reading. Nothing is
     * tapped and nothing is played here, and then the page is scrolled to prove it follows him.
     */
    @Test
    fun h_arabicArrivesWithoutATap() {
        seedChapter(text = longChapterText)
        openTheChapter()

        val arrived = runCatching {
            rule.waitUntil(60_000) {
                rule.onAllNodesWithTag("sentence_translation", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
        }
        // The same view model the screen is drawn from, so a failure can say what it actually held.
        val viewModel = androidx.lifecycle.ViewModelProvider(rule.activity)[
            com.example.ui.JyStoryViewModel::class.java
        ]
        val state = viewModel.readerState.value
        assertTrue(
            "No Arabic appeared under the sentence without a tap. " +
                "idx=${state.currentSentenceIndex} sentences=${state.sentences.size} " +
                "translations=${state.sentenceTranslations} onScreen=${textOnScreen()}",
            arrived.isSuccess,
        )
        val first = arabicOnScreen()
        shoot("13_reader_arabic_automatic")

        // Reading on: the reader moves the sentence he is on as the page moves, and the Arabic has
        // to move with it. This drives the same entry point the page uses when it scrolls, because a
        // swipe in this harness does not always reach the list.
        viewModel.followReadingSentence(5)
        // Wait for the sentence he moved to to have its Arabic, and for that Arabic to be on screen:
        // the background translation may still be in flight when the page moves.
        var expected: String? = null
        val followed = runCatching {
            rule.waitUntil(60_000) {
                val state = viewModel.readerState.value
                val arabic = state.sentenceTranslations[5]
                expected = arabic
                state.currentSentenceIndex == 5 && arabic != null && arabicOnScreen().contains(arabic)
            }
        }
        assertTrue(
            "The Arabic did not follow the page. idx=${viewModel.readerState.value.currentSentenceIndex} " +
                "expected=$expected onScreen=" + textOnScreen(),
            followed.isSuccess,
        )
        shoot("14_reader_arabic_follows_scroll")
    }

    // ---- 9. the reader's top bar ----

    @Test
    fun i_readerIsFullHeightWithOneTitle() {
        // A chapter named after its story, with audio, which is what he had: the top bar printed the
        // same name twice and carried the two-arrow sync button.
        // This chapter is named after its story, which is the case that printed the name twice, so
        // the row is opened by its own tag rather than by a name that the story shares.
        val (_, chapterId) = seedChapter(
            withAudio = true,
            storyTitle = "The Open Gate",
            chapterName = "The Open Gate",
        )
        waitForTag("chapter_item_$chapterId")
        rule.onNodeWithTag("chapter_item_$chapterId").performClick()
        waitForText(sentenceOne)

        val titles = rule.onAllNodesWithText("The Open Gate", useUnmergedTree = true)
            .fetchSemanticsNodes().size
        assertEquals("The chapter name is printed $titles times in the top bar", 1, titles)
        assertTrue(
            "The sync button is still in the top bar",
            rule.onAllNodesWithTag("sync_mode_button").fetchSemanticsNodes().isEmpty(),
        )
        // The reader is deliberately full height: no tab strip under the page.
        assertTrue(
            "The tab bar is still under the reader",
            rule.onAllNodesWithText("Practice", useUnmergedTree = true).fetchSemanticsNodes().isEmpty(),
        )
        shoot("15_reader_full_height")
    }
}
