package com.example

import com.example.ui.carriedTranslations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The reader rebuilds its state whenever a chapter opens. The app restores the last chapter on
 * launch and he then taps the same chapter in the library, so that happens twice for the same
 * chapter, and the second open used to wipe the Arabic that had already arrived.
 */
class CarriedTranslationsTest {

    private val arabic = mapOf("The house stood at the end of a road." to "البيت واقف في آخر شارع.")

    @Test
    fun theSameChapterKeepsTheArabicItAlreadyHad() {
        assertEquals(arabic, carriedTranslations("c1", "c1", arabic))
    }

    @Test
    fun anotherChapterStartsWithNone() {
        assertTrue(carriedTranslations("c1", "c2", arabic).isEmpty())
    }

    @Test
    fun theFirstOpenHasNothingToCarry() {
        assertTrue(carriedTranslations(null, "c1", arabic).isEmpty())
    }
}
