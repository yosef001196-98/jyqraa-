package com.example

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.local.SavedWordEntity
import com.example.data.local.StoryEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The upgrade, checked on a real Android system.
 *
 * CI installs the previous APK first, lets it create its database, writes a story, a chapter with
 * a listening position, a saved word and a translated line into that database, then installs this
 * build over it. Everything here has to still be there afterwards: this is the one thing that
 * cannot be undone on his phone, so it is the one thing worth proving before he installs.
 */
@RunWith(AndroidJUnit4::class)
class MigratedDataTest {

    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as JyStoryApplication
    private val repository get() = app.container.repository

    @Test
    fun theOldLibrarySurvivesTheUpgrade() = runBlocking {
        val stories = repository.storiesWithChapters.first()
        val story: StoryEntity? = stories.firstOrNull { it.story.title == "Migrated Story" }?.story
        assertNotNull(
            "The story saved by the previous version is gone after the upgrade. Stories present: " +
                stories.map { it.story.title },
            story,
        )

        val chapter = stories.first { it.story.id == story!!.id }.chapters.firstOrNull { it.name == "Chapter Kept" }
        assertNotNull("The chapter saved by the previous version is gone", chapter)
        assertTrue("The chapter text was lost", chapter!!.text.contains("nobody used any more"))
        assertEquals("The saved listening position was lost", 42_000L, chapter.lastPositionMs)
        assertEquals("The saved scroll position was lost", 3, chapter.scrollIndex)
    }

    @Test
    fun theOldWordsSurviveTheUpgrade() = runBlocking {
        val words = repository.savedWords.first()
        val gravel: SavedWordEntity? = words.firstOrNull { it.word.equals("gravel", ignoreCase = true) }
        assertNotNull("The word saved by the previous version is gone. Words present: ${words.map { it.word }}", gravel)
        assertEquals("The Arabic meaning was lost", "حَصى", gravel!!.arabicMeaning)
        assertEquals("The word's level was lost", 1, gravel.masteryLevel)
        // The new columns must arrive with usable values rather than nulls the review cannot use.
        assertEquals("A migrated word should start due for review", 0, gravel.reviewCount)
        assertEquals("A migrated word should not claim to have been reviewed", 0L, gravel.lastReviewedAt)
    }

    @Test
    fun theOldTranslationStillReadsOffline() = runBlocking {
        // The previous version kept every line it had already translated in line_translations, and
        // the reader reads that cache before it asks the network. If the upgrade dropped or rebuilt
        // that table he would pay for the same sentence twice and lose it offline, so the cache is
        // the data from the old version worth proving here. (saved_lines is new in this version and
        // holds only the lines he chooses to save, so it has nothing from the old one to carry over.)
        val source = "The gravel had been raked that morning."
        val fromCache = repository.translateSentencesForReading(listOf(source))
        assertEquals(
            "The Arabic the previous version saved is not being read from the cache after the upgrade",
            "كان الحصى قد مُشِّط في ذلك الصباح.",
            fromCache[source],
        )

        // The saved-lines list is new: after the upgrade it has to exist and be empty, not missing.
        assertTrue(
            "The saved-lines list is not readable after the upgrade",
            repository.savedLines.first().isEmpty(),
        )
    }
}
