package com.example

import com.example.domain.AudioAligner
import com.example.domain.SentenceParser
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Checks the automatic sentence alignment against a synthetic recording whose answer we know:
 * bursts of speech separated by real silences, one burst per sentence.
 */
class AudioAlignerTest {

    private val sampleRate = 16_000

    /** Speech bursts of [burstMs] separated by [gapMs] of near silence, starting at [leadMs]. */
    private fun recording(
        bursts: Int,
        burstMs: Int = 1_800,
        gapMs: Int = 450,
        leadMs: Int = 1_000,
    ): Pair<ShortArray, LongArray> {
        val random = Random(7)
        val lead = sampleRate * leadMs / 1000
        val burstSamples = sampleRate * burstMs / 1000
        val gapSamples = sampleRate * gapMs / 1000
        val total = lead + bursts * (burstSamples + gapSamples)
        val pcm = ShortArray(total)
        val truth = LongArray(bursts)
        var pos = lead
        for (b in 0 until bursts) {
            truth[b] = pos.toLong() * 1000 / sampleRate
            for (i in 0 until burstSamples) {
                // Speech-like: a loud wobble rather than a flat tone.
                val env = 1.0 - 0.4 * (i.toDouble() / burstSamples)
                pcm[pos + i] = (env * 9000 * (random.nextDouble() - 0.5) * 2).toInt().toShort()
            }
            // A touch of room noise so the file is not digitally silent.
            for (i in 0 until gapSamples) {
                pcm[pos + burstSamples + i] = (random.nextDouble() * 60 - 30).toInt().toShort()
            }
            pos += burstSamples + gapSamples
        }
        return pcm to truth
    }

    @Test
    fun findsEverySpeechBurst() {
        val (pcm, truth) = recording(bursts = 12)
        val segments = AudioAligner.detectSpeechSegments(pcm, sampleRate)
        assertEquals(truth.size, segments.size)
        segments.forEachIndexed { i, seg ->
            assertTrue(
                "burst $i detected at ${seg.startMs}, expected about ${truth[i]}",
                kotlin.math.abs(seg.startMs - truth[i]) <= 80,
            )
        }
    }

    @Test
    fun sentencesLandOnTheSpokenSentence() {
        val (pcm, truth) = recording(bursts = 20)
        val segments = AudioAligner.detectSpeechSegments(pcm, sampleRate)
        // One sentence per burst, all about the same length.
        val weights = List(truth.size) { 12.0 }
        val aligned = AudioAligner.alignSentences(weights, segments, fallbackDurationMs = 60_000L)
        val drift = AudioAligner.maxDriftMs(aligned, truth)
        assertTrue("worst sentence was $drift ms away from the real speech", drift <= 220)
    }

    @Test
    fun longSilenceDoesNotDragLaterSentencesEarly() {
        // A 30 second intro (music, an announcement) before any speech at all.
        val (pcm, truth) = recording(bursts = 8, leadMs = 30_000)
        val segments = AudioAligner.detectSpeechSegments(pcm, sampleRate)
        val aligned = AudioAligner.alignSentences(List(truth.size) { 10.0 }, segments, 120_000L)
        assertTrue("first sentence should start after the intro", aligned[0] >= 29_500)
        assertTrue(AudioAligner.maxDriftMs(aligned, truth) <= 220)
    }

    @Test
    fun sentencesNeverStartInsideASilence() {
        val (pcm, _) = recording(bursts = 10)
        val segments = AudioAligner.detectSpeechSegments(pcm, sampleRate)
        val aligned = AudioAligner.alignSentences(List(10) { 9.0 }, segments, 30_000L)
        aligned.forEach { start ->
            assertTrue(
                "sentence at $start ms is not inside any speech",
                segments.any { start >= it.startMs - 1 && start <= it.endMs },
            )
        }
    }

    @Test
    fun envelopeRouteMatchesTheSampleRoute() {
        // The app decodes straight to a loudness envelope; the result must be the same as working
        // from raw samples, which is what the other tests use.
        val (pcm, truth) = recording(bursts = 10)
        val fromSamples = AudioAligner.detectSpeechSegments(pcm, sampleRate)
        val frameSize = sampleRate * 20 / 1000
        val frames = pcm.size / frameSize
        val envelope = DoubleArray(frames) { f ->
            var sum = 0.0
            for (i in f * frameSize until (f + 1) * frameSize) {
                val v = pcm[i] / 32768.0
                sum += v * v
            }
            val rms = kotlin.math.sqrt(sum / frameSize)
            if (rms <= 1e-7) -120.0 else 20.0 * kotlin.math.log10(rms)
        }
        val fromEnvelope = AudioAligner.detectSpeechSegmentsInEnvelope(envelope)
        assertEquals(fromSamples, fromEnvelope)
        assertEquals(truth.size, fromEnvelope.size)
    }

    @Test
    fun emptyRecordingFallsBackToEvenSpread() {
        val aligned = AudioAligner.alignSentences(List(4) { 5.0 }, emptyList(), 40_000L)
        assertEquals(4, aligned.size)
        assertEquals(0L, aligned[0])
        assertTrue(aligned[3] in 29_000L..31_000L)
    }

    @Test
    fun parsesLongChapterIntoTheSentencesWeAlign() {
        val text = ("The house stood at the end of a road that nobody used any more. " +
            "Its windows were dark. Maria had walked past it every morning for eleven years.\n\n").repeat(40)
        val sentences = SentenceParser.splitSentences(text, lineMode = false)
        val segments = AudioAligner.detectSpeechSegments(recording(bursts = sentences.size).first, sampleRate)
        val aligned = AudioAligner.alignSentences(sentences.map { it.text.length.toDouble() }, segments, 600_000L)
        assertEquals(sentences.size, aligned.size)
        assertTrue(aligned.toList() == aligned.sorted())
    }
}
