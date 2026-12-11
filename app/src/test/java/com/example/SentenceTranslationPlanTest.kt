package com.example

import com.example.domain.SentenceTranslationPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What the reader asks to translate and when: the sentence he is on, a couple ahead, nothing he
 * has already seen, and never the whole chapter.
 */
class SentenceTranslationPlanTest {

    private val sentences = listOf(
        "The house stood at the end of a road.",
        "Its windows were dark.",
        "Maria had walked past it every morning.",
        "That morning she stopped.",
        "She pushed the gate.",
        "Neither list was short.",
    )

    @Test
    fun asksForTheCurrentSentenceAndTwoAhead() {
        val pending = SentenceTranslationPlan.pending(1, sentences, known = emptySet())

        assertEquals(
            listOf(
                "Its windows were dark.",
                "Maria had walked past it every morning.",
                "That morning she stopped.",
            ),
            pending,
        )
    }

    @Test
    fun neverAsksForTheWholeChapter() {
        val pending = SentenceTranslationPlan.pending(0, sentences, known = emptySet())

        assertEquals(3, pending.size)
        assertTrue(pending.size < sentences.size)
    }

    @Test
    fun skipsWhatIsAlreadyTranslated() {
        val pending = SentenceTranslationPlan.pending(
            currentIndex = 0,
            sentences = sentences,
            known = setOf("The house stood at the end of a road.", "Its windows were dark."),
        )

        assertEquals(listOf("Maria had walked past it every morning."), pending)
    }

    @Test
    fun skipsSentencesItGaveUpOn() {
        val pending = SentenceTranslationPlan.pending(
            currentIndex = 0,
            sentences = sentences,
            known = emptySet(),
            givenUp = setOf("The house stood at the end of a road."),
        )

        assertEquals(listOf("Its windows were dark.", "Maria had walked past it every morning."), pending)
    }

    @Test
    fun theLastSentenceDoesNotRunOffTheEnd() {
        assertEquals(listOf("Neither list was short."), SentenceTranslationPlan.pending(5, sentences, emptySet()))
    }

    @Test
    fun nothingToAskBeforeTheFirstSentenceIsCurrent() {
        assertTrue(SentenceTranslationPlan.pending(-1, sentences, emptySet()).isEmpty())
        assertTrue(SentenceTranslationPlan.pending(99, sentences, emptySet()).isEmpty())
        assertTrue(SentenceTranslationPlan.pending(0, emptyList(), emptySet()).isEmpty())
    }

    @Test
    fun blankSentencesAreNotSentToTheProxy() {
        val withBlanks = listOf("First line.", "   ", "Third line.")
        assertEquals(listOf("First line.", "Third line."), SentenceTranslationPlan.pending(0, withBlanks, emptySet()))
    }
}
