package com.example.domain

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.example.util.CrashLog
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reads an audio file into mono 16-bit samples so [AudioAligner] can find where the sentences are.
 *
 * Everything here is guarded: if the file cannot be decoded the caller gets null and the reader
 * keeps the timeline it already had.
 */
object AudioSamples {

    data class Decoded(val samples: ShortArray, val sampleRate: Int)

    /** Called with 0..100 so the reader can show how far the alignment has got. */
    fun decodeToMono(path: String, onProgress: (Int) -> Unit = {}): Decoded? {
        return try {
            decode(path, onProgress)
        } catch (e: Exception) {
            CrashLog.crumb("audio decode failed: ${e.message}")
            null
        }
    }

    private fun decode(path: String, onProgress: (Int) -> Unit): Decoded? {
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
            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 22_050
            var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val out = ByteArrayOutputStream(1 shl 20)
            val info = MediaCodec.BufferInfo()
            var sawInputEnd = false
            var lastStep = -1

            while (true) {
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
                        if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> if (outIndex >= 0) {
                        val buffer = codec.getOutputBuffer(outIndex)
                        if (buffer != null && info.size > 0) {
                            val chunk = ByteArray(info.size)
                            buffer.position(info.offset)
                            buffer.get(chunk, 0, info.size)
                            out.write(chunk)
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
            onProgress(100)
            val samples = toMono(out.toByteArray(), channels)
            if (samples.size < sampleRate) return null // under a second of audio is not worth aligning
            return Decoded(samples, sampleRate)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /** Averages the channels into one, which is all the silence detection needs. */
    private fun toMono(pcm: ByteArray, channels: Int): ShortArray {
        if (pcm.isEmpty()) return ShortArray(0)
        val buffer = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        val all = ShortArray(pcm.size / 2)
        buffer.asShortBuffer().get(all)
        if (channels <= 1) return all
        val frames = all.size / channels
        val mono = ShortArray(frames)
        for (i in 0 until frames) {
            var sum = 0
            for (c in 0 until channels) sum += all[i * channels + c].toInt()
            mono[i] = (sum / channels).toShort()
        }
        return mono
    }
}
