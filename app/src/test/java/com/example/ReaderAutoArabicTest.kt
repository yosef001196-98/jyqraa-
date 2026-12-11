package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.JyStoryDatabase
import com.example.data.local.ReaderPreferences
import com.example.data.remote.DictionaryNetworkModule
import com.example.data.remote.EgyptianTranslationProxy
import com.example.data.repository.StoryRepository
import com.example.player.AudioController
import com.example.player.TtsSpeaker
import com.example.ui.JyStoryViewModel
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import android.os.Looper
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The whole path he cares about, without a phone: open a chapter, and the Arabic has to reach the
 * state the reader draws from, with no tap. The proxy is faked so the test is about the app's own
 * wiring rather than about Google's servers.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReaderAutoArabicTest {

    private val chapterText = "The house stood at the end of a road that nobody used any more. " +
        "Its windows were dark and the gate had been tied shut with wire. " +
        "Maria had walked past it every morning for eleven years."

    private fun fakeProxy(): EgyptianTranslationProxy {
        val client = OkHttpClient.Builder()
            .connectTimeout(1, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(
                        """{"ok":true,"lines":["البيت واقف في آخر شارع.","الشبابيك كانت ضلمة.","ماريا كانت بتمشي قدامه."]}"""
                            .toResponseBody("application/json; charset=utf-8".toMediaType()),
                    )
                    .build()
            }
            .build()
        return EgyptianTranslationProxy(http = client, endpoint = "http://fake.local/exec")
    }

    @Test
    fun theArabicReachesTheReaderStateWithoutATap() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<JyStoryApplication>()
        val db = Room.inMemoryDatabaseBuilder(app, JyStoryDatabase::class.java).build()
        val repository = StoryRepository(
            context = app,
            storyDao = db.storyDao(),
            chapterDao = db.chapterDao(),
            wordDao = db.wordDao(),
            dictionaryApi = DictionaryNetworkModule.dictionaryApi,
            translateApi = DictionaryNetworkModule.translateApi,
            sentenceProxy = if (System.getenv("REAL_PROXY") != null) EgyptianTranslationProxy() else fakeProxy(),
            preferences = ReaderPreferences(app),
        )
        val viewModel = JyStoryViewModel(
            app = app,
            repository = repository,
            audioController = AudioController(app),
            ttsSpeaker = TtsSpeaker(app),
        )

        val (story, chapter) = repository.addChapter(
            storyTitleInput = "Story",
            chapterNameInput = "Chapter One",
            text = chapterText,
            isLineMode = false,
            syncedTimesMs = null,
            audioUri = null,
        ).getOrThrow()
        viewModel.openChapter(story, chapter)

        val opened = withTimeoutOrNull(20_000) {
            while (viewModel.readerState.value.sentences.isEmpty()) {
                // Robolectric's main looper is paused, and the view model does its work on the main
                // dispatcher, so the looper has to be pumped by hand for anything to happen.
                shadowOf(Looper.getMainLooper()).idle()
                delay(50)
            }
            true
        }
        assertTrue("The chapter never opened in the reader", opened == true)
        val state0 = viewModel.readerState.value
        println("DIAG opened: idx=${state0.currentSentenceIndex} sentences=${state0.sentences.size} " +
            "chapter=${state0.chapter?.id} translations=${state0.sentenceTranslations.size}")
        val direct = repository.translateSentencesForReading(listOf(state0.sentences.first().text))
        println("DIAG direct -> $direct")

        val arrived = withTimeoutOrNull(20_000) {
            while (viewModel.readerState.value.sentenceTranslations.isEmpty()) {
                shadowOf(Looper.getMainLooper()).idle()
                delay(20)
            }
            true
        }
        println("DIAG final translations=${viewModel.readerState.value.sentenceTranslations}")
        assertTrue(
            "No Arabic reached the reader state. index=" +
                "${viewModel.readerState.value.currentSentenceIndex} " +
                "sentences=${viewModel.readerState.value.sentences.size}",
            arrived == true,
        )
    }
}
