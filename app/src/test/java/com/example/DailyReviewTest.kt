package com.example

import com.example.data.local.SavedWordEntity
import com.example.domain.DailyReview
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The daily review rules, tested without a phone: what is due, in what order, and how many cards
 * one session shows.
 */
class DailyReviewTest {

    private val cairo = TimeZone.getTimeZone("Africa/Cairo")

    /** A wall-clock time in Cairo, so the day boundary is the one he actually lives with. */
    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long {
        val cal = Calendar.getInstance(cairo)
        cal.clear()
        cal.set(year, month - 1, day, hour, minute, 0)
        return cal.timeInMillis
    }

    private fun word(
        text: String,
        mastery: Int = 0,
        reviews: Int = 0,
        lastReviewedAt: Long = 0L,
        savedAt: Long = 0L,
    ) = SavedWordEntity(
        word = text,
        arabicMeaning = "معنى $text",
        masteryLevel = mastery,
        reviewCount = reviews,
        lastReviewedAt = lastReviewedAt,
        savedAt = savedAt,
    )

    @Test
    fun startOfDayIsMidnightLocal() {
        val start = DailyReview.startOfDayMs(at(2026, 12, 11, 15, 30), cairo)
        assertEquals(at(2026, 12, 11, 0, 0), start)
    }

    @Test
    fun aWordAnsweredTodayIsNotDueAgain() {
        val now = at(2026, 12, 11, 20, 0)
        val answeredToday = word("gravel", reviews = 1, lastReviewedAt = at(2026, 12, 11, 9, 0))
        assertFalse(DailyReview.isDueToday(answeredToday, DailyReview.startOfDayMs(now, cairo)))
    }

    @Test
    fun aWordAnsweredYesterdayIsDueAfterMidnight() {
        val now = at(2026, 12, 11, 0, 10)
        val answeredLateYesterday = word("gravel", reviews = 1, lastReviewedAt = at(2026, 12, 10, 23, 50))
        assertTrue(DailyReview.isDueToday(answeredLateYesterday, DailyReview.startOfDayMs(now, cairo)))
    }

    @Test
    fun masteredWordsLeaveTheDailyReview() {
        val now = at(2026, 12, 11, 12, 0)
        val mastered = word("gravel", mastery = DailyReview.MASTERED_LEVEL)
        assertFalse(DailyReview.isDueToday(mastered, DailyReview.startOfDayMs(now, cairo)))
    }

    @Test
    fun neverReviewedWordsComeFirstThenTheWeakest() {
        val now = at(2026, 12, 11, 12, 0)
        val words = listOf(
            word("familiar", mastery = 1, reviews = 2, lastReviewedAt = at(2026, 12, 9, 10, 0)),
            word("brand new"),
            word("learning", mastery = 0, reviews = 1, lastReviewedAt = at(2026, 12, 10, 10, 0)),
            word("done today", reviews = 1, lastReviewedAt = at(2026, 12, 11, 8, 0)),
        )

        val due = DailyReview.dueWords(words, now, cairo).map { it.word }

        assertEquals(listOf("brand new", "learning", "familiar"), due)
    }

    @Test
    fun aSessionIsFiveCardsAtMost() {
        val now = at(2026, 12, 11, 12, 0)
        val words = (1..12).map { word("word$it", savedAt = it.toLong()) }

        val session = DailyReview.session(words, now, cairo)

        assertEquals(DailyReview.SESSION_SIZE, session.size)
        assertEquals(5, session.size)
    }

    @Test
    fun anEmptyDictionaryHasNothingToReview() {
        assertEquals(emptyList<SavedWordEntity>(), DailyReview.session(emptyList(), at(2026, 12, 11, 12, 0), cairo))
    }

    @Test
    fun allMasteredMeansNoReviewToday() {
        val now = at(2026, 12, 11, 12, 0)
        val words = (1..4).map { word("word$it", mastery = 2) }
        assertTrue(DailyReview.dueWords(words, now, cairo).isEmpty())
    }
}
