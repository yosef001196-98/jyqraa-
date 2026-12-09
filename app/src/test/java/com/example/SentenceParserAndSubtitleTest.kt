package com.example

import com.example.domain.BackupSerializer
import com.example.domain.SentenceParser
import com.example.domain.SubtitleAndPdfImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SentenceParserAndSubtitleTest {

    @Test
    fun `splitSentences preserves abbreviations and splits paragraphs`() {
        val input = "Mr. Holmes looked at Dr. Watson. It was 9.5 miles away!\n\nThen they left."
        val sentences = SentenceParser.splitSentences(input, lineMode = false)
        assertEquals(3, sentences.size)
        assertEquals("Mr. Holmes looked at Dr. Watson.", sentences[0].text)
        assertEquals(false, sentences[0].isNewParagraph)
        assertEquals("It was 9.5 miles away!", sentences[1].text)
        assertEquals("Then they left.", sentences[2].text)
        assertEquals(true, sentences[2].isNewParagraph)
    }

    @Test
    fun `parseSubtitle parses srt timestamps accurately`() {
        val srt = """
            1
            00:00:01,500 --> 00:00:04,000
            Hello world.

            2
            00:00:05,250 --> 00:00:08,000
            <i>How are you?</i>
        """.trimIndent()
        val result = SubtitleAndPdfImporter.parseSubtitle(srt, "lesson.srt")
        assertNotNull(result)
        assertEquals("Hello world.\nHow are you?", result!!.text)
        assertEquals(1500L, result.timesMs[0])
        assertEquals(5250L, result.timesMs[1])
    }

    @Test
    fun `computeSentenceTimingsMs stays monotonic and respects anchors`() {
        val sentences = SentenceParser.splitSentences("One two. Three four five six. Seven.", lineMode = false)
        val timings = SentenceParser.computeSentenceTimingsMs(
            sentences = sentences,
            durationMs = 10_000L,
            syncedTimesMs = mapOf(1 to 4000L),
        )
        assertEquals(3, timings.size)
        assertEquals(0L, timings[0])
        assertEquals(4000L, timings[1])
        assertTrue(timings[2] > timings[1])
    }

    @Test
    fun `cleanTappedWord strips surrounding punctuation`() {
        assertEquals("adventure", SentenceParser.cleanTappedWord("“adventure,”"))
        assertEquals("don't", SentenceParser.cleanTappedWord("don't!"))
    }

    @Test
    fun `encode and decode times map roundtrip`() {
        val encoded = BackupSerializer.encodeTimesMap(mapOf(0 to 100L, 4 to 9250L))
        val decoded = BackupSerializer.decodeTimesMap(encoded)
        assertEquals(mapOf(0 to 100L, 4 to 9250L), decoded)
    }
}
