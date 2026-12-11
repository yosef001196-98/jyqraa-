package com.example.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Works out where each sentence starts in a recording, from the recording itself.
 *
 * The reader used to place sentences by spreading them evenly over the file's duration, weighted by
 * how many words each one has. That is a guess: a file with a long intro, a pause between chapters
 * or a slow reader drifts away from it in both directions. Speech has pauses where sentences end,
 * so this finds those pauses and places sentence starts in speech, never inside a silence.
 *
 * The part here is pure arithmetic over 16-bit mono samples, so it can be tested without a phone.
 * Reading the audio file into samples is the caller's job.
 */
object AudioAligner {

    data class SpeechSegment(val startMs: Long, val endMs: Long) {
        val durationMs: Long get() = endMs - startMs
    }

    private const val FRAME_MS = 20

    /**
     * Finds the stretches of speech in [samples], treating any quiet stretch at least
     * [minSilenceMs] long as a gap between sentences. Convenience for tests and short clips; the
     * app itself hands over a loudness envelope so it never holds a whole recording in memory.
     */
    fun detectSpeechSegments(
        samples: ShortArray,
        sampleRate: Int,
        minSilenceMs: Int = 250,
        minSpeechMs: Int = 120,
        silenceThresholdDb: Double = -38.0,
    ): List<SpeechSegment> {
        if (samples.isEmpty() || sampleRate <= 0) return emptyList()
        val frameSize = max(1, sampleRate * FRAME_MS / 1000)
        val frameCount = samples.size / frameSize
        if (frameCount == 0) return emptyList()
        val loudness = DoubleArray(frameCount) { f ->
            var sum = 0.0
            val from = f * frameSize
            val to = from + frameSize
            for (i in from until to) {
                val v = samples[i] / 32768.0
                sum += v * v
            }
            val rms = sqrt(sum / frameSize)
            if (rms <= 1e-7) -120.0 else 20.0 * kotlin.math.log10(rms)
        }
        return detectSpeechSegmentsInEnvelope(loudness, minSilenceMs, minSpeechMs, silenceThresholdDb)
    }

    /** Same thing, from 20ms loudness values (dB) instead of samples. */
    fun detectSpeechSegmentsInEnvelope(
        loudness: DoubleArray,
        minSilenceMs: Int = 250,
        minSpeechMs: Int = 120,
        silenceThresholdDb: Double = -38.0,
    ): List<SpeechSegment> {
        if (loudness.isEmpty()) return emptyList()
        val frameCount = loudness.size

        // A frame is speech when it is clearly louder than the quiet parts of this particular file,
        // so a quiet recording and a loud one both work.
        val sorted = loudness.sorted()
        val floor = sorted[(sorted.size * 0.10).toInt().coerceIn(0, sorted.lastIndex)]
        val ceiling = sorted[(sorted.size * 0.90).toInt().coerceIn(0, sorted.lastIndex)]
        val adaptive = (floor + (ceiling - floor) * 0.35).coerceAtMost(ceiling - 6.0)
        val threshold = max(silenceThresholdDb, adaptive)

        val segments = mutableListOf<SpeechSegment>()
        var speechStart = -1
        var silenceFrames = 0
        val minSilenceFrames = max(1, minSilenceMs / FRAME_MS)

        for (f in 0 until frameCount) {
            val isSpeech = loudness[f] > threshold
            if (isSpeech) {
                if (speechStart < 0) speechStart = f
                silenceFrames = 0
            } else if (speechStart >= 0) {
                silenceFrames++
                if (silenceFrames >= minSilenceFrames) {
                    val endFrame = f - silenceFrames + 1
                    if (endFrame > speechStart) {
                        segments += SpeechSegment(speechStart.toLong() * FRAME_MS, endFrame.toLong() * FRAME_MS)
                    }
                    speechStart = -1
                    silenceFrames = 0
                }
            }
        }
        if (speechStart >= 0) {
            segments += SpeechSegment(speechStart.toLong() * FRAME_MS, frameCount.toLong() * FRAME_MS)
        }

        // Drop blips that are too short to be a spoken sentence.
        return segments.filter { it.durationMs >= minSpeechMs }
    }

    /**
     * Start time in milliseconds for every sentence.
     *
     * Sentences are laid across the speech the file actually contains, so a long silence pushes the
     * following sentences later instead of letting them drift earlier. The result is strictly
     * increasing, and no sentence starts inside a detected silence.
     */
    fun alignSentences(
        sentenceWeights: List<Double>,
        segments: List<SpeechSegment>,
        fallbackDurationMs: Long,
    ): LongArray {
        val n = sentenceWeights.size
        if (n == 0) return LongArray(0)
        if (segments.isEmpty() || fallbackDurationMs <= 0L) {
            return spreadEvenly(sentenceWeights, fallbackDurationMs.coerceAtLeast(1L))
        }

        val totalSpeech = segments.sumOf { it.durationMs }
        if (totalSpeech <= 0L) return spreadEvenly(sentenceWeights, fallbackDurationMs)

        val weights = sentenceWeights.map { if (it.isFinite() && it > 0.0) it else 1.0 }
        val totalWeight = weights.sum()

        val out = LongArray(n)
        var cumulative = 0.0
        var segIndex = 0
        var speechBefore = 0L
        for (i in 0 until n) {
            val fraction = cumulative / totalWeight
            val targetSpeechMs = (fraction * totalSpeech).toLong()
            while (segIndex < segments.lastIndex && targetSpeechMs >= speechBefore + segments[segIndex].durationMs) {
                speechBefore += segments[segIndex].durationMs
                segIndex++
            }
            val seg = segments[segIndex]
            val within = (targetSpeechMs - speechBefore).coerceIn(0L, seg.durationMs)
            out[i] = seg.startMs + within
            cumulative += weights[i]
        }

        // Keep it strictly increasing even when two sentences share one short segment.
        for (i in 1 until n) {
            if (out[i] <= out[i - 1]) out[i] = out[i - 1] + 1L
        }
        return out
    }

    private fun spreadEvenly(weights: List<Double>, durationMs: Long): LongArray {
        val n = weights.size
        val out = LongArray(n)
        val safe = weights.map { if (it.isFinite() && it > 0.0) it else 1.0 }
        val total = safe.sum()
        var cumulative = 0.0
        for (i in 0 until n) {
            out[i] = ((cumulative / total) * durationMs).toLong().coerceIn(0L, durationMs)
            cumulative += safe[i]
        }
        return out
    }

    /** How far apart two timelines are, for checking an alignment against a known recording. */
    fun maxDriftMs(a: LongArray, b: LongArray): Long {
        if (a.size != b.size || a.isEmpty()) return Long.MAX_VALUE
        return a.indices.maxOf { abs(a[it] - b[it]) }
    }
}
