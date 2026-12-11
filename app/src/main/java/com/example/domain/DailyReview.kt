package com.example.domain

import com.example.data.local.SavedWordEntity
import java.util.Calendar
import java.util.TimeZone

/**
 * Which saved words come up for review today, and in what order. Plain Kotlin on purpose: no
 * database and no clock of its own, so the rules can be read and tested without a phone.
 */
object DailyReview {

    /** A review session is short. Five cards is about a minute of real attention. */
    const val SESSION_SIZE = 5

    /** Mastered words drop out of the daily review. They still turn up in the chapter quiz. */
    const val MASTERED_LEVEL = 2

    /** Midnight before [nowMs] in [timeZone]: the line between "reviewed today" and "due again". */
    fun startOfDayMs(nowMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = nowMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    /** Due = not mastered yet, and not already answered since midnight. */
    fun isDueToday(word: SavedWordEntity, dayStartMs: Long): Boolean =
        word.masteryLevel < MASTERED_LEVEL && word.lastReviewedAt < dayStartMs

    /**
     * Everything due today, hardest first: words he has never reviewed, then the least familiar,
     * then the ones waiting longest. A word answered at 23:50 is due again after midnight, which
     * is what "daily" means to him.
     */
    fun dueWords(
        words: List<SavedWordEntity>,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<SavedWordEntity> {
        val dayStart = startOfDayMs(nowMs, timeZone)
        return words
            .filter { isDueToday(it, dayStart) }
            .sortedWith(
                compareBy<SavedWordEntity> { it.reviewCount > 0 }
                    .thenBy { it.masteryLevel }
                    .thenBy { it.lastReviewedAt }
                    .thenBy { it.savedAt },
            )
    }

    /** The next few cards to show now. Never the whole dictionary at once. */
    fun session(
        words: List<SavedWordEntity>,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        size: Int = SESSION_SIZE,
    ): List<SavedWordEntity> = dueWords(words, nowMs, timeZone).take(size.coerceAtLeast(1))
}
