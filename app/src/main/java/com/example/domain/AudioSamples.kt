package com.example.domain

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import com.example.util.CrashLog
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Turns an audio file into a loudness envelope: one value every 20ms, in dB.
 *
 * The envelope is all the sentence alignment needs, and it is small: a twelve minute recording is
 * about 36,000 numbers, where the decoded samples would be well over a hundred megabytes and would
 * take the app down on a phone. Nothing here keeps the audio itself.
 *
 * Everything is guarded: if the file cannot be decoded the caller gets null and the reader keeps the
 * timeline it already had.
 */
object AudioSamples {

    const val FRAME_MS = 20

    data class Envelope(
        val loudnessDb: DoubleArray,
        val frameMs: Int,
        /** True when decoding stopped before the end of the recording, so the timeline would be short. */
        val truncated: Boolean = false,
    ) {
        val durationMs: Long get() = loudnessDb.size.toLong() * frameMs
    }

    /** Called with 0..100 so the reader can show how far the alignment has got. */
    fun envelopeFor(path: String, onProgress: (Int) -> Unit = {}): Envelope? {
        return try {
            // A chapter can point at an audio file that has since been moved or deleted; check
            // before opening a decoder for it.
            if (!java.io.File(path).exists()) return null
            decode(path, onProgress)
        } catch (e: Exception) {
            CrashLog.crumb("audio decode failed: ${e.message}")
            null
        }
    }

    private fun decode(path: String, onProgress: (Int) -> Unit): Envelope? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(path)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { i ->
                extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null

            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val totalUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                22_050
            }
            var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                1
            }

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val frames = LoudnessFrames(sampleRate, channels)
            val info = MediaCodec.BufferInfo()
            var sawInputEnd = false
            var lastStep = -1
            var stalled = 0
            var truncated = false
            val deadline = SystemClock.elapsedRealtime() + MAX_DECODE_MS

            while (true) {
                if (SystemClock.elapsedRealtime() > deadline) {
                    CrashLog.crumb("audio decode hit its time limit after ${frames.count} frames")
                    truncated = true
                    break
                }
                if (!sawInputEnd) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buffer = codec.getInputBuffer(inIndex) ?: continue
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sawInputEnd = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                when (val outIndex = codec.dequeueOutputBuffer(info, 10_000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val of = codec.outputFormat
                        if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        frames.resize(sampleRate, channels)
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        // If the decoder stops producing after the input ended, stop waiting.
                        if (sawInputEnd) {
                            stalled++
                            if (stalled > 50) {
                                // The codec stopped early; the envelope would be shorter than the
                                // recording, so it must not be used as a timeline.
                                truncated = true
                                break
                            }
                        }
                    }
                    else -> if (outIndex >= 0) {
                        stalled = 0
                        val buffer = codec.getOutputBuffer(outIndex)
                        if (buffer != null && info.size > 0) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            frames.consume(buffer)
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (totalUs > 0L) {
                            val step = ((info.presentationTimeUs * 100) / totalUs).toInt().coerceIn(0, 100) / 10
                            if (step != lastStep) {
                                lastStep = step
                                onProgress(step * 10)
                            }
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
            }

            val envelope = frames.toEnvelope()?.copy(truncated = truncated)
            if (envelope == null || envelope.durationMs < 2_000L) return null
            onProgress(100)
            return envelope
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    // Kept under the caller's two minute budget so the decoder stops itself first.
    private const val MAX_DECODE_MS = 100_000L

    /**
     * Folds decoded audio into 20ms loudness values as it arrives, mixing channels down and carrying
     * the leftover samples of a partly filled frame into the next chunk.
     */
    private class LoudnessFrames(sampleRate: Int, channels: Int) {
        private var sampleRate = sampleRate
        private var channels = channels.coerceAtLeast(1)
        private var frameSize = frameSizeFor(sampleRate)
        private var values = DoubleArray(4096)
        private var frameSum = 0.0
        private var frameSamples = 0
        private var shorts = ShortArray(0)

        var count = 0
            private set

        fun resize(newRate: Int, newChannels: Int) {
            // The output format arrives once, before any real data; just adopt it.
            sampleRate = newRate
            channels = newChannels.coerceAtLeast(1)
            frameSize = frameSizeFor(sampleRate)
        }

        fun consume(buffer: ByteBuffer) {
            val shortsNeeded = buffer.remaining() / 2
            if (shorts.size < shortsNeeded) shorts = ShortArray(shortsNeeded)
            buffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts, 0, shortsNeeded)
            var i = 0
            while (i + channels <= shortsNeeded) {
                var sum = 0
                for (c in 0 until channels) sum += shorts[i + c].toInt()
                val mono = (sum / channels) / 32768.0
                frameSum += mono * mono
                frameSamples++
                if (frameSamples >= frameSize) {
                    addFrame(frameSum, frameSamples)
                    frameSum = 0.0
                    frameSamples = 0
                }
                i += channels
            }
            // A trailing partial frame of fewer samples than there are channels is dropped; it is
            // a fraction of a millisecond and does not move a sentence.
        }

        private fun addFrame(sum: Double, samples: Int) {
            if (count >= values.size) values = values.copyOf(values.size * 2)
            val rms = kotlin.math.sqrt(sum / samples)
            values[count++] = if (rms <= 1e-7) -120.0 else 20.0 * kotlin.math.log10(rms)
            if (count >= MAX_FRAMES) {
                throw IllegalStateException("recording longer than the aligner supports")
            }
        }

        fun toEnvelope(): Envelope? {
            if (count == 0) return null
            return Envelope(values.copyOf(count), FRAME_MS)
        }

        private fun frameSizeFor(rate: Int) = (rate * FRAME_MS / 1000).coerceAtLeast(1)

        companion object {
            /** 20ms frames for about eleven hours of audio. */
            const val MAX_FRAMES = 2_000_000
        }
    }
}
